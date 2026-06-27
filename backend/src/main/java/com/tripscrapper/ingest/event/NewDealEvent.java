package com.tripscrapper.ingest.event;

import com.tripscrapper.domain.Deal;

/**
 * Published exactly when a genuinely new deal is inserted (BACKLOG §6.6, TS-209).
 * Price-only updates to an existing deal do NOT publish this event (the dedupKey
 * excludes price). The default handler is a no-op; future alerting (email/push)
 * subscribes here with no change to ingestion.
 *
 * @param deal the newly inserted deal
 */
public record NewDealEvent(Deal deal) {
}
