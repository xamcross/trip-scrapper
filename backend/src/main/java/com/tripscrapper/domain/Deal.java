package com.tripscrapper.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A discounted deal persisted in MongoDB (BACKLOG §7).
 *
 * <p>Money is always integer minor units ({@code priceCents}, {@code originalPriceCents});
 * never floating point. Currency is normalized to EUR at scrape time.</p>
 *
 * <p><b>Keying:</b> {@link #dedupKey} EXCLUDES price —
 * {@code hash(destinationId + propertyName + checkIn + checkOut + stayPattern + channel)} —
 * so a 1-cent price change neither creates a duplicate nor re-fires the new-deal
 * event. Upserts use {@code $set} (price/lastSeenAt/scrapedAt) and
 * {@code $setOnInsert} (firstSeenAt).</p>
 *
 * <p>Freshness vs expiry are separate: {@link #staleAfter} drives a TTL sweep for
 * deals not seen for N days; expiry is computed as {@code checkOut < today}.</p>
 *
 * @param id                opaque deal id ({@code _id})
 * @param dedupKey          price-excluded dedup hash (unique index)
 * @param destinationId     references {@link Destination#id()}
 * @param destinationName   denormalized destination display name (for the API)
 * @param country           denormalized destination country (for the API)
 * @param category          open enum, stored as string (e.g. {@code GETAWAY})
 * @param stayPattern       open enum, stored as string (e.g. {@code WEEKEND})
 * @param channel           open enum, stored as string (e.g. {@code WEB})
 * @param checkIn           stay check-in date
 * @param checkOut          stay check-out date (also used for expiry: {@code < today})
 * @param nights            number of nights ({@code checkOut - checkIn})
 * @param propertyName      property/hotel name
 * @param priceCents        current total-stay price in EUR cents
 * @param originalPriceCents pre-discount total-stay price in EUR cents
 * @param discountPct       integer discount percent
 * @param currency          always {@code EUR}
 * @param bookingUrl        deep link out to booking.com
 * @param scrapedAt         timestamp of the run that last produced this deal
 * @param firstSeenAt       timestamp this deal was first inserted ({@code $setOnInsert})
 * @param lastSeenAt        timestamp this deal was last seen by a run
 * @param staleAfter        TTL expiry instant (lastSeenAt + staleAfterDays)
 */
@Document(collection = "deals")
public record Deal(
        @Id String id,
        String dedupKey,
        String destinationId,
        String destinationName,
        String country,
        String category,
        String stayPattern,
        String channel,
        LocalDate checkIn,
        LocalDate checkOut,
        int nights,
        String propertyName,
        @Field("priceCents") long priceCents,
        @Field("originalPriceCents") long originalPriceCents,
        int discountPct,
        String currency,
        String bookingUrl,
        Instant scrapedAt,
        Instant firstSeenAt,
        Instant lastSeenAt,
        Instant staleAfter
) {
}
