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
import com.tripscrapper.ingest.source.DealSourceException;
import com.tripscrapper.ingest.source.NormalizedDeal;
import com.tripscrapper.repository.DestinationRepository;
import com.tripscrapper.repository.ScrapeRunRepository;
import com.tripscrapper.repository.SearchProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationContext;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test for {@link IngestionOrchestrator#execute()} (TS-205): per-profile
 * isolation, ScrapeRun bookkeeping, lock acquire/release, and lock-not-acquired
 * exit. Uses mocks so it needs no MongoDB.
 */
@ExtendWith(MockitoExtension.class)
class IngestionOrchestratorTest {

    @Mock private ApplicationContext applicationContext;
    @Mock private SearchProfileRepository searchProfileRepository;
    @Mock private DestinationRepository destinationRepository;
    @Mock private ScrapeRunRepository scrapeRunRepository;
    @Mock private DealPersistenceService persistenceService;
    @Mock private ScrapeLockService lockService;
    @Mock private DealSource dealSource;

    private IngestionOrchestrator orchestrator;

    private static final WeekendWindow WINDOW =
            new WeekendWindow(LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5));

    private static final Destination PARIS =
            new Destination("paris", "Paris", "France", "-1456928", "paris", true);
    private static final Destination ROME =
            new Destination("rome", "Rome", "Italy", "-126693", "rome", true);

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-27T03:00:00Z"), ZoneOffset.UTC);
        TripScrapperProperties props = new TripScrapperProperties(
                "Europe/Brussels",
                new TripScrapperProperties.Cors(List.of()),
                new TripScrapperProperties.Weekend(1),
                new TripScrapperProperties.Discount(10, "GETAWAY"),
                new TripScrapperProperties.Deal(3),
                new TripScrapperProperties.Scrape("fixture", 30, 0),
                new TripScrapperProperties.ScrapeRun(30));

        // A generator that always returns the single fixed window.
        WeekendWindowGenerator windowGenerator = new WeekendWindowGenerator(clock, props) {
            @Override
            public List<WeekendWindow> upcomingWindows() {
                return List.of(WINDOW);
            }
        };
        DiscountFilter discountFilter = new DiscountFilter(props);

        orchestrator = new IngestionOrchestrator(
                applicationContext, searchProfileRepository, destinationRepository,
                scrapeRunRepository, windowGenerator, discountFilter, persistenceService,
                lockService, dealSource, clock, props);

        lenient().when(dealSource.name()).thenReturn("fixture");
        lenient().when(scrapeRunRepository.save(any(ScrapeRun.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private NormalizedDeal qualifying(String destinationId) {
        return new NormalizedDeal(destinationId, "Hotel", WINDOW.checkIn(), WINDOW.checkOut(),
                18900L, 23000L, "GETAWAY", "WEEKEND", "WEB", "https://booking/x");
    }

    @Test
    void exitsEarlyWhenLockNotAcquired() {
        when(lockService.tryAcquire(anyString())).thenReturn(Optional.empty());

        int code = orchestrator.execute();

        assertThat(code).isEqualTo(2); // EXIT_LOCK_NOT_ACQUIRED
        verify(searchProfileRepository, org.mockito.Mockito.never()).findByEnabledTrue();
    }

    @Test
    void runsAllProfilesAndReleasesLock_success() {
        givenLockAcquired();
        when(searchProfileRepository.findByEnabledTrue()).thenReturn(List.of(
                new SearchProfile("p-paris", "paris", "WEEKEND", "GETAWAY", "WEB", true),
                new SearchProfile("p-rome", "rome", "WEEKEND", "GETAWAY", "WEB", true)));
        when(destinationRepository.findAll()).thenReturn(List.of(PARIS, ROME));
        when(dealSource.fetch(any(), any(), any()))
                .thenReturn(List.of(qualifying("paris")))
                .thenReturn(List.of(qualifying("rome")));
        when(persistenceService.upsert(any(), any()))
                .thenReturn(new DealPersistenceService.UpsertResult(null, true));

        int code = orchestrator.execute();

        assertThat(code).isEqualTo(0); // EXIT_OK
        verify(lockService).release(anyString());

        ScrapeRun saved = lastSavedRun();
        assertThat(saved.getStatus()).isEqualTo(ScrapeRun.Status.SUCCESS);
        assertThat(saved.getProfilesRun()).isEqualTo(2);
        assertThat(saved.getDealsFound()).isEqualTo(2);
        assertThat(saved.getDealsNew()).isEqualTo(2);
        assertThat(saved.getPerProfileCounts()).containsEntry("p-paris", 1).containsEntry("p-rome", 1);
        assertThat(saved.getErrors()).isEmpty();
    }

    @Test
    void isolatesPerProfileFailure_partialStatus() {
        givenLockAcquired();
        when(searchProfileRepository.findByEnabledTrue()).thenReturn(List.of(
                new SearchProfile("p-paris", "paris", "WEEKEND", "GETAWAY", "WEB", true),
                new SearchProfile("p-rome", "rome", "WEEKEND", "GETAWAY", "WEB", true)));
        when(destinationRepository.findAll()).thenReturn(List.of(PARIS, ROME));
        // Paris fails; Rome succeeds. The run must not abort.
        when(dealSource.fetch(any(), any(), any()))
                .thenThrow(new DealSourceException("boom"))
                .thenReturn(List.of(qualifying("rome")));
        when(persistenceService.upsert(any(), any()))
                .thenReturn(new DealPersistenceService.UpsertResult(null, true));

        int code = orchestrator.execute();

        assertThat(code).isEqualTo(0); // PARTIAL is not a failed exit
        verify(lockService).release(anyString());

        ScrapeRun saved = lastSavedRun();
        assertThat(saved.getStatus()).isEqualTo(ScrapeRun.Status.PARTIAL);
        assertThat(saved.getErrors()).hasSize(1);
        assertThat(saved.getErrors().getFirst().profileId()).isEqualTo("p-paris");
        assertThat(saved.getPerProfileCounts()).containsEntry("p-rome", 1);
        assertThat(saved.getProfilesRun()).isEqualTo(2);
    }

    @Test
    void recordsErrorForUnknownDestination() {
        givenLockAcquired();
        when(searchProfileRepository.findByEnabledTrue()).thenReturn(List.of(
                new SearchProfile("p-x", "atlantis", "WEEKEND", "GETAWAY", "WEB", true)));
        when(destinationRepository.findAll()).thenReturn(List.of(PARIS));

        int code = orchestrator.execute();

        // All profiles failed (none completed) -> FAILED.
        assertThat(code).isEqualTo(1); // EXIT_RUN_FAILED
        ScrapeRun saved = lastSavedRun();
        assertThat(saved.getStatus()).isEqualTo(ScrapeRun.Status.FAILED);
        assertThat(saved.getErrors()).hasSize(1);
    }

    private void givenLockAcquired() {
        when(lockService.tryAcquire(anyString())).thenReturn(Optional.of(
                new ScrapeLock(ScrapeLock.LOCK_ID, "owner",
                        Instant.parse("2026-06-27T03:00:00Z"),
                        Instant.parse("2026-06-27T03:30:00Z"))));
        // No resumable run.
        when(scrapeRunRepository.findFirstByStatusOrderByFinishedAtDesc(ScrapeRun.Status.RUNNING))
                .thenReturn(Optional.empty());
    }

    private ScrapeRun lastSavedRun() {
        ArgumentCaptor<ScrapeRun> captor = ArgumentCaptor.forClass(ScrapeRun.class);
        verify(scrapeRunRepository, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }
}
