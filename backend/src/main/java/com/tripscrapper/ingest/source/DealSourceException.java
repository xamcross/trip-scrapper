package com.tripscrapper.ingest.source;

/**
 * Thrown by a {@link DealSource} when acquisition fails for a profile/window.
 * The orchestrator isolates these per profile so one failure doesn't abort the
 * whole run (TS-205).
 */
public class DealSourceException extends RuntimeException {

    public DealSourceException(String message) {
        super(message);
    }

    public DealSourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
