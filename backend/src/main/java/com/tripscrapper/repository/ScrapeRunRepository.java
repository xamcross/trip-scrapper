package com.tripscrapper.repository;

import com.tripscrapper.domain.ScrapeRun;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ScrapeRunRepository extends MongoRepository<ScrapeRun, String> {

    /**
     * Latest run with the given status, newest first by finish time. Used by the
     * facets endpoint to surface {@code lastSuccessfulScrapeAt}.
     */
    Optional<ScrapeRun> findFirstByStatusOrderByFinishedAtDesc(ScrapeRun.Status status);
}
