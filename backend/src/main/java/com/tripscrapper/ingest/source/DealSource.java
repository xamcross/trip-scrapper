package com.tripscrapper.ingest.source;

import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.domain.service.WeekendWindow;

import java.util.List;

/**
 * Swappable ingestion port (BACKLOG §6.5, TS-201). Abstracts deal acquisition so
 * a fixture source, a scraping adapter, or a future API source can drop in
 * without touching persistence or the API.
 *
 * <p>Implementations must return deals already normalized to EUR integer cents
 * and total-stay pricing ({@link NormalizedDeal}).</p>
 */
public interface DealSource {

    /**
     * Fetch normalized deals for a single profile + stay window.
     *
     * @param profile     the enabled search profile to query
     * @param destination the resolved destination for {@code profile}
     * @param window      the Fri-&gt;Sun stay window to query
     * @return normalized deals (may be empty); never {@code null}
     * @throws DealSourceException if acquisition fails for this profile/window
     */
    List<NormalizedDeal> fetch(SearchProfile profile, Destination destination, WeekendWindow window);

    /** A short identifier for logging/diagnostics (e.g. {@code "fixture"}). */
    String name();
}
