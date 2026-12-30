package com.bnagritech.tradesphere.trip.routing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the one RoutingProvider the trip module uses. Always exactly one bean, so an unknown
 * app.routing.provider value cannot stop the application from starting. Unknown values fall back to OSRM.
 */
@Slf4j
@Configuration
public class TripRoutingConfig {

    @Bean
    public RoutingProvider routingProvider(
            @Value("${app.routing.provider:OSRM}") String provider,
            @Value("${app.routing.osrm-base-url:http://localhost:5000}") String osrmBaseUrl,
            @Value("${app.routing.osrm-profile:driving}") String osrmProfile,
            @Value("${app.routing.google-api-key:}") String googleApiKey,
            @Value("${app.routing.timeout-seconds:10}") long timeoutSeconds) {
        String choice = provider == null ? "OSRM" : provider.trim().toUpperCase();
        if ("GOOGLE".equals(choice)) {
            log.info("Trip routing: Google Routes API");
            return new GoogleRoutingProvider(googleApiKey, timeoutSeconds);
        }
        if (!"OSRM".equals(choice)) {
            log.warn("Unknown app.routing.provider '{}', using OSRM", provider);
        }
        log.info("Trip routing: OSRM at {}", osrmBaseUrl);
        return new OsrmRoutingProvider(osrmBaseUrl, osrmProfile, timeoutSeconds);
    }
}
