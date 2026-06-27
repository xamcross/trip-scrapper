package com.tripscrapper.ingest;

import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.domain.service.WeekendWindow;
import com.tripscrapper.domain.service.WeekendWindowGenerator;
import com.tripscrapper.ingest.source.DealSource;
import com.tripscrapper.ingest.source.DealSourceException;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * TS-211 selector-drift canary. Active only in the {@code canary} profile: it
 * fetches ONE destination's next weekend window via the LIVE {@link DealSource}
 * (booking.com) and exits non-zero if nothing parsed or the page was blocked.
 *
 * <p>A scheduled, low-cadence GitHub workflow runs this and FAILS (alerting via
 * GitHub's failed-run notification) the moment the selectors drift or anti-bot
 * starts blocking — an early warning BEFORE the daily run silently returns 0
 * deals.</p>
 *
 * <p>It checks the RAW parse (pre-{@code DiscountFilter}): a non-empty result
 * means the selectors still extract property cards. "0 <em>discounted</em> deals"
 * is normal and is NOT what this asserts; "0 parsed / blocked" is the signal.</p>
 */
@Component
@Profile("canary")
@Order(50)
public class CanaryRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CanaryRunner.class);

    static final int EXIT_OK = 0;
    static final int EXIT_DRIFT = 1;

    private final DealSource dealSource;
    private final WeekendWindowGenerator windowGenerator;
    private final ApplicationContext applicationContext;

    private final String destinationId;
    private final String bookingDestId;
    private final String destinationName;
    private final String country;

    public CanaryRunner(DealSource dealSource,
                        WeekendWindowGenerator windowGenerator,
                        ApplicationContext applicationContext,
                        @Value("${canary.destination-id:paris}") String destinationId,
                        @Value("${canary.booking-dest-id:-1456928}") String bookingDestId,
                        @Value("${canary.destination-name:Paris}") String destinationName,
                        @Value("${canary.country:France}") String country) {
        this.dealSource = dealSource;
        this.windowGenerator = windowGenerator;
        this.applicationContext = applicationContext;
        this.destinationId = destinationId;
        this.bookingDestId = bookingDestId;
        this.destinationName = destinationName;
        this.country = country;
    }

    @Override
    public void run(ApplicationArguments args) {
        int exitCode = check();
        System.exit(SpringApplication.exit(applicationContext, () -> exitCode));
    }

    /** Side-effect-light core (no System.exit) so it can be driven from a test. */
    int check() {
        Destination destination = new Destination(
                destinationId, destinationName, country, bookingDestId, destinationId, true);
        SearchProfile profile = new SearchProfile(
                "canary-" + destinationId, destinationId, "WEEKEND", "GETAWAY", "WEB", true);
        WeekendWindow window = windowGenerator.upcomingWindows().get(0);

        log.info("drift-canary: source={} dest={} window={}..{}",
                dealSource.name(), destinationId, window.checkIn(), window.checkOut());
        try {
            List<NormalizedDeal> parsed = dealSource.fetch(profile, destination, window);
            if (parsed.isEmpty()) {
                log.error("drift-canary FAIL: 0 properties parsed for {} ({}..{}). Selectors likely "
                                + "drifted or a soft block occurred — validate BookingComSelectors (TS-211).",
                        destinationId, window.checkIn(), window.checkOut());
                return EXIT_DRIFT;
            }
            log.info("drift-canary OK: parsed {} properties for {} — selectors healthy.",
                    parsed.size(), destinationId);
            return EXIT_OK;
        } catch (DealSourceException e) {
            log.error("drift-canary FAIL: source error (likely block/CAPTCHA or render failure) for {}: {}",
                    destinationId, e.getMessage());
            return EXIT_DRIFT;
        } catch (RuntimeException e) {
            log.error("drift-canary FAIL: unexpected error for {}: {}", destinationId, e.toString());
            return EXIT_DRIFT;
        }
    }
}
