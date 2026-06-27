package com.tripscrapper.ingest;

import com.tripscrapper.config.TripScrapperProperties;
import com.tripscrapper.domain.Deal;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.service.DedupKeys;
import com.tripscrapper.ingest.event.NewDealEvent;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Dedup + upsert persistence (BACKLOG §7, TS-204/209).
 *
 * <p>Upsert is keyed on the price-excluded {@code dedupKey}:</p>
 * <ul>
 *   <li>{@code $set}: priceCents, originalPriceCents, discountPct, lastSeenAt,
 *       scrapedAt, staleAfter, bookingUrl + denormalized destination fields
 *       (these can legitimately change between runs);</li>
 *   <li>{@code $setOnInsert}: dedupKey + identity fields + firstSeenAt + currency.</li>
 * </ul>
 *
 * <p>Insert vs update is detected by asking {@code findAndModify} for the
 * pre-image (returnNew=false): a {@code null} pre-image means a fresh insert, in
 * which case — and only then — a {@link NewDealEvent} is published.</p>
 *
 * <p>Idempotent across reruns: re-processing the same deal updates price/seen
 * timestamps without creating a duplicate and without re-firing the event.</p>
 */
@Service
public class DealPersistenceService {

    private final MongoTemplate mongoTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final Duration staleAfter;

    public DealPersistenceService(MongoTemplate mongoTemplate,
                                  ApplicationEventPublisher eventPublisher,
                                  Clock clock,
                                  TripScrapperProperties properties) {
        this.mongoTemplate = mongoTemplate;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.staleAfter = Duration.ofDays(properties.deal().staleAfterDays());
    }

    /**
     * Result of an upsert.
     *
     * @param deal          the persisted deal (post-image)
     * @param newlyInserted whether this call inserted a brand-new deal
     */
    public record UpsertResult(Deal deal, boolean newlyInserted) {
    }

    /**
     * Upsert a normalized deal for the given destination.
     *
     * @param normalized  the normalized (EUR-cents) deal from a {@code DealSource}
     * @param destination the resolved destination (for denormalized name/country)
     * @return the upsert result, including whether it was newly inserted
     */
    public UpsertResult upsert(NormalizedDeal normalized, Destination destination) {
        Instant now = clock.instant();
        Instant stale = now.plus(staleAfter);

        String dedupKey = DedupKeys.compute(
                normalized.destinationId(),
                normalized.propertyName(),
                normalized.checkIn(),
                normalized.checkOut(),
                normalized.stayPattern(),
                normalized.channel());

        int discountPct = normalized.discountPct();
        int nights = normalized.nights();

        Query query = new Query(Criteria.where("dedupKey").is(dedupKey));

        Update update = new Update()
                // Mutable between runs.
                .set("priceCents", normalized.priceCents())
                .set("originalPriceCents", normalized.originalPriceCents())
                .set("discountPct", discountPct)
                .set("nights", nights)
                .set("bookingUrl", normalized.bookingUrl())
                .set("destinationName", destination.name())
                .set("country", destination.country())
                .set("scrapedAt", now)
                .set("lastSeenAt", now)
                .set("staleAfter", stale)
                // Immutable identity — only written on first insert.
                .setOnInsert("dedupKey", dedupKey)
                .setOnInsert("destinationId", normalized.destinationId())
                .setOnInsert("category", normalized.category())
                .setOnInsert("stayPattern", normalized.stayPattern())
                .setOnInsert("channel", normalized.channel())
                .setOnInsert("checkIn", normalized.checkIn())
                .setOnInsert("checkOut", normalized.checkOut())
                .setOnInsert("propertyName", normalized.propertyName())
                .setOnInsert("currency", "EUR")
                .setOnInsert("firstSeenAt", now);

        // returnNew(false) => we get the document as it was BEFORE this upsert.
        // null pre-image => this call inserted a new document.
        FindAndModifyOptions preImageOptions = FindAndModifyOptions.options()
                .upsert(true)
                .returnNew(false);
        Deal preImage = mongoTemplate.findAndModify(query, update, preImageOptions, Deal.class);
        boolean newlyInserted = (preImage == null);

        // Read back the authoritative post-image (always present after upsert).
        Deal postImage = mongoTemplate.findOne(
                new Query(Criteria.where("dedupKey").is(dedupKey)), Deal.class);

        if (newlyInserted && postImage != null) {
            eventPublisher.publishEvent(new NewDealEvent(postImage));
        }

        return new UpsertResult(postImage, newlyInserted);
    }
}
