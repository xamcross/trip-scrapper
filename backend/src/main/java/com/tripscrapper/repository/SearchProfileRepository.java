package com.tripscrapper.repository;

import com.tripscrapper.domain.SearchProfile;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface SearchProfileRepository extends MongoRepository<SearchProfile, String> {

    List<SearchProfile> findByEnabledTrue();
}
