package com.tripscrapper.ingest.source;

import java.time.LocalDate;

/**
 * A deal as produced by a {@link DealSource}, already normalized to EUR integer
 * cents and total-stay pricing (TS-210). The ingestion pipeline computes the
 * {@code dedupKey} and lifecycle timestamps when persisting, so those are not
 * part of this DTO.
 *
 * <p>Open enums ({@code category}, {@code stayPattern}, {@code channel}) are
 * carried as strings.</p>
 *
 * @param destinationId      destination slug/id this deal belongs to
 * @param propertyName       property/hotel name
 * @param checkIn            check-in date
 * @param checkOut           check-out date
 * @param priceCents         current total-stay price, EUR cents
 * @param originalPriceCents pre-discount total-stay price, EUR cents
 * @param category           open enum (e.g. {@code GETAWAY})
 * @param stayPattern        open enum (e.g. {@code WEEKEND})
 * @param channel            open enum (e.g. {@code WEB})
 * @param bookingUrl         deep link out to booking.com
 */
public record NormalizedDeal(
        String destinationId,
        String propertyName,
        LocalDate checkIn,
        LocalDate checkOut,
        long priceCents,
        long originalPriceCents,
        String category,
        String stayPattern,
        String channel,
        String bookingUrl
) {

    /**
     * Server-computed discount percent from the normalized prices (TS-210:
     * {@code discountPct} is computed server-side, never trusted from the page).
     * Returns 0 when there is no positive original price or no reduction.
     *
     * @return integer discount percent, floored, in {@code [0, 100]}
     */
    public int discountPct() {
        if (originalPriceCents <= 0 || priceCents >= originalPriceCents) {
            return 0;
        }
        long diff = originalPriceCents - priceCents;
        return (int) (diff * 100L / originalPriceCents);
    }

    /** Number of nights (calendar-day difference between check-out and check-in). */
    public int nights() {
        return (int) java.time.temporal.ChronoUnit.DAYS.between(checkIn, checkOut);
    }
}
