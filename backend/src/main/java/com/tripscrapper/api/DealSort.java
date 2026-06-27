package com.tripscrapper.api;

import org.springframework.data.domain.Sort;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Allowed sort keys for {@code GET /api/deals} (API-CONTRACT). The wire value is
 * the contract token (e.g. {@code discount_desc}); {@link #toSort()} maps it to a
 * Spring Data {@link Sort}.
 */
public enum DealSort {

    PRICE_ASC("price_asc", Sort.by(Sort.Direction.ASC, "priceCents")),
    PRICE_DESC("price_desc", Sort.by(Sort.Direction.DESC, "priceCents")),
    DISCOUNT_DESC("discount_desc", Sort.by(Sort.Direction.DESC, "discountPct")),
    CHECKIN_ASC("checkin_asc", Sort.by(Sort.Direction.ASC, "checkIn"));

    /** Default sort per the contract. */
    public static final DealSort DEFAULT = DISCOUNT_DESC;

    private final String token;
    private final Sort sort;

    DealSort(String token, Sort sort) {
        this.token = token;
        this.sort = sort;
    }

    public String token() {
        return token;
    }

    /**
     * Mongo sort, with a stable tiebreaker on {@code _id} so paging is
     * deterministic when the primary key has ties.
     */
    public Sort toSort() {
        return sort.and(Sort.by(Sort.Direction.ASC, "_id"));
    }

    /**
     * Parse a contract token (case-insensitive). Returns the default for null/blank.
     *
     * @param value the wire token
     * @return the matching sort
     * @throws IllegalArgumentException if the token is not a valid sort key
     */
    public static DealSort fromToken(String value) {
        if (value == null || value.isBlank()) {
            return DEFAULT;
        }
        String normalized = value.trim().toLowerCase();
        return Arrays.stream(values())
                .filter(s -> s.token.equals(normalized))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "must be one of " + allowedTokens()));
    }

    public static String allowedTokens() {
        return Arrays.stream(values()).map(DealSort::token).collect(Collectors.joining(", "));
    }
}
