package com.tripscrapper.repository;

import com.tripscrapper.domain.Destination;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface DestinationRepository extends MongoRepository<Destination, String> {

    List<Destination> findByEnabledTrue();
}
