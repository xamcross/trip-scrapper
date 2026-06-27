package com.tripscrapper.api.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Facets/metadata response (API-CONTRACT GET /api/facets). Drives the
 * dashboard's data-driven filters. Shape matches the contract exactly.
 *
 * @param destinations           available destinations
 * @param categories             distinct categories present in the data
 * @param stayPatterns           distinct stay patterns present in the data
 * @param priceRange             min/max current price (EUR cents) across deals
 * @param dateRange              min/max check-in date across deals
 * @param lastSuccessfulScrapeAt finish time of the latest successful run (nullable)
 * @param currency               always {@code EUR}
 */
public record FacetsResponse(
        List<DestinationFacet> destinations,
        List<String> categories,
        List<String> stayPatterns,
        PriceRange priceRange,
        DateRange dateRange,
        Instant lastSuccessfulScrapeAt,
        String currency
) {

    /**
     * @param id      destination id
     * @param name    display name
     * @param country country name
     * @param slug    URL slug
     */
    public record DestinationFacet(String id, String name, String country, String slug) {
    }

    /**
     * @param minCents minimum current price across deals (EUR cents), nullable
     * @param maxCents maximum current price across deals (EUR cents), nullable
     */
    public record PriceRange(Long minCents, Long maxCents) {
    }

    /**
     * @param from earliest check-in across deals, nullable
     * @param to   latest check-in across deals, nullable
     */
    public record DateRange(LocalDate from, LocalDate to) {
    }
}
