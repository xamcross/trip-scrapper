package com.tripscrapper.domain.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrencyNormalizerTest {

    private final CurrencyNormalizer normalizer = new CurrencyNormalizer();

    @Test
    void eurPassesThroughToCents() {
        assertThat(normalizer.toEurCents("189.00", "EUR")).isEqualTo(18900L);
        assertThat(normalizer.toEurCents("65.00", "EUR")).isEqualTo(6500L);
    }

    @Test
    void eurZeroIsZeroCents() {
        assertThat(normalizer.toEurCents(BigDecimal.ZERO, "EUR")).isEqualTo(0L);
    }

    @Test
    void roundsHalfUpToWholeCents() {
        // 10.005 EUR -> 1000.5 cents -> 1001 cents (half-up).
        assertThat(normalizer.toEurCents("10.005", "EUR")).isEqualTo(1001L);
    }

    @Test
    void convertsNonEurUsingStaticRate() {
        // GBP rate 0.85 (GBP per EUR): 85 GBP -> 100 EUR -> 10000 cents.
        assertThat(normalizer.toEurCents("85.00", "GBP")).isEqualTo(10000L);
    }

    @Test
    void currencyCodeIsCaseInsensitiveAndTrimmed() {
        assertThat(normalizer.toEurCents("189.00", " eur ")).isEqualTo(18900L);
    }

    @Test
    void rejectsNegativeAmount() {
        assertThatThrownBy(() -> normalizer.toEurCents("-1.00", "EUR"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUnknownCurrency() {
        assertThatThrownBy(() -> normalizer.toEurCents("10.00", "JPY"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBlankAmount() {
        assertThatThrownBy(() -> normalizer.toEurCents("  ", "EUR"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void isSupportedReflectsRateTable() {
        assertThat(normalizer.isSupported("EUR")).isTrue();
        assertThat(normalizer.isSupported("usd")).isTrue();
        assertThat(normalizer.isSupported("JPY")).isFalse();
    }
}
