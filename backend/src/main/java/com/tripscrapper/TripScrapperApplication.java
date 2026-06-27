package com.tripscrapper;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Single Spring Boot application that serves BOTH:
 * <ul>
 *   <li>the public read API (default / "web" mode) — controllers active by default, and</li>
 *   <li>the ingestion job ({@code --spring.profiles.active=scrape}) — an
 *       {@code ApplicationRunner} that runs the pipeline once and exits.</li>
 * </ul>
 * The web HTTP server is disabled in {@code scrape} mode (see
 * {@code application-scrape.yml}: {@code spring.main.web-application-type=none}),
 * so the same fat jar can be launched on the GitHub Actions runner for the daily
 * scrape and on fly.io for the read API.
 */
@SpringBootApplication
public class TripScrapperApplication {

    public static void main(String[] args) {
        SpringApplication.run(TripScrapperApplication.class, args);
    }
}
