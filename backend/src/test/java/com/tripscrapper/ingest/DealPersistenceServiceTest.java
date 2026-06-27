package com.tripscrapper.ingest;

import com.tripscrapper.config.TripScrapperProperties;
import com.tripscrapper.domain.Deal;
import com.tripscrapper.domain.Destination;
import com.tripscrapper.ingest.event.NewDealEvent;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DealPersistenceServiceTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private DealPersistenceService service;

    private static final Destination PARIS =
            new Destination("paris", "Paris", "France", "-1456928", "paris", true);

    private static final NormalizedDeal NORMALIZED = new NormalizedDeal(
            "paris", "Hotel Example",
            LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5),
            18900L, 23000L, "GETAWAY", "WEEKEND", "WEB",
            "https://www.booking.com/hotel/x.html");

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-27T03:00:00Z"), ZoneOffset.UTC);
        TripScrapperProperties props = new TripScrapperProperties(
                "Europe/Brussels",
                new TripScrapperProperties.Cors(List.of()),
                new TripScrapperProperties.Weekend(8),
                new TripScrapperProperties.Discount(10, "GETAWAY"),
                new TripScrapperProperties.Deal(3),
                new TripScrapperProperties.Scrape("fixture", 30, 0),
                new TripScrapperProperties.ScrapeRun(30));
        service = new DealPersistenceService(mongoTemplate, eventPublisher, clock, props);
    }

    @Test
    void newDeal_inserts_andFiresEventOnce() {
        Deal postImage = sampleDeal(18900L);
        // returnNew(false) findAndModify returns the PRE-image: null => inserted.
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Deal.class))).thenReturn(null);
        when(mongoTemplate.findOne(any(Query.class), eq(Deal.class))).thenReturn(postImage);

        DealPersistenceService.UpsertResult result = service.upsert(NORMALIZED, PARIS);

        assertThat(result.newlyInserted()).isTrue();
        assertThat(result.deal()).isEqualTo(postImage);

        ArgumentCaptor<NewDealEvent> event = ArgumentCaptor.forClass(NewDealEvent.class);
        verify(eventPublisher, times(1)).publishEvent(event.capture());
        assertThat(event.getValue().deal()).isEqualTo(postImage);
    }

    @Test
    void existingDeal_updates_andDoesNotFireEvent() {
        Deal preImage = sampleDeal(23000L);  // existed before
        Deal postImage = sampleDeal(18900L); // price updated
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Deal.class))).thenReturn(preImage);
        when(mongoTemplate.findOne(any(Query.class), eq(Deal.class))).thenReturn(postImage);

        DealPersistenceService.UpsertResult result = service.upsert(NORMALIZED, PARIS);

        assertThat(result.newlyInserted()).isFalse();
        assertThat(result.deal()).isEqualTo(postImage);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void upsertIsIdempotent_secondRunUpdatesWithoutEvent() {
        // First run: insert (pre-image null).
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Deal.class)))
                .thenReturn(null)               // 1st call -> inserted
                .thenReturn(sampleDeal(18900L)); // 2nd call -> already existed
        when(mongoTemplate.findOne(any(Query.class), eq(Deal.class)))
                .thenReturn(sampleDeal(18900L));

        DealPersistenceService.UpsertResult first = service.upsert(NORMALIZED, PARIS);
        DealPersistenceService.UpsertResult second = service.upsert(NORMALIZED, PARIS);

        assertThat(first.newlyInserted()).isTrue();
        assertThat(second.newlyInserted()).isFalse();
        // Exactly one new-deal event across both runs.
        verify(eventPublisher, times(1)).publishEvent(any(NewDealEvent.class));
    }

    private Deal sampleDeal(long priceCents) {
        Instant now = Instant.parse("2026-06-27T03:00:00Z");
        return new Deal(
                "id-1", "dedup-1", "paris", "Paris", "France",
                "GETAWAY", "WEEKEND", "WEB",
                LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5), 2,
                "Hotel Example", priceCents, 23000L, 17, "EUR",
                "https://www.booking.com/hotel/x.html",
                now, now, now, now.plusSeconds(3 * 86400));
    }
}
