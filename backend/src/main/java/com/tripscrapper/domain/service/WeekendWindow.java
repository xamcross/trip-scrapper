package com.tripscrapper.domain.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * A single Fri-&gt;Sun stay window.
 *
 * @param checkIn check-in date (a Friday)
 * @param checkOut check-out date (the following Sunday)
 */
public record WeekendWindow(LocalDate checkIn, LocalDate checkOut) {

    public WeekendWindow {
        if (checkIn == null || checkOut == null) {
            throw new IllegalArgumentException("checkIn and checkOut must not be null");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new IllegalArgumentException("checkOut must be after checkIn");
        }
    }

    /** Number of nights in this window (calendar-day difference). */
    public int nights() {
        return (int) ChronoUnit.DAYS.between(checkIn, checkOut);
    }
}
