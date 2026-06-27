package com.tripscrapper.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Parsed, validated filter for {@code GET /api/deals}. Built by the controller
 * from the request params; consumed by {@code DealQueryService}.
 *
 * @param dateFrom       check-in &ge; dateFrom (nullable)
 * @param dateTo         check-in &le; dateTo (nullable)
 * @param priceMin       current price &ge; priceMin, EUR cents (nullable)
 * @param priceMax       current price &le; priceMax, EUR cents (nullable)
 * @param destinationIds one or more destination ids (nullable/empty = any)
 * @param category       open enum filter (nullable = any)
 * @param stayPattern    open enum filter (nullable = any)
 * @param sort           sort key
 * @param page           zero-based page index
 * @param size           page size (already capped 1..100)
 */
public record DealQuery(
        LocalDate dateFrom,
        LocalDate dateTo,
        Long priceMin,
        Long priceMax,
        List<String> destinationIds,
        String category,
        String stayPattern,
        DealSort sort,
        int page,
        int size
) {
}
