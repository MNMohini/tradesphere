package com.bnagritech.tradesphere.trip.routing;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Reads saved sample responses of both routing providers. No network is used. */
class RoutingProvidersParseTest {

    private static final String GOOGLE_POLYLINE = "_p~iF~ps|U_ulLnnqC_mqNvxq`@";

    @Test
    void osrmResponseIsRead() {
        String body = """
                {"code":"Ok",
                 "routes":[{"geometry":"%s",
                            "legs":[{"distance":1000.5,"duration":120.2},{"distance":2000.0,"duration":300.0}],
                            "distance":3000.5,"duration":420.2}],
                 "waypoints":[]}
                """.formatted(GOOGLE_POLYLINE);

        RouteResult result = OsrmRoutingProvider.parse(body);

        assertEquals("OSRM", result.provider());
        assertEquals(3000.5, result.distanceMeters(), 1e-9);
        assertEquals(420.2, result.durationSeconds(), 1e-9);
        assertEquals(3, result.path().size());
        assertEquals(2, result.legs().size());
        assertEquals(1000.5, result.legs().get(0).distanceMeters(), 1e-9);
        assertEquals(300.0, result.legs().get(1).durationSeconds(), 1e-9);
    }

    @Test
    void osrmNoRouteIsAnError() {
        String body = "{\"code\":\"NoRoute\",\"message\":\"Impossible route\"}";
        assertThrows(RoutingException.class, () -> OsrmRoutingProvider.parse(body));
    }

    @Test
    void osrmGarbageIsAnError() {
        assertThrows(RoutingException.class, () -> OsrmRoutingProvider.parse("<html>502</html>"));
        assertThrows(RoutingException.class, () -> OsrmRoutingProvider.parse(""));
    }

    @Test
    void googleResponseIsRead() {
        String body = """
                {"routes":[{"distanceMeters":3000,"duration":"420s",
                            "polyline":{"encodedPolyline":"%s"},
                            "legs":[{"distanceMeters":1000,"duration":"120s"},
                                    {"distanceMeters":2000,"duration":"300.5s"}]}]}
                """.formatted(GOOGLE_POLYLINE);

        RouteResult result = GoogleRoutingProvider.parse(body);

        assertEquals("GOOGLE", result.provider());
        assertEquals(3000, result.distanceMeters(), 1e-9);
        assertEquals(420, result.durationSeconds(), 1e-9);
        assertEquals(3, result.path().size());
        assertEquals(38.5, result.path().get(0).latitude(), 1e-6);
        assertEquals(-120.2, result.path().get(0).longitude(), 1e-6);
        assertEquals(300.5, result.legs().get(1).durationSeconds(), 1e-9);
    }

    @Test
    void googleEmptyRouteIsAnError() {
        assertThrows(RoutingException.class, () -> GoogleRoutingProvider.parse("{}"));
    }

    @Test
    void osrmDistancesAreReadAndNullMeansNoRoad() {
        String body = "{\"code\":\"Ok\",\"distances\":[[0,120.5],[null,0]]}";

        double[][] distances = OsrmRoutingProvider.parseDistances(body, 2);

        assertEquals(120.5, distances[0][1], 1e-9);
        assertEquals(Double.POSITIVE_INFINITY, distances[1][0]);
        assertThrows(RoutingException.class, () -> OsrmRoutingProvider.parseDistances("{\"code\":\"NoTable\"}", 2));
    }

    @Test
    void googleMatrixIsReadIntoTheRightPairs() {
        double[][] distances = new double[4][4];
        for (double[] row : distances) {
            Arrays.fill(row, Double.POSITIVE_INFINITY);
        }
        // The second request of a big trip: its first origin is point 2. Zero indexes may be left out.
        String body = """
                [{"destinationIndex":1,"status":{},"distanceMeters":822,"condition":"ROUTE_EXISTS"},
                 {"originIndex":1,"destinationIndex":0,"status":{},"distanceMeters":2919,"condition":"ROUTE_EXISTS"},
                 {"originIndex":1,"destinationIndex":1,"status":{},"condition":"ROUTE_NOT_FOUND"}]
                """;

        GoogleRoutingProvider.readDistances(body, 2, distances);

        assertEquals(822, distances[2][2], 1e-9);
        assertEquals(2919, distances[3][1], 1e-9);
        assertEquals(Double.POSITIVE_INFINITY, distances[3][2]);
        assertThrows(RoutingException.class, () -> GoogleRoutingProvider.readDistances("{\"error\":{}}", 0, distances));
    }

    @Test
    void googleDurationsAreParsed() {
        assertEquals(420, GoogleRoutingProvider.seconds("420s"), 1e-9);
        assertEquals(1.5, GoogleRoutingProvider.seconds("1.5s"), 1e-9);
        assertEquals(0, GoogleRoutingProvider.seconds(""), 1e-9);
        assertThrows(RoutingException.class, () -> GoogleRoutingProvider.seconds("abc"));
    }

    @Test
    void googleWaypointHasLatLngNesting() {
        Map<String, Object> waypoint = GoogleRoutingProvider.waypoint(new LatLng(26.85, 80.95));

        @SuppressWarnings("unchecked")
        Map<String, Object> location = (Map<String, Object>) waypoint.get("location");
        @SuppressWarnings("unchecked")
        Map<String, Object> latLng = (Map<String, Object>) location.get("latLng");
        assertEquals(26.85, (Double) latLng.get("latitude"), 1e-9);
        assertEquals(80.95, (Double) latLng.get("longitude"), 1e-9);
    }

    @Test
    void googleWithoutKeyFailsBeforeAnyCall() {
        GoogleRoutingProvider provider = new GoogleRoutingProvider("", 10);   // key not set
        assertThrows(RoutingException.class,
                () -> provider.route(List.of(new LatLng(26.85, 80.95), new LatLng(26.86, 80.96))));
    }
}
