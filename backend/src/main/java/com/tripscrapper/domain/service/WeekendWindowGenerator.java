package com.tripscrapper.domain.service;

import com.tripscrapper.config.TripScrapperProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates the next N upcoming Fri-&gt;Sun weekend windows in the canonical
 * timezone (BACKLOG §2, TS-202).
 *
 * <p>"Today" is derived from an injected {@link Clock} pinned to Europe/Brussels,
 * so the result is deterministic and unit-testable. Because the generator works
 * purely in {@link LocalDate} space and steps a whole week at a time,
 * month/year/DST boundaries are handled correctly for free: adding 7 days to a
 * {@code LocalDate} never lands on a non-existent civil date, and DST has no
 * effect on date arithmetic (only on instants).</p>
 *
 * <p>Definition: a window's check-in is a Friday and its check-out is the
 * immediately following Sunday (2 nights). The first window is the next Friday
 * that is &ge; today (if today is a Friday, today is included).</p>
 */
@Component
public class WeekendWindowGenerator {

    private final Clock clock;
    private final int defaultHorizon;

    public WeekendWindowGenerator(Clock clock, TripScrapperProperties properties) {
        this.clock = clock;
        this.defaultHorizon = properties.weekend().horizon();
    }

    /** Generate windows using the configured default horizon. */
    public List<WeekendWindow> upcomingWindows() {
        return upcomingWindows(defaultHorizon);
    }

    /**
     * Generate the next {@code horizon} Fri-&gt;Sun windows starting from today
     * (in the canonical timezone).
     *
     * @param horizon number of windows to generate (must be &gt; 0)
     * @return immutable list of windows, earliest first
     */
    public List<WeekendWindow> upcomingWindows(int horizon) {
        return windowsFrom(LocalDate.now(clock), horizon);
    }

    /**
     * Generate {@code horizon} Fri-&gt;Sun windows starting from {@code today}.
     * Exposed (package logic) for deterministic testing of boundary dates.
     *
     * @param today   the reference "today"
     * @param horizon number of windows to generate (must be &gt; 0)
     * @return immutable list of windows, earliest first
     */
    public List<WeekendWindow> windowsFrom(LocalDate today, int horizon) {
        if (horizon <= 0) {
            throw new IllegalArgumentException("horizon must be > 0, was " + horizon);
        }

        // First Friday that is today or later. If today IS Friday, keep it.
        LocalDate firstFriday = today.getDayOfWeek() == DayOfWeek.FRIDAY
                ? today
                : today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY));

        List<WeekendWindow> windows = new ArrayList<>(horizon);
        LocalDate friday = firstFriday;
        for (int i = 0; i < horizon; i++) {
            LocalDate sunday = friday.plusDays(2); // Fri -> Sun = 2 nights
            windows.add(new WeekendWindow(friday, sunday));
            friday = friday.plusWeeks(1); // whole-week step crosses month/year safely
        }
        return List.copyOf(windows);
    }
}
