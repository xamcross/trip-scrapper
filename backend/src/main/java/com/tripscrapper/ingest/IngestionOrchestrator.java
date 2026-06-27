package com.tripscrapper.ingest;

import com.tripscrapper.config.TripScrapperProperties;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.ScrapeLock;
import com.tripscrapper.domain.ScrapeRun;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.domain.service.DiscountFilter;
import com.tripscrapper.domain.service.WeekendWindow;
import com.tripscrapper.domain.service.WeekendWindowGenerator;
import com.tripscrapper.ingest.source.DealSource;
import com.tripscrapper.ingest.source.NormalizedDeal;
import com.tripscrapper.repository.DestinationRepository;
import com.tripscrapper.repository.ScrapeRunRepository;
import com.tripscrapper.repository.SearchProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Daily ingestion orchestrator (BACKLOG TS-205). Active only in the
 * {@code scrape} profile: runs once at startup and exits with a status code
 * (0 = clean, 2 = could not acquire lock, 1 = run failed).
 *
 * <p>Flow:</p>
 * <ol>
 *   <li>Acquire the Mongo run-lock (auto-expiring lease) to prevent overlap.</li>
 *   <li>Resume an in-flight {@link ScrapeRun} if one exists within the lock
 *       window (checkpoint resume), else start a new one.</li>
 *   <li>Iterate enabled {@link SearchProfile}s × weekend windows; for each:
 *       {@code DealSource.fetch} → {@link DiscountFilter} → upsert.</li>
 *   <li>Isolate per-profile failures (one destination failing doesn't abort the
 *       run) and persist progress after every profile so it's resumable.</li>
 *   <li>Finalize the run (SUCCESS / PARTIAL / FAILED) and release the lock.</li>
 * </ol>
 *
 * <p>Index creation runs separately (the {@code IndexInitializer} runner, Order 0)
 * before this one (Order 100).</p>
 */
@Component
@Profile("scrape")
@Order(100)
public class IngestionOrchestrator implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IngestionOrchestrator.class);

    static final int EXIT_OK = 0;
    static final int EXIT_RUN_FAILED = 1;
    static final int EXIT_LOCK_NOT_ACQUIRED = 2;

    private final ApplicationContext applicationContext;
    private final SearchProfileRepository searchProfileRepository;
    private final DestinationRepository destinationRepository;
    private final ScrapeRunRepository scrapeRunRepository;
    private final WeekendWindowGenerator windowGenerator;
    private final DiscountFilter discountFilter;
    private final DealPersistenceService persistenceService;
    private final ScrapeLockService lockService;
    private final DealSource dealSource;
    private final Clock clock;
    private final Duration lockTtl;
    private final Duration scrapeRunRetention;
    private final long requestDelayMs;

    public IngestionOrchestrator(ApplicationContext applicationContext,
                                 SearchProfileRepository searchProfileRepository,
                                 DestinationRepository destinationRepository,
                                 ScrapeRunRepository scrapeRunRepository,
                                 WeekendWindowGenerator windowGenerator,
                                 DiscountFilter discountFilter,
                                 DealPersistenceService persistenceService,
                                 ScrapeLockService lockService,
                                 DealSource dealSource,
                                 Clock clock,
                                 TripScrapperProperties properties) {
        this.applicationContext = applicationContext;
        this.searchProfileRepository = searchProfileRepository;
        this.destinationRepository = destinationRepository;
        this.scrapeRunRepository = scrapeRunRepository;
        this.windowGenerator = windowGenerator;
        this.discountFilter = discountFilter;
        this.persistenceService = persistenceService;
        this.lockService = lockService;
        this.dealSource = dealSource;
        this.clock = clock;
        this.lockTtl = Duration.ofMinutes(properties.scrape().lockTtlMinutes());
        this.scrapeRunRetention = Duration.ofDays(properties.scraperun().retentionDays());
        this.requestDelayMs = properties.scrape().requestDelayMs();
    }

    @Override
    public void run(ApplicationArguments args) {
        int exitCode = execute();
        // Exit with a status code so the GitHub Actions job reflects the outcome.
        System.exit(SpringApplication.exit(applicationContext, () -> exitCode));
    }

    /**
     * Run the pipeline. Package-visible and side-effect-light (no System.exit) so
     * it can be driven directly from an integration test.
     *
     * @return process exit code
     */
    int execute() {
        String owner = "scrape-" + UUID.randomUUID();
        Optional<ScrapeLock> lock = lockService.tryAcquire(owner);
        if (lock.isEmpty()) {
            log.warn("Could not acquire scrape lock; another run is in progress. Exiting.");
            return EXIT_LOCK_NOT_ACQUIRED;
        }

        ScrapeRun run = resumeOrStartRun();
        try {
            List<SearchProfile> profiles = searchProfileRepository.findByEnabledTrue();
            Map<String, Destination> destinationsById = destinationRepository.findAll().stream()
                    .collect(Collectors.toMap(Destination::id, Function.identity()));
            List<WeekendWindow> windows = windowGenerator.upcomingWindows();

            log.info("Ingestion start: source={} profiles={} windows={}",
                    dealSource.name(), profiles.size(), windows.size());

            for (SearchProfile profile : profiles) {
                if (run.isProfileCompleted(profile.id())) {
                    log.info("Skipping already-completed profile {} (checkpoint resume)", profile.id());
                    continue;
                }
                processProfile(run, profile, destinationsById, windows);
                // Persist progress after each profile so a crash is resumable.
                scrapeRunRepository.save(run);
            }

            finalizeRun(run);
            scrapeRunRepository.save(run);
            log.info("Ingestion finished: status={} profilesRun={} dealsFound={} dealsNew={}",
                    run.getStatus(), run.getProfilesRun(), run.getDealsFound(), run.getDealsNew());

            return run.getStatus() == ScrapeRun.Status.FAILED ? EXIT_RUN_FAILED : EXIT_OK;
        } catch (RuntimeException fatal) {
            log.error("Ingestion run failed fatally", fatal);
            run.setStatus(ScrapeRun.Status.FAILED);
            run.setFinishedAt(clock.instant());
            run.setExpiresAt(clock.instant().plus(scrapeRunRetention));
            scrapeRunRepository.save(run);
            return EXIT_RUN_FAILED;
        } finally {
            lockService.release(owner);
        }
    }

    private void processProfile(ScrapeRun run,
                                SearchProfile profile,
                                Map<String, Destination> destinationsById,
                                List<WeekendWindow> windows) {
        Destination destination = destinationsById.get(profile.destinationId());
        if (destination == null) {
            run.recordProfileError(profile.id(),
                    "Unknown destinationId: " + profile.destinationId(), clock.instant());
            log.warn("Profile {} references unknown destination {}", profile.id(), profile.destinationId());
            return;
        }

        try {
            int keptForProfile = 0;
            int newForProfile = 0;
            for (WeekendWindow window : windows) {
                List<NormalizedDeal> fetched = dealSource.fetch(profile, destination, window);
                List<NormalizedDeal> kept = discountFilter.filter(fetched);
                for (NormalizedDeal deal : kept) {
                    DealPersistenceService.UpsertResult result = persistenceService.upsert(deal, destination);
                    keptForProfile++;
                    if (result.newlyInserted()) {
                        newForProfile++;
                    }
                }
                politeDelay();
            }
            run.recordProfileSuccess(profile.id(), keptForProfile, newForProfile);
            log.info("Profile {} ({}): kept={} new={}",
                    profile.id(), destination.id(), keptForProfile, newForProfile);
        } catch (RuntimeException e) {
            // Isolate the failure: log, record, and continue with the next profile.
            run.recordProfileError(profile.id(), e.getMessage(), clock.instant());
            log.warn("Profile {} ({}) failed: {}", profile.id(), destination.id(), e.getMessage());
        }
    }

    private ScrapeRun resumeOrStartRun() {
        Instant now = clock.instant();
        // Resume a RUNNING run started within the lock window (a crashed prior
        // invocation), so completed profiles are skipped.
        Optional<ScrapeRun> resumable = scrapeRunRepository
                .findFirstByStatusOrderByFinishedAtDesc(ScrapeRun.Status.RUNNING)
                .filter(r -> r.getStartedAt() != null
                        && r.getStartedAt().isAfter(now.minus(lockTtl)));
        if (resumable.isPresent()) {
            ScrapeRun run = resumable.get();
            log.info("Resuming in-flight ScrapeRun {} ({} profiles already completed)",
                    run.getId(), run.getCompletedProfiles().size());
            return run;
        }

        ScrapeRun run = new ScrapeRun();
        run.setStartedAt(now);
        run.setStatus(ScrapeRun.Status.RUNNING);
        return scrapeRunRepository.save(run);
    }

    private void finalizeRun(ScrapeRun run) {
        Instant now = clock.instant();
        run.setFinishedAt(now);
        run.setExpiresAt(now.plus(scrapeRunRetention));
        if (run.getErrors().isEmpty()) {
            run.setStatus(ScrapeRun.Status.SUCCESS);
        } else if (run.getCompletedProfiles().isEmpty()) {
            run.setStatus(ScrapeRun.Status.FAILED);
        } else {
            run.setStatus(ScrapeRun.Status.PARTIAL);
        }
    }

    private void politeDelay() {
        if (requestDelayMs <= 0) {
            return;
        }
        try {
            Thread.sleep(requestDelayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
