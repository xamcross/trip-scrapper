package com.tripscrapper.ingest.source.fixture;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Parsed shape of a bundled fixture file under {@code resources/fixtures}.
 * Each file holds property "templates" for one destination; the fixture source
 * stamps the active stay window's dates onto each template.
 *
 * @param destinationId the destination these properties belong to
 * @param properties    property templates (may be empty for a zero-results case)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FixtureFile(String destinationId, List<FixtureProperty> properties) {

    /**
     * A single property template, with raw (pre-normalization) prices and the
     * source currency so the fixture exercises {@code CurrencyNormalizer}.
     *
     * @param propertyName   property/hotel name
     * @param amount         current major-unit price (decimal string)
     * @param originalAmount pre-discount major-unit price (decimal string)
     * @param currency       ISO-4217 currency of the amounts
     * @param category       open enum (e.g. {@code GETAWAY})
     * @param channel        open enum (e.g. {@code WEB})
     * @param bookingPath    booking.com path component for the deep link
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FixtureProperty(
            String propertyName,
            String amount,
            String originalAmount,
            String currency,
            String category,
            String channel,
            String bookingPath
    ) {
    }
}
