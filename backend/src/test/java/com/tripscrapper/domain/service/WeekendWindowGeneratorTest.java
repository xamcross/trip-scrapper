package com.tripscrapper.domain.service;

import com.tripscrapper.config.TripScrapperProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WeekendWindowGeneratorTest {

    private static final ZoneId BRUSSELS = ZoneId.of("Europe/Brussels");

    private WeekendWindowGenerator generatorWithHorizon(int horizon) {
        TripScrapperProperties props = new TripScrapperProperties(
                "Europe/Brussels",
                new TripScrapperProperties.Cors(List.of()),
                new TripScrapperProperties.Weekend(horizon),
                new TripScrapperProperties.Discount(10, "GETAWAY"),
                new TripScrapperProperties.Deal(3),
                new TripScrapperProperties.Scrape("fixture", 30, 0),
                new TripScrapperProperties.ScrapeRun(30));
        // Clock value is irrelevant for windowsFrom(...) tests.
        return new WeekendWindowGenerator(Clock.fixed(Instant.EPOCH, BRUSSELS), props);
    }

    @Test
    void everyWindowIsFridayToSundayTwoNights() {
        List<WeekendWindow> windows = generatorWithHorizon(8)
                .windowsFrom(LocalDate.of(2026, 6, 27), 8);

        assertThat(windows).hasSize(8);
        for (WeekendWindow w : windows) {
            assertThat(w.checkIn().getDayOfWeek()).isEqualTo(DayOfWeek.FRIDAY);
            assertThat(w.checkOut().getDayOfWeek()).isEqualTo(DayOfWeek.SUNDAY);
            assertThat(w.nights()).isEqualTo(2);
        }
    }

    @Test
    void windowsAreConsecutiveWeeksEarliestFirst() {
        List<WeekendWindow> windows = generatorWithHorizon(4)
                .windowsFrom(LocalDate.of(2026, 6, 27), 4); // Sat 27 Jun 2026

        // First Friday after Sat 27 Jun is Fri 3 Jul 2026.
        assertThat(windows.get(0).checkIn()).isEqualTo(LocalDate.of(2026, 7, 3));
        assertThat(windows.get(1).checkIn()).isEqualTo(LocalDate.of(2026, 7, 10));
        assertThat(windows.get(2).checkIn()).isEqualTo(LocalDate.of(2026, 7, 17));
        assertThat(windows.get(3).checkIn()).isEqualTo(LocalDate.of(2026, 7, 24));
    }

    @Test
    void whenTodayIsFridayThatFridayIsIncluded() {
        LocalDate friday = LocalDate.of(2026, 7, 3); // a Friday
        List<WeekendWindow> windows = generatorWithHorizon(1).windowsFrom(friday, 1);
        assertThat(windows.get(0).checkIn()).isEqualTo(friday);
        assertThat(windows.get(0).checkOut()).isEqualTo(LocalDate.of(2026, 7, 5));
    }

    @Test
    void crossesMonthBoundary() {
        // Fri 31 Jul 2026 -> checkout Sun 2 Aug 2026.
        List<WeekendWindow> windows = generatorWithHorizon(1).windowsFrom(LocalDate.of(2026, 7, 31), 1);
        assertThat(windows.get(0).checkIn()).isEqualTo(LocalDate.of(2026, 7, 31));
        assertThat(windows.get(0).checkOut()).isEqualTo(LocalDate.of(2026, 8, 2));
    }

    @Test
    void crossesYearBoundary() {
        // From Mon 28 Dec 2026, the next Fridays roll into Jan 2027.
        List<WeekendWindow> windows = generatorWithHorizon(2).windowsFrom(LocalDate.of(2026, 12, 28), 2);
        assertThat(windows.get(0).checkIn()).isEqualTo(LocalDate.of(2027, 1, 1)); // Fri 1 Jan 2027
        assertThat(windows.get(0).checkOut()).isEqualTo(LocalDate.of(2027, 1, 3));
        assertThat(windows.get(1).checkIn()).isEqualTo(LocalDate.of(2027, 1, 8));
    }

    @Test
    void spansSpringDstTransitionWithoutShiftingDates() {
        // EU DST starts on the last Sunday of March (29 Mar 2026). A window whose
        // Sunday checkout lands on the DST day must still be a calendar Sunday and
        // exactly 2 nights — date arithmetic is unaffected by the clock change.
        List<WeekendWindow> windows = generatorWithHorizon(1).windowsFrom(LocalDate.of(2026, 3, 27), 1);
        assertThat(windows.get(0).checkIn()).isEqualTo(LocalDate.of(2026, 3, 27)); // Fri
        assertThat(windows.get(0).checkOut()).isEqualTo(LocalDate.of(2026, 3, 29)); // Sun (DST day)
        assertThat(windows.get(0).nights()).isEqualTo(2);
    }

    @Test
    void usesConfiguredDefaultHorizonViaClock() {
        // upcomingWindows() reads "today" from the clock; pin the clock to a Friday.
        Instant fridayNoon = LocalDate.of(2026, 7, 3)
                .atTime(12, 0).toInstant(ZoneOffset.UTC);
        TripScrapperProperties props = new TripScrapperProperties(
                "Europe/Brussels",
                new TripScrapperProperties.Cors(List.of()),
                new TripScrapperProperties.Weekend(3),
                new TripScrapperProperties.Discount(10, "GETAWAY"),
                new TripScrapperProperties.Deal(3),
                new TripScrapperProperties.Scrape("fixture", 30, 0),
                new TripScrapperProperties.ScrapeRun(30));
        WeekendWindowGenerator generator =
                new WeekendWindowGenerator(Clock.fixed(fridayNoon, BRUSSELS), props);

        List<WeekendWindow> windows = generator.upcomingWindows();
        assertThat(windows).hasSize(3);
        assertThat(windows.get(0).checkIn()).isEqualTo(LocalDate.of(2026, 7, 3));
    }

    @Test
    void rejectsNonPositiveHorizon() {
        WeekendWindowGenerator generator = generatorWithHorizon(8);
        assertThatThrownBy(() -> generator.windowsFrom(LocalDate.of(2026, 6, 27), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
