package com.tripscrapper.api;

import com.tripscrapper.api.dto.FacetsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * Facets/metadata API (API-CONTRACT GET /api/facets, TS-302/305). Cacheable like
 * the deals endpoint so Cloudflare serves it without waking the backend.
 */
@RestController
@RequestMapping("/api/facets")
@Tag(name = "Facets", description = "Data-driven filter metadata for the dashboard")
public class FacetsController {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private final FacetsService facetsService;

    public FacetsController(FacetsService facetsService) {
        this.facetsService = facetsService;
    }

    @Operation(summary = "Filter facets + last successful scrape time")
    @GetMapping
    public ResponseEntity<FacetsResponse> facets() {
        FacetsResponse body = facetsService.buildFacets();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(CACHE_TTL).cachePublic())
                .body(body);
    }
}
