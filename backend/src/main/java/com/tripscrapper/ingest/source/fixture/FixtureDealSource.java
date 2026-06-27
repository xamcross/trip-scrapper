package com.tripscrapper.ingest.source.fixture;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.domain.service.CurrencyNormalizer;
import com.tripscrapper.domain.service.WeekendWindow;
import com.tripscrapper.ingest.source.BookingUrlBuilder;
import com.tripscrapper.ingest.source.DealSource;
import com.tripscrapper.ingest.source.DealSourceException;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * {@link DealSource} backed by bundled JSON fixtures (TS-201) so the full
 * ingestion pipeline runs end-to-end today, before the live adapter (TS-001) is
 * ready. Active by default ({@code tripscrapper.scrape.source=fixture}).
 *
 * <p>For a profile's destination it loads {@code fixtures/deals-{destinationId}.json},
 * stamps the active stay window's dates onto each property template, normalizes
 * the source currency to EUR cents via {@link CurrencyNormalizer}, and builds the
 * booking.com deep link. A missing fixture yields an empty list (a legitimate
 * zero-results case).</p>
 */
@Component
@ConditionalOnProperty(name = "tripscrapper.scrape.source", havingValue = "fixture", matchIfMissing = true)
public class FixtureDealSource implements DealSource {

    private static final Logger log = LoggerFactory.getLogger(FixtureDealSource.class);

    private final ObjectMapper objectMapper;
    private final CurrencyNormalizer currencyNormalizer;

    public FixtureDealSource(ObjectMapper objectMapper, CurrencyNormalizer currencyNormalizer) {
        this.objectMapper = objectMapper;
        this.currencyNormalizer = currencyNormalizer;
    }

    @Override
    public String name() {
        return "fixture";
    }

    @Override
    public List<NormalizedDeal> fetch(SearchProfile profile, Destination destination, WeekendWindow window) {
        FixtureFile fixture = loadFixture(destination.id());
        if (fixture == null || fixture.properties() == null || fixture.properties().isEmpty()) {
            log.debug("No fixture deals for destination {} (zero-results case)", destination.id());
            return List.of();
        }

        List<NormalizedDeal> deals = new ArrayList<>(fixture.properties().size());
        for (FixtureFile.FixtureProperty p : fixture.properties()) {
            long priceCents = currencyNormalizer.toEurCents(p.amount(), p.currency());
            long originalCents = currencyNormalizer.toEurCents(p.originalAmount(), p.currency());

            String bookingUrl = BookingUrlBuilder.build(
                    p.bookingPath(),
                    destination.bookingDestId(),
                    window.checkIn(),
                    window.checkOut(),
                    null); // no affiliate id held for the MVP

            // The profile defines the taxonomy; fall back to the fixture's own
            // values when a field is absent on the profile.
            String category = p.category() != null ? p.category() : profile.category();
            String channel = p.channel() != null ? p.channel() : profile.channel();

            deals.add(new NormalizedDeal(
                    destination.id(),
                    p.propertyName(),
                    window.checkIn(),
                    window.checkOut(),
                    priceCents,
                    originalCents,
                    category,
                    profile.stayPattern(),
                    channel,
                    bookingUrl));
        }
        return deals;
    }

    /**
     * Load and parse the fixture for a destination, or {@code null} if none is
     * bundled. Exposed for tests.
     *
     * @param destinationId the destination id (used in the file name)
     * @return parsed fixture, or {@code null} when the resource is absent
     */
    public FixtureFile loadFixture(String destinationId) {
        String path = "fixtures/deals-" + destinationId + ".json";
        ClassPathResource resource = new ClassPathResource(path);
        if (!resource.exists()) {
            return null;
        }
        try (InputStream in = resource.getInputStream()) {
            return objectMapper.readValue(in, FixtureFile.class);
        } catch (IOException e) {
            throw new DealSourceException("Failed to read fixture " + path, e);
        }
    }
}
