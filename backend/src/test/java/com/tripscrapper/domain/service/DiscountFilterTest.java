package com.tripscrapper.domain.service;

import com.tripscrapper.config.TripScrapperProperties;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DiscountFilterTest {

    private static final LocalDate IN = LocalDate.of(2026, 7, 3);
    private static final LocalDate OUT = LocalDate.of(2026, 7, 5);

    private DiscountFilter filterWith(int minPct, String category) {
        TripScrapperProperties props = new TripScrapperProperties(
                "Europe/Brussels",
                new TripScrapperProperties.Cors(List.of()),
                new TripScrapperProperties.Weekend(8),
                new TripScrapperProperties.Discount(minPct, category),
                new TripScrapperProperties.Deal(3),
                new TripScrapperProperties.Scrape("fixture", 30, 0),
                new TripScrapperProperties.ScrapeRun(30));
        return new DiscountFilter(props);
    }

    private NormalizedDeal deal(String category, long priceCents, long originalCents) {
        return new NormalizedDeal("paris", "Hotel", IN, OUT,
                priceCents, originalCents, category, "WEEKEND", "WEB", "https://booking/x");
    }

    @Test
    void keepsGetawayAtOrAboveThreshold() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        // 18900 vs 23000 -> ~17% discount.
        assertThat(filter.accepts(deal("GETAWAY", 18900, 23000))).isTrue();
    }

    @Test
    void keepsExactlyAtThreshold() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        // 9000 vs 10000 -> exactly 10%.
        assertThat(filter.accepts(deal("GETAWAY", 9000, 10000))).isTrue();
    }

    @Test
    void rejectsBelowThreshold() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        // 9500 vs 10000 -> 5% < 10%.
        assertThat(filter.accepts(deal("GETAWAY", 9500, 10000))).isFalse();
    }

    @Test
    void rejectsWrongCategory() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        assertThat(filter.accepts(deal("CITYBREAK", 5000, 10000))).isFalse();
    }

    @Test
    void rejectsWhenNoOriginalPrice() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        assertThat(filter.accepts(deal("GETAWAY", 10000, 0))).isFalse();
    }

    @Test
    void rejectsWhenPriceNotReduced() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        assertThat(filter.accepts(deal("GETAWAY", 10000, 10000))).isFalse();
    }

    @Test
    void categoryMatchIsCaseInsensitive() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        assertThat(filter.accepts(deal("getaway", 8000, 10000))).isTrue();
    }

    @Test
    void filterPreservesOrderAndDropsNonQualifying() {
        DiscountFilter filter = filterWith(10, "GETAWAY");
        List<NormalizedDeal> input = List.of(
                deal("GETAWAY", 8000, 10000),    // 20% keep
                deal("GETAWAY", 9900, 10000),    // 1% drop
                deal("CITYBREAK", 5000, 10000),  // wrong category drop
                deal("GETAWAY", 7000, 10000));   // 30% keep
        List<NormalizedDeal> kept = filter.filter(input);
        assertThat(kept).hasSize(2);
        assertThat(kept.get(0).priceCents()).isEqualTo(8000);
        assertThat(kept.get(1).priceCents()).isEqualTo(7000);
    }

    @Test
    void respectsConfigurableThreshold() {
        DiscountFilter strict = filterWith(25, "GETAWAY");
        assertThat(strict.accepts(deal("GETAWAY", 8000, 10000))).isFalse(); // 20% < 25%
        assertThat(strict.accepts(deal("GETAWAY", 7000, 10000))).isTrue();  // 30% >= 25%
    }
}
