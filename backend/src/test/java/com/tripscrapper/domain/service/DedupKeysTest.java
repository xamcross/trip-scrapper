package com.tripscrapper.domain.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DedupKeysTest {

    private static final LocalDate CHECK_IN = LocalDate.of(2026, 7, 3);
    private static final LocalDate CHECK_OUT = LocalDate.of(2026, 7, 5);

    @Test
    void isDeterministicForSameInputs() {
        String a = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        String b = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        assertThat(a).isEqualTo(b);
    }

    @Test
    void producesLowercaseHexSha256() {
        String key = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        assertThat(key).hasSize(64).matches("[0-9a-f]{64}");
    }

    @Test
    void excludesPrice_soPriceIsNotAnInput() {
        // The method has no price parameter at all; the same identity fields must
        // always yield the same key regardless of any price the caller may hold.
        String key1 = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        String key2 = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        assertThat(key1).isEqualTo(key2);
    }

    @Test
    void differsWhenAnyIdentityFieldChanges() {
        String base = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        assertThat(DedupKeys.compute("rome", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB"))
                .isNotEqualTo(base);
        assertThat(DedupKeys.compute("paris", "Other Hotel", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB"))
                .isNotEqualTo(base);
        assertThat(DedupKeys.compute("paris", "Hotel Example", CHECK_IN.plusDays(7), CHECK_OUT, "WEEKEND", "WEB"))
                .isNotEqualTo(base);
        assertThat(DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT.plusDays(7), "WEEKEND", "WEB"))
                .isNotEqualTo(base);
        assertThat(DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEK_LONG", "WEB"))
                .isNotEqualTo(base);
        assertThat(DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "MOBILE"))
                .isNotEqualTo(base);
    }

    @Test
    void normalizesCaseAndWhitespaceOnFields() {
        String a = DedupKeys.compute("paris", "Hotel Example", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        String b = DedupKeys.compute("  PARIS ", "  hotel example  ", CHECK_IN, CHECK_OUT, "weekend", "web");
        assertThat(a).isEqualTo(b);
    }

    @Test
    void distinctFieldBoundariesDoNotCollide() {
        // "ab" + "c" must not collide with "a" + "bc" thanks to the separator.
        String left = DedupKeys.compute("ab", "c", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        String right = DedupKeys.compute("a", "bc", CHECK_IN, CHECK_OUT, "WEEKEND", "WEB");
        assertThat(left).isNotEqualTo(right);
    }
}
