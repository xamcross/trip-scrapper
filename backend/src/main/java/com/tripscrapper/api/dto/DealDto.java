package com.tripscrapper.api.dto;

import com.tripscrapper.domain.Deal;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Public deal representation (API-CONTRACT GET /api/deals). Decoupled from the
 * {@link Deal} entity (no entity leakage); built via {@link #from(Deal)}.
 *
 * <p>All money is EUR integer cents; {@code discountPct} is an integer percent;
 * dates are ISO {@code yyyy-MM-dd}; {@code lastSeenAt} is an RFC-3339 timestamp.</p>
 */
public record DealDto(
        String id,
        String destinationId,
        String destinationName,
        String country,
        String propertyName,
        LocalDate checkIn,
        LocalDate checkOut,
        int nights,
        long priceCents,
        long originalPriceCents,
        int discountPct,
        String currency,
        String category,
        String stayPattern,
        String channel,
        String bookingUrl,
        Instant lastSeenAt
) {

    public static DealDto from(Deal deal) {
        return new DealDto(
                deal.id(),
                deal.destinationId(),
                deal.destinationName(),
                deal.country(),
                deal.propertyName(),
                deal.checkIn(),
                deal.checkOut(),
                deal.nights(),
                deal.priceCents(),
                deal.originalPriceCents(),
                deal.discountPct(),
                deal.currency(),
                deal.category(),
                deal.stayPattern(),
                deal.channel(),
                deal.bookingUrl(),
                deal.lastSeenAt());
    }
}
