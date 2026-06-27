package com.tripscrapper.api;

import com.tripscrapper.api.dto.FacetsResponse;
import com.tripscrapper.domain.Deal;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.ScrapeRun;
import com.tripscrapper.repository.DestinationRepository;
import com.tripscrapper.repository.ScrapeRunRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Builds the {@code GET /api/facets} response (TS-302). Surfaces destinations,
 * the distinct categories/stayPatterns actually present in the data, the price
 * and date ranges, and the last successful scrape time — so the dashboard's
 * filters are fully data-driven.
 */
@Service
public class FacetsService {

    private final MongoTemplate mongoTemplate;
    private final DestinationRepository destinationRepository;
    private final ScrapeRunRepository scrapeRunRepository;

    public FacetsService(MongoTemplate mongoTemplate,
                         DestinationRepository destinationRepository,
                         ScrapeRunRepository scrapeRunRepository) {
        this.mongoTemplate = mongoTemplate;
        this.destinationRepository = destinationRepository;
        this.scrapeRunRepository = scrapeRunRepository;
    }

    public FacetsResponse buildFacets() {
        List<FacetsResponse.DestinationFacet> destinations = destinationRepository.findByEnabledTrue().stream()
                .sorted((a, b) -> a.name().compareToIgnoreCase(b.name()))
                .map(this::toFacet)
                .toList();

        List<String> categories = distinctStrings("category");
        List<String> stayPatterns = distinctStrings("stayPattern");

        FacetsResponse.PriceRange priceRange = new FacetsResponse.PriceRange(
                minLong("priceCents"), maxLong("priceCents"));

        FacetsResponse.DateRange dateRange = new FacetsResponse.DateRange(
                minDate("checkIn"), maxDate("checkIn"));

        Instant lastSuccessful = lastSuccessfulScrapeAt();

        return new FacetsResponse(
                destinations,
                categories,
                stayPatterns,
                priceRange,
                dateRange,
                lastSuccessful,
                "EUR");
    }

    private FacetsResponse.DestinationFacet toFacet(Destination d) {
        return new FacetsResponse.DestinationFacet(d.id(), d.name(), d.country(), d.slug());
    }

    private List<String> distinctStrings(String field) {
        return mongoTemplate.findDistinct(new Query(), field, Deal.class, String.class).stream()
                .filter(s -> s != null && !s.isBlank())
                .sorted()
                .toList();
    }

    private Long minLong(String field) {
        Deal d = mongoTemplate.findOne(
                new Query().with(Sort.by(Sort.Direction.ASC, field)).limit(1), Deal.class);
        return d == null ? null : extractLong(d, field);
    }

    private Long maxLong(String field) {
        Deal d = mongoTemplate.findOne(
                new Query().with(Sort.by(Sort.Direction.DESC, field)).limit(1), Deal.class);
        return d == null ? null : extractLong(d, field);
    }

    private Long extractLong(Deal d, String field) {
        // Only priceCents is queried here; keep explicit to avoid reflection.
        if ("priceCents".equals(field)) {
            return d.priceCents();
        }
        throw new IllegalArgumentException("Unsupported long facet field: " + field);
    }

    private LocalDate minDate(String field) {
        Deal d = mongoTemplate.findOne(
                new Query().with(Sort.by(Sort.Direction.ASC, field)).limit(1), Deal.class);
        return d == null ? null : d.checkIn();
    }

    private LocalDate maxDate(String field) {
        Deal d = mongoTemplate.findOne(
                new Query().with(Sort.by(Sort.Direction.DESC, field)).limit(1), Deal.class);
        return d == null ? null : d.checkIn();
    }

    /**
     * Latest run that produced data: prefer a SUCCESS run, fall back to a PARTIAL
     * run (which still wrote deals). Returns null if no run has succeeded yet.
     */
    private Instant lastSuccessfulScrapeAt() {
        Optional<ScrapeRun> success =
                scrapeRunRepository.findFirstByStatusOrderByFinishedAtDesc(ScrapeRun.Status.SUCCESS);
        Optional<ScrapeRun> partial =
                scrapeRunRepository.findFirstByStatusOrderByFinishedAtDesc(ScrapeRun.Status.PARTIAL);

        Instant successAt = success.map(ScrapeRun::getFinishedAt).orElse(null);
        Instant partialAt = partial.map(ScrapeRun::getFinishedAt).orElse(null);

        if (successAt == null) {
            return partialAt;
        }
        if (partialAt == null) {
            return successAt;
        }
        return successAt.isAfter(partialAt) ? successAt : partialAt;
    }
}
