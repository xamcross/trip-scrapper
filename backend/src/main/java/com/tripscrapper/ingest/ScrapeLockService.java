package com.tripscrapper.ingest;

import com.tripscrapper.config.TripScrapperProperties;
import com.tripscrapper.domain.ScrapeLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Mongo run-lock (BACKLOG R8 / TS-207). A single lease document
 * ({@link ScrapeLock#LOCK_ID}) is acquired via {@code findAndModify} so
 * overlapping/duplicate cron fires can't double-run the ingestion job. The lease
 * auto-expires after a TTL, so a crashed run doesn't wedge the lock.
 *
 * <p>Acquisition semantics: the upsert matches the lock id only when there is no
 * unexpired lease (no document, or {@code leaseExpiresAt <= now}). If a valid
 * lease is held by another owner, the upsert tries to insert a duplicate
 * {@code _id} and Mongo raises a duplicate-key error — interpreted as "not
 * acquired".</p>
 */
@Service
public class ScrapeLockService {

    private static final Logger log = LoggerFactory.getLogger(ScrapeLockService.class);

    private final MongoTemplate mongoTemplate;
    private final Clock clock;
    private final Duration leaseTtl;

    public ScrapeLockService(MongoTemplate mongoTemplate, Clock clock, TripScrapperProperties properties) {
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
        this.leaseTtl = Duration.ofMinutes(properties.scrape().lockTtlMinutes());
    }

    /**
     * Try to acquire the lock for {@code owner}.
     *
     * @param owner an opaque token identifying this run (e.g. the run id)
     * @return the held {@link ScrapeLock} if acquired, otherwise empty
     */
    public Optional<ScrapeLock> tryAcquire(String owner) {
        Instant now = clock.instant();
        Instant expires = now.plus(leaseTtl);

        // Match the lock only if it's free: missing or with an expired lease.
        Query query = new Query(Criteria.where("_id").is(ScrapeLock.LOCK_ID)
                .orOperator(
                        Criteria.where("leaseExpiresAt").lte(now),
                        Criteria.where("leaseExpiresAt").exists(false)));

        Update update = new Update()
                .set("owner", owner)
                .set("acquiredAt", now)
                .set("leaseExpiresAt", expires)
                .setOnInsert("_id", ScrapeLock.LOCK_ID);

        FindAndModifyOptions options = FindAndModifyOptions.options()
                .upsert(true)
                .returnNew(true);

        try {
            ScrapeLock acquired = mongoTemplate.findAndModify(query, update, options, ScrapeLock.class);
            if (acquired != null && owner.equals(acquired.owner())) {
                log.info("Acquired scrape lock '{}' for owner {} (lease until {})",
                        ScrapeLock.LOCK_ID, owner, expires);
                return Optional.of(acquired);
            }
            return Optional.empty();
        } catch (DuplicateKeyException e) {
            // A valid lease is held by someone else (upsert tried to insert a dup _id).
            log.warn("Scrape lock '{}' is already held; not acquiring", ScrapeLock.LOCK_ID);
            return Optional.empty();
        }
    }

    /**
     * Release the lock if (and only if) {@code owner} still holds it.
     *
     * @param owner the owner token that acquired the lease
     */
    public void release(String owner) {
        Query query = new Query(Criteria.where("_id").is(ScrapeLock.LOCK_ID)
                .and("owner").is(owner));
        mongoTemplate.remove(query, ScrapeLock.class);
        log.info("Released scrape lock '{}' for owner {}", ScrapeLock.LOCK_ID, owner);
    }
}
