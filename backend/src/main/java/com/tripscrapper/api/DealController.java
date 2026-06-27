package com.tripscrapper.api;

import com.tripscrapper.api.dto.DealDto;
import com.tripscrapper.api.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Public deals API (API-CONTRACT GET /api/deals, TS-301/303/305).
 *
 * <p>Validates and caps inputs, applies the contract's parameter defaults
 * (category=GETAWAY, stayPattern=WEEKEND, sort=discount_desc, page=0, size=24,
 * size capped 1..100), and returns the exact JSON envelope with
 * {@code Cache-Control: public, max-age=300} + an {@code ETag} so Cloudflare can
 * serve reads without waking the backend.</p>
 */
@RestController
@RequestMapping("/api/deals")
@Validated
@Tag(name = "Deals", description = "List discounted weekend getaway deals")
public class DealController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Duration CACHE_TTL = Duration.ofMinutes(5); // public, max-age=300

    private final DealQueryService dealQueryService;

    public DealController(DealQueryService dealQueryService) {
        this.dealQueryService = dealQueryService;
    }

    @Operation(summary = "List/filter/sort/paginate deals")
    @GetMapping
    public ResponseEntity<PageResponse<DealDto>> listDeals(
            @Parameter(description = "Check-in >= this date (ISO yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,

            @Parameter(description = "Check-in <= this date (ISO yyyy-MM-dd)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,

            @Parameter(description = "Current price >= this value (EUR cents)")
            @RequestParam(required = false) @Min(value = 0, message = "must be >= 0") Long priceMin,

            @Parameter(description = "Current price <= this value (EUR cents)")
            @RequestParam(required = false) @Min(value = 0, message = "must be >= 0") Long priceMax,

            @Parameter(description = "One or more destination ids (CSV)")
            @RequestParam(required = false) String destinationId,

            @Parameter(description = "Category filter (open enum)")
            @RequestParam(required = false, defaultValue = "GETAWAY") String category,

            @Parameter(description = "Stay pattern filter (open enum)")
            @RequestParam(required = false, defaultValue = "WEEKEND") String stayPattern,

            @Parameter(description = "Sort key: price_asc | price_desc | discount_desc | checkin_asc")
            @RequestParam(required = false, defaultValue = "discount_desc") String sort,

            @Parameter(description = "Zero-based page index")
            @RequestParam(required = false, defaultValue = "0") @Min(value = 0, message = "must be >= 0") int page,

            @Parameter(description = "Page size (1..100, capped)")
            @RequestParam(required = false, defaultValue = "24")
            @Min(value = 1, message = "must be >= 1") @Max(value = MAX_PAGE_SIZE, message = "must be <= 100") int size
    ) {
        // Cross-field validation that bean validation can't express on params.
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new InvalidQueryException("dateFrom", "must be on or before dateTo");
        }
        if (priceMin != null && priceMax != null && priceMin > priceMax) {
            throw new InvalidQueryException("priceMin", "must be <= priceMax");
        }

        DealSort dealSort = parseSort(sort);
        List<String> destinationIds = parseCsv(destinationId);

        DealQuery query = new DealQuery(
                dateFrom, dateTo,
                priceMin, priceMax,
                destinationIds,
                blankToNull(category),
                blankToNull(stayPattern),
                dealSort,
                page,
                Math.min(size, MAX_PAGE_SIZE));

        PageResponse<DealDto> body = dealQueryService.findDeals(query);

        String etag = computeEtag(body);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(CACHE_TTL).cachePublic())
                .eTag(etag)
                .body(body);
    }

    private static DealSort parseSort(String sort) {
        try {
            return DealSort.fromToken(sort);
        } catch (IllegalArgumentException e) {
            throw new InvalidQueryException("sort", e.getMessage());
        }
    }

    private static List<String> parseCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    /**
     * Weak ETag derived from the page content + paging metadata. Stable for the
     * same data so Cloudflare and conditional requests behave; changes whenever
     * the underlying deals change. Spring compares it against If-None-Match.
     */
    private static String computeEtag(PageResponse<DealDto> body) {
        StringBuilder sb = new StringBuilder()
                .append(body.totalElements()).append(':')
                .append(body.page()).append(':')
                .append(body.size()).append(':')
                .append(body.sort()).append(':');
        for (DealDto d : body.content()) {
            sb.append(d.id()).append('=')
                    .append(d.priceCents()).append('@')
                    .append(d.lastSeenAt()).append(';');
        }
        return "W/\"" + UUID.nameUUIDFromBytes(sb.toString().getBytes(StandardCharsets.UTF_8)) + "\"";
    }
}
