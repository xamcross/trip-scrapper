package com.tripscrapper.repository;

import com.tripscrapper.domain.Deal;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * Basic CRUD for {@link Deal}. Dynamic filtering/sorting/pagination for the
 * public API and the dedup upsert live in dedicated services that use
 * {@code MongoTemplate}, so this interface stays minimal.
 */
public interface DealRepository extends MongoRepository<Deal, String> {

    Optional<Deal> findByDedupKey(String dedupKey);
}
