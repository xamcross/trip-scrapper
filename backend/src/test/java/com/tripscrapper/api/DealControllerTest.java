package com.tripscrapper.api;

import com.tripscrapper.api.dto.DealDto;
import com.tripscrapper.api.dto.PageResponse;
import com.tripscrapper.config.TripScrapperProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Web-layer test for {@link DealController} (TS-301/303/305): filtering passes
 * through correctly, sort/validation behave per contract, the response envelope
 * + cache headers match, and the error body shape is exact.
 */
@WebMvcTest(DealController.class)
@Import(DealControllerTest.TestClockConfig.class)
class DealControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DealQueryService dealQueryService;

    /**
     * The GlobalExceptionHandler advice needs a Clock; CorsConfig (a
     * WebMvcConfigurer, auto-included in the web slice) needs TripScrapperProperties.
     */
    static class TestClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-06-27T03:25:00Z"), ZoneOffset.UTC);
        }

        @Bean
        TripScrapperProperties tripScrapperProperties() {
            return new TripScrapperProperties(
                    "Europe/Brussels",
                    new TripScrapperProperties.Cors(List.of("http://localhost:4200")),
                    new TripScrapperProperties.Weekend(8),
                    new TripScrapperProperties.Discount(10, "GETAWAY"),
                    new TripScrapperProperties.Deal(3),
                    new TripScrapperProperties.Scrape("fixture", 30, 0),
                    new TripScrapperProperties.ScrapeRun(30));
        }
    }

    private PageResponse<DealDto> samplePage(String sortToken) {
        DealDto deal = new DealDto(
                "id-1", "paris", "Paris", "France", "Hotel Example",
                LocalDate.of(2026, 7, 3), LocalDate.of(2026, 7, 5), 2,
                18900L, 23000L, 18, "EUR", "GETAWAY", "WEEKEND", "WEB",
                "https://www.booking.com/hotel/x.html",
                Instant.parse("2026-06-27T03:14:00Z"));
        return PageResponse.of(List.of(deal), 0, 24, 1, sortToken);
    }

    @Test
    void returnsContractEnvelopeWithCacheHeadersAndEtag() throws Exception {
        when(dealQueryService.findDeals(any())).thenReturn(samplePage("discount_desc"));

        mockMvc.perform(get("/api/deals").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(header().exists("ETag"))
                .andExpect(jsonPath("$.content[0].id").value("id-1"))
                .andExpect(jsonPath("$.content[0].priceCents").value(18900))
                .andExpect(jsonPath("$.content[0].discountPct").value(18))
                .andExpect(jsonPath("$.content[0].currency").value("EUR"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(24))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.sort").value("discount_desc"));
    }

    @Test
    void appliesContractDefaults_categoryGetaway_stayWeekend_sortDiscountDesc() throws Exception {
        when(dealQueryService.findDeals(argThat(q ->
                "GETAWAY".equals(q.category())
                        && "WEEKEND".equals(q.stayPattern())
                        && q.sort() == DealSort.DISCOUNT_DESC
                        && q.page() == 0
                        && q.size() == 24)))
                .thenReturn(samplePage("discount_desc"));

        mockMvc.perform(get("/api/deals")).andExpect(status().isOk());
    }

    @Test
    void parsesDestinationIdCsvIntoList() throws Exception {
        when(dealQueryService.findDeals(argThat(q ->
                q.destinationIds().equals(List.of("paris", "rome")))))
                .thenReturn(samplePage("discount_desc"));

        mockMvc.perform(get("/api/deals").param("destinationId", "paris,rome"))
                .andExpect(status().isOk());
    }

    @Test
    void mapsSortTokenToEnum() throws Exception {
        when(dealQueryService.findDeals(argThat(q -> q.sort() == DealSort.PRICE_ASC)))
                .thenReturn(samplePage("price_asc"));

        mockMvc.perform(get("/api/deals").param("sort", "price_asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sort").value("price_asc"));
    }

    @Test
    void capsPageSizeAt100() throws Exception {
        when(dealQueryService.findDeals(argThat(q -> q.size() == 100)))
                .thenReturn(PageResponse.of(List.of(), 0, 100, 0, "discount_desc"));

        mockMvc.perform(get("/api/deals").param("size", "100"))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsSizeAbove100WithErrorContract() throws Exception {
        mockMvc.perform(get("/api/deals").param("size", "500").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.path").value("/api/deals"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("size"));
    }

    @Test
    void rejectsNegativePriceMinWithFieldError() throws Exception {
        mockMvc.perform(get("/api/deals").param("priceMin", "-1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("priceMin"))
                .andExpect(jsonPath("$.fieldErrors[0].message").value("must be >= 0"));
    }

    @Test
    void rejectsInvalidSortToken() throws Exception {
        mockMvc.perform(get("/api/deals").param("sort", "bogus").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("sort"));
    }

    @Test
    void rejectsInvalidDateType() throws Exception {
        mockMvc.perform(get("/api/deals").param("dateFrom", "not-a-date").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("dateFrom"));
    }

    @Test
    void rejectsDateFromAfterDateTo() throws Exception {
        mockMvc.perform(get("/api/deals")
                        .param("dateFrom", "2026-08-01")
                        .param("dateTo", "2026-07-01")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("dateFrom"));
    }
}
