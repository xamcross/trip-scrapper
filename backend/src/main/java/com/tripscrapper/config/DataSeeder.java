package com.tripscrapper.config;

import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.repository.DestinationRepository;
import com.tripscrapper.repository.SearchProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Guarded, idempotent seeding (TS-104) of the 10 MVP destinations and one
 * WEEKEND/GETAWAY/WEB {@link SearchProfile} per destination.
 *
 * <p>Migration-guarded: each collection is seeded only when empty, so a re-run
 * (or a cold start) never duplicates rows. Runs in every profile EXCEPT
 * {@code prod} (the fly read API must not write); local dev and the {@code scrape}
 * job both get seeded. Runs after the {@code IndexInitializer} (Order 0) and
 * before the orchestrator (Order 100).</p>
 *
 * <p><b>TS-004:</b> the {@code bookingDestId} values below are representative seed
 * data and must be validated/refreshed by the destination-validation check
 * before live scraping.</p>
 */
@Component
@Profile("!prod")
@Order(10)
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    /** id (== slug) | name | country | bookingDestId (TS-004: validate). */
    private static final List<Destination> SEED_DESTINATIONS = List.of(
            new Destination("paris", "Paris", "France", "-1456928", "paris", true),
            new Destination("rome", "Rome", "Italy", "-126693", "rome", true),
            new Destination("barcelona", "Barcelona", "Spain", "-372490", "barcelona", true),
            new Destination("amsterdam", "Amsterdam", "Netherlands", "-2140479", "amsterdam", true),
            new Destination("prague", "Prague", "Czech Republic", "-553173", "prague", true),
            new Destination("vienna", "Vienna", "Austria", "-1995499", "vienna", true),
            new Destination("lisbon", "Lisbon", "Portugal", "-2167973", "lisbon", true),
            new Destination("berlin", "Berlin", "Germany", "-1746443", "berlin", true),
            new Destination("venice", "Venice", "Italy", "-132827", "venice", true),
            new Destination("budapest", "Budapest", "Hungary", "-850553", "budapest", true)
    );

    private final DestinationRepository destinationRepository;
    private final SearchProfileRepository searchProfileRepository;

    public DataSeeder(DestinationRepository destinationRepository,
                      SearchProfileRepository searchProfileRepository) {
        this.destinationRepository = destinationRepository;
        this.searchProfileRepository = searchProfileRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedDestinations();
        seedProfiles();
    }

    private void seedDestinations() {
        if (destinationRepository.count() > 0) {
            log.debug("Destinations already present; skipping seed");
            return;
        }
        destinationRepository.saveAll(SEED_DESTINATIONS);
        log.info("Seeded {} destinations", SEED_DESTINATIONS.size());
    }

    private void seedProfiles() {
        if (searchProfileRepository.count() > 0) {
            log.debug("Search profiles already present; skipping seed");
            return;
        }
        List<SearchProfile> profiles = SEED_DESTINATIONS.stream()
                .map(d -> new SearchProfile(
                        "weekend-getaway-web-" + d.id(),
                        d.id(),
                        "WEEKEND",
                        "GETAWAY",
                        "WEB",
                        true))
                .toList();
        searchProfileRepository.saveAll(profiles);
        log.info("Seeded {} search profiles (WEEKEND/GETAWAY/WEB)", profiles.size());
    }
}
