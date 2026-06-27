package com.tripscrapper.domain.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;

/**
 * Normalizes monetary amounts to <b>EUR integer cents</b> (BACKLOG §2, TS-210).
 *
 * <p>Money is never stored as floating point. Inputs arrive as major-unit
 * decimal amounts (e.g. {@code "189.00"}) with a currency code; this converts
 * them to {@code long} EUR cents.</p>
 *
 * <p>The production scrape is pinned to an EUR locale, so the common path is a
 * pass-through (EUR → EUR). A small static rate table (EUR base) supports the
 * occasional non-EUR fixture and is the seam where a live FX feed would plug in
 * later. Rates are intentionally conservative/static for the MVP — a TODO marks
 * where to wire a real provider.</p>
 */
@Component
public class CurrencyNormalizer {

    /**
     * Static EUR-base rates: {@code amountInEur = amountInCcy / rate}, i.e. rate
     * is "units of CCY per 1 EUR". EUR itself is 1.0.
     *
     * <p>TODO(TS-210): replace with a real, dated FX source if non-EUR scraping
     * is ever enabled. The MVP scrape is EUR-pinned so these are fallbacks for
     * fixtures/tests only.</p>
     */
    private static final Map<String, BigDecimal> EUR_RATES = Map.of(
            "EUR", BigDecimal.ONE,
            "GBP", new BigDecimal("0.85"),   // ~ GBP per EUR
            "USD", new BigDecimal("1.08"),   // ~ USD per EUR
            "CHF", new BigDecimal("0.95"),
            "PLN", new BigDecimal("4.30"),
            "CZK", new BigDecimal("25.00"),
            "HUF", new BigDecimal("390.00")
    );

    private static final BigDecimal CENTS_PER_UNIT = new BigDecimal("100");

    /**
     * Convert a major-unit decimal amount in the given currency to EUR cents.
     *
     * @param amount      major-unit amount (e.g. {@code 189.00}); non-null, &ge; 0
     * @param currencyCode ISO-4217 code (case-insensitive)
     * @return EUR amount in integer cents, rounded half-up
     * @throws IllegalArgumentException if the amount is negative or the currency
     *                                  is unknown
     */
    public long toEurCents(BigDecimal amount, String currencyCode) {
        if (amount == null) {
            throw new IllegalArgumentException("amount must not be null");
        }
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must be >= 0");
        }
        String code = normalizeCode(currencyCode);
        BigDecimal rate = EUR_RATES.get(code);
        if (rate == null) {
            throw new IllegalArgumentException("Unsupported currency: " + currencyCode);
        }

        // EUR amount = amount / rate; then * 100 to get cents, rounded half-up.
        BigDecimal eur = amount.divide(rate, 10, RoundingMode.HALF_UP);
        return eur.multiply(CENTS_PER_UNIT).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /**
     * Convenience overload accepting the amount as a string (as scraped).
     *
     * @param amount       major-unit amount as a decimal string (e.g. {@code "189.00"})
     * @param currencyCode ISO-4217 code
     * @return EUR amount in integer cents
     */
    public long toEurCents(String amount, String currencyCode) {
        if (amount == null || amount.isBlank()) {
            throw new IllegalArgumentException("amount must not be blank");
        }
        return toEurCents(new BigDecimal(amount.trim()), currencyCode);
    }

    /** Whether a currency code is supported by the static rate table. */
    public boolean isSupported(String currencyCode) {
        return EUR_RATES.containsKey(normalizeCode(currencyCode));
    }

    private static String normalizeCode(String currencyCode) {
        if (currencyCode == null || currencyCode.isBlank()) {
            throw new IllegalArgumentException("currencyCode must not be blank");
        }
        return currencyCode.trim().toUpperCase(Locale.ROOT);
    }
}
