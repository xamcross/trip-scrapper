package com.tripscrapper.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

/**
 * Typed application configuration, bound from the {@code tripscrapper.*} keys.
 * Immutable record-based properties (constructor binding).
 *
 * @param timezone   canonical IANA timezone id (e.g. {@code Europe/Brussels})
 * @param cors       CORS settings for the public read API
 * @param weekend    weekend-window generation settings
 * @param discount   discount-filter settings
 * @param deal       deal lifecycle settings
 * @param scrape     ingestion-job settings
 * @param scraperun  ScrapeRun retention settings
 */
@ConfigurationProperties(prefix = "tripscrapper")
public record TripScrapperProperties(
        @DefaultValue("Europe/Brussels") String timezone,
        @DefaultValue Cors cors,
        @DefaultValue Weekend weekend,
        @DefaultValue Discount discount,
        @DefaultValue Deal deal,
        @DefaultValue Scrape scrape,
        @DefaultValue ScrapeRun scraperun
) {

    /**
     * @param allowedOrigins comma-separated list (bound to a {@code List}) of
     *                       allowed CORS origins for {@code /api/**}
     */
    public record Cors(@DefaultValue("http://localhost:4200") List<String> allowedOrigins) {
    }

    /**
     * @param horizon number of upcoming Fri->Sun windows to generate
     */
    public record Weekend(@DefaultValue("8") int horizon) {
    }

    /**
     * @param minPct   minimum discount percent to keep a deal
     * @param category category that qualifies as a getaway
     */
    public record Discount(
            @DefaultValue("10") int minPct,
            @DefaultValue("GETAWAY") String category
    ) {
    }

    /**
     * @param staleAfterDays days after {@code lastSeenAt} before a deal is
     *                       TTL-removed
     */
    public record Deal(@DefaultValue("3") int staleAfterDays) {
    }

    /**
     * @param source          {@code fixture} or {@code bookingcom}
     * @param lockTtlMinutes  run-lock lease duration
     * @param requestDelayMs  per-request politeness delay for live adapters
     */
    public record Scrape(
            @DefaultValue("fixture") String source,
            @DefaultValue("30") int lockTtlMinutes,
            @DefaultValue("0") long requestDelayMs
    ) {
    }

    /**
     * @param retentionDays days a ScrapeRun document is kept before TTL pruning
     */
    public record ScrapeRun(@DefaultValue("30") int retentionDays) {
    }
}
