package com.tripscrapper.ingest.source;

import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Builds booking.com deep links (the {@code bookingUrl} in the contract). Shared
 * by the fixture source and the live adapter so links are consistent.
 *
 * <p>The affiliate {@code aid} param is added only when an affiliate id is
 * configured. No partner account is held for the MVP (BACKLOG R2), so it is
 * normally omitted — the contract states {@code aid} is included "when
 * available".</p>
 */
public final class BookingUrlBuilder {

    /** booking.com expects dates as {@code yyyy-MM-dd} in checkin/checkout params. */
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    public static final String BASE = "https://www.booking.com";

    private BookingUrlBuilder() {
    }

    /**
     * Build a property deep link with the stay window encoded as query params.
     *
     * @param path          booking.com path (e.g. {@code /hotel/fr/example.html})
     * @param bookingDestId destination identifier (booking.com {@code dest_id}); may be null/blank
     * @param checkIn       check-in date
     * @param checkOut      check-out date
     * @param affiliateId   affiliate {@code aid}; null/blank to omit
     * @return absolute booking.com URL
     */
    public static String build(String path,
                               String bookingDestId,
                               LocalDate checkIn,
                               LocalDate checkOut,
                               String affiliateId) {
        UriComponentsBuilder builder = UriComponentsBuilder
                .fromUriString(BASE)
                .path(path == null ? "" : path)
                .queryParam("checkin", DATE.format(checkIn))
                .queryParam("checkout", DATE.format(checkOut));
        if (bookingDestId != null && !bookingDestId.isBlank()) {
            builder.queryParam("dest_id", bookingDestId);
        }
        if (affiliateId != null && !affiliateId.isBlank()) {
            builder.queryParam("aid", affiliateId);
        }
        return builder.build().toUriString();
    }
}
