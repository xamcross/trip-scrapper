package com.tripscrapper.ingest.source.fixture;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.domain.service.CurrencyNormalizer;
import com.tripscrapper.domain.service.WeekendWindow;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FixtureDealSourceTest {

    private FixtureDealSource source;

    private static final WeekendWindow WINDOW =
            new WeekendWindow(LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5));

    private static final SearchProfile PARIS_PROFILE =
            new SearchProfile("p1", "paris", "WEEKEND", "GETAWAY", "WEB", true);

    private static final Destination PARIS =
            new Destination("paris", "Paris", "France", "-1456928", "paris", true);

    private static final Destination AMSTERDAM =
            new Destination("amsterdam", "Amsterdam", "Netherlands", "-2140479", "amsterdam", true);

    @BeforeEach
    void setUp() {
        source = new FixtureDealSource(new ObjectMapper(), new CurrencyNormalizer());
    }

    @Test
    void loadsParisFixtureAndNormalizesToEurCents() {
        List<NormalizedDeal> deals = source.fetch(PARIS_PROFILE, PARIS, WINDOW);

        // All 5 templates are returned (filtering happens later, in DiscountFilter).
        assertThat(deals).hasSize(5);

        NormalizedDeal eurDeal = deals.stream()
                .filter(d -> d.propertyName().equals("Hôtel Le Marais Example"))
                .findFirst().orElseThrow();
        assertThat(eurDeal.priceCents()).isEqualTo(18900L);
        assertThat(eurDeal.originalPriceCents()).isEqualTo(23000L);
        assertThat(eurDeal.checkIn()).isEqualTo(WINDOW.checkIn());
        assertThat(eurDeal.checkOut()).isEqualTo(WINDOW.checkOut());
        assertThat(eurDeal.stayPattern()).isEqualTo("WEEKEND");
        assertThat(eurDeal.bookingUrl()).startsWith("https://www.booking.com/hotel/fr/le-marais-example.html");
        assertThat(eurDeal.bookingUrl()).contains("checkin=2026-07-03").contains("checkout=2026-07-05");
    }

    @Test
    void convertsMultiCurrencyTemplates() {
        List<NormalizedDeal> deals = source.fetch(PARIS_PROFILE, PARIS, WINDOW);

        // GBP 150 at rate 0.85 -> 176.47 EUR -> 17647 cents.
        NormalizedDeal gbp = deals.stream()
                .filter(d -> d.propertyName().equals("Montmartre Boutique Stay"))
                .findFirst().orElseThrow();
        assertThat(gbp.priceCents()).isEqualTo(17647L);

        // USD 260 at rate 1.08 -> 240.74 EUR -> 24074 cents.
        NormalizedDeal usd = deals.stream()
                .filter(d -> d.propertyName().equals("Latin Quarter Budget Inn"))
                .findFirst().orElseThrow();
        assertThat(usd.priceCents()).isEqualTo(24074L);
    }

    @Test
    void zeroResultsFixtureYieldsEmptyList() {
        List<NormalizedDeal> deals = source.fetch(
                new SearchProfile("a1", "amsterdam", "WEEKEND", "GETAWAY", "WEB", true),
                AMSTERDAM, WINDOW);
        assertThat(deals).isEmpty();
    }

    @Test
    void missingFixtureYieldsEmptyList() {
        Destination unknown = new Destination("atlantis", "Atlantis", "Nowhere", "0", "atlantis", true);
        List<NormalizedDeal> deals = source.fetch(
                new SearchProfile("x", "atlantis", "WEEKEND", "GETAWAY", "WEB", true),
                unknown, WINDOW);
        assertThat(deals).isEmpty();
        assertThat(source.loadFixture("atlantis")).isNull();
    }

    @Test
    void nameIsFixture() {
        assertThat(source.name()).isEqualTo("fixture");
    }
}
