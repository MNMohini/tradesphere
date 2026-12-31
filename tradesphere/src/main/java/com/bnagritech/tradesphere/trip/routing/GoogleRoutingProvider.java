package com.bnagritech.tradesphere.trip.routing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Routing with the Google Routes API. A trip start and a skipped outlet use computeRouteMatrix (to choose the order)
 * and computeRoutes; a re-route only computeRoutes. The matrix is billed per pair of points: about n x n for n outlets.
 * The key stays on the server: it is never sent to the app.
 * Created by TripRoutingConfig when app.routing.provider is GOOGLE.
 */
public class GoogleRoutingProvider implements RoutingProvider {

    static final String ENDPOINT = "https://routes.googleapis.com/directions/v2:computeRoutes";
    // Ask only for the fields we use: a smaller response, and it is billed the same way
    static final String FIELD_MASK = "routes.distanceMeters,routes.duration,"
            + "routes.polyline.encodedPolyline,routes.legs.distanceMeters,routes.legs.duration";

    static final String MATRIX_ENDPOINT = "https://routes.googleapis.com/distanceMatrix/v2:computeRouteMatrix";
    static final String MATRIX_FIELD_MASK = "originIndex,destinationIndex,status,condition,distanceMeters";
    // The most pairs (origins x destinations) Google takes in one matrix request
    private static final int MAX_MATRIX_ELEMENTS = 625;

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String apiKey;
    private final RestClient restClient;

    public GoogleRoutingProvider(String apiKey, long timeoutSeconds) {
        this.apiKey = apiKey;
        this.restClient = RoutingHttp.restClient(timeoutSeconds);
    }

    @Override
    public String name() {
        return "GOOGLE";
    }

    @Override
    public RouteResult route(List<LatLng> waypoints) {
        if (waypoints.size() < 2) {
            throw new RoutingException("At least two waypoints are needed");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("origin", waypoint(waypoints.get(0)));
        body.put("destination", waypoint(waypoints.get(waypoints.size() - 1)));
        if (waypoints.size() > 2) {
            body.put("intermediates", waypoints.subList(1, waypoints.size() - 1).stream()
                    .map(GoogleRoutingProvider::waypoint)
                    .toList());
        }
        body.put("travelMode", "DRIVE");
        body.put("routingPreference", "TRAFFIC_UNAWARE");   // traffic-aware routing costs more; off for now
        body.put("polylineQuality", "OVERVIEW");

        return parse(post(ENDPOINT, FIELD_MASK, body));
    }

    @Override
    public double[][] distances(List<LatLng> points) {
        int size = points.size();
        if (size < 2) {
            throw new RoutingException("At least two points are needed");
        }
        double[][] distances = new double[size][size];
        for (double[] row : distances) {
            Arrays.fill(row, Double.POSITIVE_INFINITY);
        }
        // Nobody drives back to the start (point 0), so it is not a destination
        List<Map<String, Object>> destinations = matrixPoints(points.subList(1, size));
        int originsPerRequest = MAX_MATRIX_ELEMENTS / destinations.size();
        for (int from = 0; from < size; from += originsPerRequest) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("origins", matrixPoints(points.subList(from, Math.min(from + originsPerRequest, size))));
            body.put("destinations", destinations);
            body.put("travelMode", "DRIVE");
            body.put("routingPreference", "TRAFFIC_UNAWARE");
            readDistances(post(MATRIX_ENDPOINT, MATRIX_FIELD_MASK, body), from, distances);
        }
        return distances;
    }

    private static List<Map<String, Object>> matrixPoints(List<LatLng> points) {
        return points.stream().map(point -> Map.<String, Object>of("waypoint", waypoint(point))).toList();
    }

    /** Fills in the pairs of one matrix response. firstOrigin = the point that has originIndex 0 in it. */
    static void readDistances(String body, int firstOrigin, double[][] distances) {
        if (body == null || body.isBlank()) {
            throw new RoutingException("Google Routes returned an empty matrix");
        }
        try {
            JsonNode elements = JSON.readTree(body);
            if (!elements.isArray()) {
                throw new RoutingException("Google Routes returned no matrix");
            }
            for (JsonNode element : elements) {
                if (!"ROUTE_EXISTS".equals(element.path("condition").asText())) {
                    continue;   // no road, or an error for this pair: it stays infinity
                }
                int origin = firstOrigin + element.path("originIndex").asInt();
                int destination = 1 + element.path("destinationIndex").asInt();
                distances[origin][destination] = element.path("distanceMeters").asDouble();
            }
        } catch (JsonProcessingException e) {
            throw new RoutingException("Google Routes matrix could not be read", e);
        }
    }

    private String post(String endpoint, String fieldMask, Map<String, Object> body) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new RoutingException("GOOGLE_ROUTES_API_KEY is not set");
        }
        try {
            return restClient.post()
                    .uri(endpoint)
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", fieldMask)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            throw new RoutingException("Google Routes request failed: " + e.getMessage(), e);
        }
    }

    static Map<String, Object> waypoint(LatLng point) {
        return Map.of("location", Map.of("latLng",
                Map.of("latitude", point.latitude(), "longitude", point.longitude())));
    }

    /** Reads a computeRoutes response. Package-private so it can be tested without the network. */
    static RouteResult parse(String body) {
        if (body == null || body.isBlank()) {
            throw new RoutingException("Google Routes returned an empty response");
        }
        try {
            JsonNode route = JSON.readTree(body).path("routes").path(0);
            if (route.isMissingNode()) {
                throw new RoutingException("Google Routes returned no route");
            }
            List<RouteResult.Leg> legs = new ArrayList<>();
            for (JsonNode leg : route.path("legs")) {
                legs.add(new RouteResult.Leg(
                        leg.path("distanceMeters").asDouble(),
                        seconds(leg.path("duration").asText())));
            }
            return new RouteResult(
                    "GOOGLE",
                    EncodedPolyline.decode(route.path("polyline").path("encodedPolyline").asText(), 5),
                    route.path("distanceMeters").asDouble(),
                    seconds(route.path("duration").asText()),
                    legs);
        } catch (JsonProcessingException e) {
            throw new RoutingException("Google Routes response could not be read", e);
        }
    }

    /** Google sends durations as text such as "1234s". */
    static double seconds(String duration) {
        if (duration == null || duration.isBlank()) {
            return 0;
        }
        String number = duration.endsWith("s") ? duration.substring(0, duration.length() - 1) : duration;
        try {
            return Double.parseDouble(number);
        } catch (NumberFormatException e) {
            throw new RoutingException("Unreadable duration from Google: " + duration, e);
        }
    }
}
