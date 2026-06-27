package com.tripscrapper.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Mongo-based run-lock document (BACKLOG R8 / TS-207). A single well-known
 * {@code _id} ({@link #LOCK_ID}) is leased via {@code findAndModify} so
 * overlapping/duplicate cron fires can't double-run the ingestion job. The lease
 * auto-expires ({@link #leaseExpiresAt}) so a crashed run doesn't wedge the lock
 * forever.
 *
 * @param id             fixed lock id ({@link #LOCK_ID})
 * @param owner          opaque owner token (e.g. the run id) holding the lease
 * @param acquiredAt     when the lease was acquired
 * @param leaseExpiresAt when the lease auto-expires and may be re-acquired
 */
@Document(collection = "scrapeLocks")
public record ScrapeLock(
        @Id String id,
        String owner,
        Instant acquiredAt,
        Instant leaseExpiresAt
) {
    /** The single lock document id for the daily ingestion job. */
    public static final String LOCK_ID = "scrape-run-lock";
}
