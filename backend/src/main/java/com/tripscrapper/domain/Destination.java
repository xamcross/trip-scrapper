package com.tripscrapper.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A travel destination the daily job searches (BACKLOG §7).
 *
 * <p>The Mongo {@code _id} is the human-friendly slug (e.g. {@code "paris"}),
 * which also serves as the {@code destinationId} referenced by deals and
 * search profiles.</p>
 *
 * @param id            slug used as {@code _id} and as {@code destinationId} (e.g. {@code paris})
 * @param name          display name (e.g. {@code Paris})
 * @param country       country name (e.g. {@code France})
 * @param bookingDestId booking.com destination identifier used when building search URLs
 * @param slug          URL slug (mirrors {@code id}; kept explicit for the facets contract)
 * @param enabled       whether this destination is included in the daily run
 */
@Document(collection = "destinations")
public record Destination(
        @Id String id,
        String name,
        String country,
        String bookingDestId,
        String slug,
        boolean enabled
) {
}
