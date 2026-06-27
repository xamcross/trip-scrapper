package com.tripscrapper.domain.service;

import com.tripscrapper.config.TripScrapperProperties;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Keeps only qualifying deals (BACKLOG §2, TS-203): the configured category
 * (default {@code GETAWAY}) AND a server-computed {@code discountPct} at or above
 * the configured threshold (default 10%). Non-discounted or wrong-category deals
 * are rejected.
 *
 * <p>The discount percent is taken from {@link NormalizedDeal#discountPct()},
 * which is computed from the normalized prices — never trusted from the source
 * page (TS-210).</p>
 */
@Component
public class DiscountFilter {

    private final int minPct;
    private final String requiredCategory;

    public DiscountFilter(TripScrapperProperties properties) {
        this.minPct = properties.discount().minPct();
        this.requiredCategory = properties.discount().category();
    }

    /** Whether a single deal qualifies. */
    public boolean accepts(NormalizedDeal deal) {
        if (deal == null) {
            return false;
        }
        boolean categoryMatches = requiredCategory.equalsIgnoreCase(safe(deal.category()));
        return categoryMatches && deal.discountPct() >= minPct;
    }

    /** Filter a batch, preserving order. */
    public List<NormalizedDeal> filter(List<NormalizedDeal> deals) {
        return deals.stream().filter(this::accepts).toList();
    }

    public int minPct() {
        return minPct;
    }

    public String requiredCategory() {
        return requiredCategory;
    }

    private static String safe(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
