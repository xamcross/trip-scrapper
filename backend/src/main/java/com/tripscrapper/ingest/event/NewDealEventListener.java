package com.tripscrapper.ingest.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Default no-op sink for {@link NewDealEvent} (TS-209). It only logs at debug
 * level — the seam exists so future alert delivery (email/push) can subscribe
 * without touching ingestion.
 */
@Component
public class NewDealEventListener {

    private static final Logger log = LoggerFactory.getLogger(NewDealEventListener.class);

    @EventListener
    public void onNewDeal(NewDealEvent event) {
        // No-op by design (extension seam). Future: enqueue an alert here.
        if (log.isDebugEnabled()) {
            log.debug("New deal inserted: dedupKey={} destination={} property={}",
                    event.deal().dedupKey(),
                    event.deal().destinationId(),
                    event.deal().propertyName());
        }
    }
}
