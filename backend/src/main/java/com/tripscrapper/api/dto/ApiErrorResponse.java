package com.tripscrapper.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/**
 * Consistent error body (API-CONTRACT § Errors). Shape matches the contract
 * exactly. {@code fieldErrors} is omitted when empty.
 *
 * @param timestamp   when the error occurred (RFC-3339)
 * @param status      HTTP status code
 * @param error       HTTP reason phrase (e.g. {@code Bad Request})
 * @param message     human-readable message
 * @param path        request path
 * @param fieldErrors per-field validation errors (omitted when empty)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldError> fieldErrors
) {

    /**
     * @param field   the offending field/parameter name
     * @param message the validation message
     */
    public record FieldError(String field, String message) {
    }
}
