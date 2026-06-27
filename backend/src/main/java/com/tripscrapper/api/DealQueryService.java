package com.tripscrapper.api;

import com.tripscrapper.api.dto.DealDto;
import com.tripscrapper.api.dto.PageResponse;
import com.tripscrapper.domain.Deal;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Read-side query service for {@code GET /api/deals} (TS-301). Builds a Mongo
 * query from the validated {@link DealQuery}, applies sort + pagination, and maps
 * entities to {@link DealDto} (no entity leakage).
 *
 * <p>Uses {@code MongoTemplate} (rather than a derived-method explosion) so the
 * dynamic filter combination stays in one place and hits the compound index
 * {@code {destinationId, checkIn, priceCents}}.</p>
 */
@Service
public class DealQueryService {

    private final MongoTemplate mongoTemplate;

    public DealQueryService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * Execute the query and return a contract-shaped page.
     *
     * @param q the validated filter
     * @return page of deal DTOs
     */
    public PageResponse<DealDto> findDeals(DealQuery q) {
        Query query = new Query(buildCriteria(q));

        // Count first (criteria only), before adding sort/skip/limit to the query.
        long total = mongoTemplate.count(query, Deal.class);

        Sort sort = q.sort().toSort();
        query.with(sort);
        query.skip((long) q.page() * q.size());
        query.limit(q.size());

        List<Deal> deals = mongoTemplate.find(query, Deal.class);
        List<DealDto> content = deals.stream().map(DealDto::from).toList();

        return PageResponse.of(content, q.page(), q.size(), total, q.sort().token());
    }

    private Criteria buildCriteria(DealQuery q) {
        List<Criteria> and = new ArrayList<>();

        if (q.dateFrom() != null && q.dateTo() != null) {
            and.add(Criteria.where("checkIn").gte(q.dateFrom()).lte(q.dateTo()));
        } else if (q.dateFrom() != null) {
            and.add(Criteria.where("checkIn").gte(q.dateFrom()));
        } else if (q.dateTo() != null) {
            and.add(Criteria.where("checkIn").lte(q.dateTo()));
        }

        if (q.priceMin() != null && q.priceMax() != null) {
            and.add(Criteria.where("priceCents").gte(q.priceMin()).lte(q.priceMax()));
        } else if (q.priceMin() != null) {
            and.add(Criteria.where("priceCents").gte(q.priceMin()));
        } else if (q.priceMax() != null) {
            and.add(Criteria.where("priceCents").lte(q.priceMax()));
        }

        if (q.destinationIds() != null && !q.destinationIds().isEmpty()) {
            and.add(Criteria.where("destinationId").in(q.destinationIds()));
        }
        if (q.category() != null && !q.category().isBlank()) {
            and.add(Criteria.where("category").is(q.category()));
        }
        if (q.stayPattern() != null && !q.stayPattern().isBlank()) {
            and.add(Criteria.where("stayPattern").is(q.stayPattern()));
        }

        Criteria criteria = new Criteria();
        if (!and.isEmpty()) {
            criteria.andOperator(and.toArray(new Criteria[0]));
        }
        return criteria;
    }
}
