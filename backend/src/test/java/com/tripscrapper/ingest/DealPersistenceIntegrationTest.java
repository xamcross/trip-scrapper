package com.tripscrapper.ingest;

import com.tripscrapper.domain.Deal;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.ingest.source.NormalizedDeal;
import com.tripscrapper.repository.DealRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Testcontainers MongoDB integration test (TS-102/103/204): real driver +
 * repositories, the explicit indexes built by {@code IndexInitializer}, and the
 * dedupKey upsert (insert vs price-only update, idempotency, unique constraint).
 *
 * <p>Default profile (not {@code prod}) so {@code IndexInitializer} and
 * {@code DataSeeder} run; the {@code scrape}-only orchestrator does not.</p>
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class DealPersistenceIntegrationTest {

    // @ServiceConnection auto-registers spring.data.mongodb.* from the container
    // (the modern Spring Boot way; no manual @DynamicPropertySource wiring).
    @Container
    @ServiceConnection
    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7.0");

    @Autowired
    private DealPersistenceService persistenceService;

    @Autowired
    private DealRepository dealRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    private static final Destination PARIS =
            new Destination("paris", "Paris", "France", "-1456928", "paris", true);

    @AfterEach
    void cleanDeals() {
        dealRepository.deleteAll();
    }

    private NormalizedDeal normalized(long priceCents, long originalCents) {
        return new NormalizedDeal(
                "paris", "Hotel Example",
                LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5),
                priceCents, originalCents, "GETAWAY", "WEEKEND", "WEB",
                "https://www.booking.com/hotel/x.html");
    }

    @Test
    void firstUpsertInserts_thenPriceUpdateDoesNotDuplicate() {
        DealPersistenceService.UpsertResult first =
                persistenceService.upsert(normalized(23000L, 25000L), PARIS);
        assertThat(first.newlyInserted()).isTrue();
        assertThat(dealRepository.count()).isEqualTo(1);

        Deal inserted = first.deal();
        assertThat(inserted.priceCents()).isEqualTo(23000L);
        assertThat(inserted.firstSeenAt()).isNotNull();
        assertThat(inserted.dedupKey()).isNotBlank();
        Instant firstSeen = inserted.firstSeenAt();

        // Same identity, new (lower) price -> update, not a new document.
        DealPersistenceService.UpsertResult second =
                persistenceService.upsert(normalized(18900L, 25000L), PARIS);
        assertThat(second.newlyInserted()).isFalse();
        assertThat(dealRepository.count()).isEqualTo(1);

        Deal updated = second.deal();
        assertThat(updated.priceCents()).isEqualTo(18900L);
        // firstSeenAt preserved ($setOnInsert), lastSeenAt advanced.
        assertThat(updated.firstSeenAt()).isEqualTo(firstSeen);
        assertThat(updated.dedupKey()).isEqualTo(inserted.dedupKey());
    }

    @Test
    void upsertIsIdempotentAcrossReruns() {
        persistenceService.upsert(normalized(18900L, 23000L), PARIS);
        persistenceService.upsert(normalized(18900L, 23000L), PARIS);
        persistenceService.upsert(normalized(18900L, 23000L), PARIS);
        assertThat(dealRepository.count()).isEqualTo(1);
    }

    @Test
    void dedupKeyIndexIsUnique_andPresent() {
        // The unique index must exist (built by IndexInitializer).
        List<IndexInfo> indexes = mongoTemplate.indexOps(Deal.class).getIndexInfo();
        Optional<IndexInfo> dedup = indexes.stream()
                .filter(i -> "uq_dedupKey".equals(i.getName()))
                .findFirst();
        assertThat(dedup).isPresent();
        assertThat(dedup.get().isUnique()).isTrue();

        // Inserting a second raw document with the same dedupKey must be rejected.
        Deal one = persistenceService.upsert(normalized(18900L, 23000L), PARIS).deal();
        Deal dup = new Deal(
                null, one.dedupKey(), "paris", "Paris", "France",
                "GETAWAY", "WEEKEND", "WEB",
                LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5), 2,
                "Hotel Example", 19900L, 23000L, 13, "EUR",
                "https://www.booking.com/hotel/x.html",
                Instant.now(), Instant.now(), Instant.now(), Instant.now());
        assertThatThrownBy(() -> dealRepository.insert(dup))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void compoundAndTtlIndexesArePresent() {
        List<String> names = mongoTemplate.indexOps(Deal.class).getIndexInfo().stream()
                .map(IndexInfo::getName)
                .toList();
        assertThat(names).contains("ix_destination_checkin_price", "ttl_staleAfter");
    }
}
