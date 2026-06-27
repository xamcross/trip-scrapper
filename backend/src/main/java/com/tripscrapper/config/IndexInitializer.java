package com.tripscrapper.config;

import com.tripscrapper.domain.Deal;
import com.tripscrapper.domain.ScrapeLock;
import com.tripscrapper.domain.ScrapeRun;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Explicit index creation (TS-103). Because {@code spring.data.mongodb.auto-index-creation}
 * is {@code false} everywhere (to prevent two-writer index races — see
 * infra/fly/README.md), indexes are created here, idempotently, via
 * {@code MongoTemplate} index operations.
 *
 * <p><b>Ownership:</b> this runner is active in every profile EXCEPT
 * {@code prod}. In prod (the fly read API) index creation is deliberately
 * skipped — the scrape job / migration owns it. Locally and in the {@code scrape}
 * job it ensures the indexes exist. {@code ensureIndex} is idempotent, so
 * repeated runs are safe.</p>
 *
 * <p>Runs early ({@link Order} low) so indexes exist before seeding or ingestion.</p>
 *
 * <p>Indexes created:</p>
 * <ul>
 *   <li>{@code deals.dedupKey} — UNIQUE (dedup correctness)</li>
 *   <li>{@code deals.{destinationId:1, checkIn:1, priceCents:1}} — the real query shape</li>
 *   <li>{@code deals.staleAfter} — TTL (staleness sweep)</li>
 *   <li>{@code scrapeRuns.expiresAt} — TTL (run retention / M0 headroom)</li>
 *   <li>{@code scrapeLocks.leaseExpiresAt} — TTL backstop for a wedged lease</li>
 * </ul>
 */
@Component
@Profile("!prod")
@Order(0)
public class IndexInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);

    private final MongoTemplate mongoTemplate;

    public IndexInitializer(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureDealIndexes();
        ensureScrapeRunIndexes();
        ensureScrapeLockIndexes();
        log.info("Mongo indexes ensured (auto-index-creation disabled; created explicitly)");
    }

    private void ensureDealIndexes() {
        IndexOperations ops = mongoTemplate.indexOps(Deal.class);

        // Unique dedupKey — the heart of dedup. A 1-cent price change must not
        // create a duplicate, so price is NOT part of this key.
        ops.ensureIndex(new Index()
                .named("uq_dedupKey")
                .on("dedupKey", Sort.Direction.ASC)
                .unique());

        // Compound index matching the real query shape (filter by destination +
        // check-in range, then sort/scan by price).
        ops.ensureIndex(new Index()
                .named("ix_destination_checkin_price")
                .on("destinationId", Sort.Direction.ASC)
                .on("checkIn", Sort.Direction.ASC)
                .on("priceCents", Sort.Direction.ASC));

        // TTL: remove deals not seen for N days (staleAfter = lastSeenAt + N).
        // expireAfter = 0 means "expire exactly at the date stored in the field".
        ops.ensureIndex(new Index()
                .named("ttl_staleAfter")
                .on("staleAfter", Sort.Direction.ASC)
                .expire(Duration.ZERO));
    }

    private void ensureScrapeRunIndexes() {
        IndexOperations ops = mongoTemplate.indexOps(ScrapeRun.class);
        ops.ensureIndex(new Index()
                .named("ttl_expiresAt")
                .on("expiresAt", Sort.Direction.ASC)
                .expire(Duration.ZERO));
    }

    private void ensureScrapeLockIndexes() {
        IndexOperations ops = mongoTemplate.indexOps(ScrapeLock.class);
        // Backstop: even if release logic is skipped on a hard crash, the lock
        // document self-deletes shortly after the lease expires.
        ops.ensureIndex(new Index()
                .named("ttl_leaseExpiresAt")
                .on("leaseExpiresAt", Sort.Direction.ASC)
                .expire(Duration.ZERO));
    }
}
