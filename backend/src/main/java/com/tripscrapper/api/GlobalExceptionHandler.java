package com.tripscrapper.api;

import com.tripscrapper.api.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Global error handler producing the contract's exact error shape
 * (API-CONTRACT § Errors): {@code timestamp, status, error, message, path,
 * fieldErrors[]}. 400 for validation, 404 for unknown route, 500 otherwise.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    /** Cross-field / sort-token validation (our own exception). */
    @ExceptionHandler(InvalidQueryException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidQuery(InvalidQueryException ex,
                                                               HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fieldErrors =
                List.of(new ApiErrorResponse.FieldError(ex.getField(), ex.getMessage()));
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), request, fieldErrors);
    }

    /**
     * {@code @Min}/{@code @Max} etc. on controller method params. In Spring
     * Framework 7 these raise {@link HandlerMethodValidationException}; results
     * are read via {@code getParameterValidationResults()} (the non-deprecated
     * API; {@code getAllValidationResults()} was deprecated in 6.2).
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleHandlerMethodValidation(
            HandlerMethodValidationException ex, HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fieldErrors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String field = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error ->
                    fieldErrors.add(new ApiErrorResponse.FieldError(field, error.getDefaultMessage())));
        });
        String message = fieldErrors.isEmpty()
                ? "Validation failed"
                : fieldErrors.getFirst().field() + " " + fieldErrors.getFirst().message();
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    /** {@code ConstraintViolationException} (method-level validation fallback). */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fieldErrors = new ArrayList<>();
        for (ConstraintViolation<?> v : ex.getConstraintViolations()) {
            String field = lastPathNode(v.getPropertyPath().toString());
            fieldErrors.add(new ApiErrorResponse.FieldError(field, v.getMessage()));
        }
        String message = fieldErrors.isEmpty()
                ? "Validation failed"
                : fieldErrors.getFirst().field() + " " + fieldErrors.getFirst().message();
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    /** {@code @RequestBody}/model validation (kept for completeness). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fieldErrors = new ArrayList<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.add(new ApiErrorResponse.FieldError(fe.getField(), fe.getDefaultMessage()));
        }
        String message = fieldErrors.isEmpty()
                ? "Validation failed"
                : fieldErrors.getFirst().field() + " " + fieldErrors.getFirst().message();
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    /** Bad scalar type (e.g. non-date dateFrom, non-numeric priceMin). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String field = ex.getName();
        String message = "invalid value for '" + field + "'";
        List<ApiErrorResponse.FieldError> fieldErrors =
                List.of(new ApiErrorResponse.FieldError(field, "invalid value"));
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    /** Missing required param. */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex, HttpServletRequest request) {
        String field = ex.getParameterName();
        String message = field + " is required";
        List<ApiErrorResponse.FieldError> fieldErrors =
                List.of(new ApiErrorResponse.FieldError(field, "is required"));
        return build(HttpStatus.BAD_REQUEST, message, request, fieldErrors);
    }

    /** Unknown route -> 404 with the same body shape. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(NoResourceFoundException ex,
                                                           HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "Resource not found", request, null);
    }

    /** Catch-all -> 500. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleGeneric(Exception ex, HttpServletRequest request) {
        log.error("Unhandled exception for {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", request, null);
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status,
                                                   String message,
                                                   HttpServletRequest request,
                                                   List<ApiErrorResponse.FieldError> fieldErrors) {
        List<ApiErrorResponse.FieldError> errors =
                (fieldErrors == null || fieldErrors.isEmpty()) ? null : fieldErrors;
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(clock),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI(),
                errors);
        return ResponseEntity.status(status).body(body);
    }

    private static String lastPathNode(String propertyPath) {
        int idx = propertyPath.lastIndexOf('.');
        return idx >= 0 ? propertyPath.substring(idx + 1) : propertyPath;
    }
}
