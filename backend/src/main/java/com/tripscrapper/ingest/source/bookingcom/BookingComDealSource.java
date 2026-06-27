package com.tripscrapper.ingest.source.bookingcom;

import com.tripscrapper.domain.Destination;
import com.tripscrapper.domain.SearchProfile;
import com.tripscrapper.domain.service.CurrencyNormalizer;
import com.tripscrapper.domain.service.WeekendWindow;
import com.tripscrapper.ingest.source.DealSource;
import com.tripscrapper.ingest.source.DealSourceException;
import com.tripscrapper.ingest.source.NormalizedDeal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * SKELETON live booking.com adapter (TS-201, gated by the TS-001 feasibility
 * spike). It compiles and shows the intended shape — build a search URL per
 * profile + window, fetch the page, parse it, normalize to EUR cents — but it
 * deliberately does NOT fetch anything. {@link #fetch} throws until the spike
 * confirms the extraction approach.
 *
 * <p>Active only when {@code tripscrapper.scrape.source=bookingcom}. Uses
 * {@link RestClient} (the modern, non-deprecated client; never RestTemplate).
 * Politeness/retries/backoff (TS-206) belong here too and are marked TODO.</p>
 *
 * <p><b>Legal note (TS-002):</b> booking.com prohibits scraping in its ToS. This
 * adapter must not be enabled until the E0 gate (TS-001/002) signs off on the
 * approach, rate limits, and link-out-only usage.</p>
 */
@Component
@ConditionalOnProperty(name = "tripscrapper.scrape.source", havingValue = "bookingcom")
public class BookingComDealSource implements DealSource {

    private static final Logger log = LoggerFactory.getLogger(BookingComDealSource.class);

    private static final String SEARCH_BASE = "https://www.booking.com/searchresults.html";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final RestClient restClient;
    private final CurrencyNormalizer currencyNormalizer;

    public BookingComDealSource(CurrencyNormalizer currencyNormalizer) {
        this.currencyNormalizer = currencyNormalizer;
        // A real implementation would also configure a polite User-Agent, the
        // pinned EUR/locale, timeouts, and a request interceptor for
        // delay/jitter + retry/backoff (TS-206).
        this.restClient = RestClient.builder()
                .baseUrl(SEARCH_BASE)
                .build();
    }

    @Override
    public String name() {
        return "bookingcom";
    }

    @Override
    public List<NormalizedDeal> fetch(SearchProfile profile, Destination destination, WeekendWindow window) {
        String searchUrl = buildSearchUrl(destination, window);
        log.warn("BookingComDealSource is a skeleton (pending TS-001); would fetch {}", searchUrl);

        // TODO(TS-001/TS-206): perform the polite fetch, e.g.
        //   String html = restClient.get().uri(searchUrl)
        //       .accept(MediaType.TEXT_HTML).retrieve().body(String.class);
        //   return normalize(parse(html, profile), profile, destination, window);
        // Until the feasibility spike confirms a reliable extraction layer, fail
        // loudly rather than silently returning no deals.
        throw new DealSourceException(
                "BookingComDealSource not yet implemented (pending TS-001). "
                        + "Use tripscrapper.scrape.source=fixture for now.");
    }

    /**
     * Build the booking.com search URL for a destination + stay window, pinned to
     * EUR. This part is real (no network access) so the URL contract can be
     * exercised in tests.
     *
     * @param destination resolved destination (supplies {@code dest_id})
     * @param window      stay window
     * @return the search results URL
     */
    public String buildSearchUrl(Destination destination, WeekendWindow window) {
        return UriComponentsBuilder.fromUriString(SEARCH_BASE)
                .queryParam("dest_id", destination.bookingDestId())
                .queryParam("dest_type", "city")
                .queryParam("checkin", DATE.format(window.checkIn()))
                .queryParam("checkout", DATE.format(window.checkOut()))
                .queryParam("group_adults", 2)
                .queryParam("no_rooms", 1)
                .queryParam("group_children", 0)
                .queryParam("selected_currency", "EUR")
                .queryParam("lang", "en-gb")
                .build()
                .toUriString();
    }

    /**
     * STUB — parse the fetched HTML into raw property rows.
     *
     * <p>TODO(TS-001): implement a thin, swappable extraction layer with a drift
     * canary (TS-211). Selectors drift, so keep this isolated and fixture-tested.</p>
     *
     * @param html raw search-results HTML
     * @return raw property rows (currently always empty)
     */
    List<RawProperty> parse(String html) {
        // TODO(TS-001): extract property name, displayed price + struck-through
        // original price, currency, and the property URL from the DOM.
        return List.of();
    }

    /**
     * STUB — normalize raw rows to EUR-cents {@link NormalizedDeal}s.
     *
     * <p>TODO(TS-210): assert tax/fee inclusivity, compute total-stay price,
     * convert currency via {@link CurrencyNormalizer}, and compute discountPct
     * server-side.</p>
     */
    List<NormalizedDeal> normalize(List<RawProperty> rows,
                                   SearchProfile profile,
                                   Destination destination,
                                   WeekendWindow window) {
        // TODO(TS-210): map each RawProperty -> NormalizedDeal using
        // currencyNormalizer.toEurCents(...) and BookingUrlBuilder.build(...).
        return List.of();
    }

    /**
     * Raw, pre-normalization property row as extracted from the page.
     *
     * @param propertyName   property name
     * @param amount         displayed price (major-unit string)
     * @param originalAmount struck-through price (major-unit string), may be null
     * @param currency       source currency code
     * @param bookingPath    property path on booking.com
     */
    record RawProperty(
            String propertyName,
            String amount,
            String originalAmount,
            String currency,
            String bookingPath
    ) {
    }
}
