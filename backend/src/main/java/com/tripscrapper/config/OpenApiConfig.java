package com.tripscrapper.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * springdoc-openapi configuration (TS-106). springdoc 3.0.x is the line that
 * supports Spring Boot 4.x / Spring Framework 7 (the 2.8.x line stays on Spring
 * Boot 3.5.x). Swagger UI is enabled by default and disabled in the prod profile.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    public OpenAPI tripScrapperOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("TripScrapper API")
                        .description("Public read API for discounted weekend getaway deals (API contract v1).")
                        .version("v1")
                        .contact(new Contact().name("TripScrapper"))
                        .license(new License().name("Proprietary")));
    }
}
