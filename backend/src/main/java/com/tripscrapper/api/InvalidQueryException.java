package com.tripscrapper.api;

/**
 * Raised for invalid {@code /api/deals} query input that isn't expressible as a
 * single bean-validation constraint (cross-field checks, bad sort token). Mapped
 * to a 400 with a field error by the global error handler.
 */
public class InvalidQueryException extends RuntimeException {

    private final String field;

    public InvalidQueryException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
