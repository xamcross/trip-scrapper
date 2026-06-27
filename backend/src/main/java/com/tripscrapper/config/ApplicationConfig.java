package com.tripscrapper.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Core beans shared by both run modes: the canonical {@link ZoneId} and a
 * {@link Clock} pinned to it. Injecting a {@code Clock} (rather than calling
 * {@code Instant.now()} / {@code LocalDate.now()} directly) keeps the
 * time-sensitive domain logic (weekend windows, staleness, "today")
 * deterministically testable.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TripScrapperProperties.class)
public class ApplicationConfig {

    @Bean
    public ZoneId canonicalZone(TripScrapperProperties properties) {
        return ZoneId.of(properties.timezone());
    }

    @Bean
    public Clock clock(ZoneId canonicalZone) {
        return Clock.system(canonicalZone);
    }
}
