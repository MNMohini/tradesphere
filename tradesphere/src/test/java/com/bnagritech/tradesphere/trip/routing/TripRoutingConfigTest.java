package com.bnagritech.tradesphere.trip.routing;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class TripRoutingConfigTest {

    private final TripRoutingConfig config = new TripRoutingConfig();

    @Test
    void googleIsChosenByName() {
        RoutingProvider provider = config.routingProvider("GOOGLE", "", "driving", "key", 10);
        assertInstanceOf(GoogleRoutingProvider.class, provider);
        assertEquals("GOOGLE", provider.name());
    }

    @Test
    void osrmIsTheDefault() {
        RoutingProvider provider = config.routingProvider("OSRM", "http://localhost:5000", "driving", "", 10);
        assertInstanceOf(OsrmRoutingProvider.class, provider);
    }

    @Test
    void anUnknownValueFallsBackToOsrmInsteadOfStoppingStartup() {
        RoutingProvider provider = config.routingProvider("bogus", "http://localhost:5000", "driving", "", 10);
        assertInstanceOf(OsrmRoutingProvider.class, provider);
    }

    @Test
    void nullValueFallsBackToOsrm() {
        RoutingProvider provider = config.routingProvider(null, "http://localhost:5000", "driving", "", 10);
        assertInstanceOf(OsrmRoutingProvider.class, provider);
    }
}
