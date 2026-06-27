package com.tripscrapper.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A unit of work for the daily run (BACKLOG §6.1, §7):
 * {@code {destination, stayPattern, category, channel}}. The job iterates over
 * all <em>enabled</em> profiles. Adding a new trip length / channel / destination
 * is a new profile row — no scheduler code change.
 *
 * <p>{@code category}, {@code stayPattern} and {@code channel} are open enums
 * stored as plain strings so new values need no migration.</p>
 *
 * @param id            opaque profile id ({@code _id})
 * @param destinationId references {@link Destination#id()}
 * @param stayPattern   e.g. {@code WEEKEND} (open enum)
 * @param category      e.g. {@code GETAWAY} (open enum)
 * @param channel       e.g. {@code WEB} (open enum)
 * @param enabled       whether this profile participates in the daily run
 */
@Document(collection = "searchProfiles")
public record SearchProfile(
        @Id String id,
        String destinationId,
        String stayPattern,
        String category,
        String channel,
        boolean enabled
) {
}
