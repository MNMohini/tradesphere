package com.bnagritech.tradesphere.trip.routing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Routing with the Google Routes API (computeRoutes). One call per trip start, and one per re-route.
 * The key stays on the server: it is never sent to the app.
 * Created by TripRoutingConfig when app.routing.provider is GOOGLE.
 */
public class GoogleRoutingProvider implements RoutingProvider {

    static final String ENDPOINT = "https://routes.googleapis.com/directions/v2:computeRoutes";
    // Ask only for the fields we use: a smaller response, and it is billed the same way
    static final String FIELD_MASK = "routes.distanceMeters,routes.duration,"
            + "routes.polyline.encodedPolyline,routes.legs.distanceMeters,routes.legs.duration";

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
        if (apiKey == null || apiKey.isBlank()) {
            throw new RoutingException("GOOGLE_ROUTES_API_KEY is not set");
        }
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

        String json;
        try {
            json = restClient.post()
                    .uri(ENDPOINT)
                    .header("X-Goog-Api-Key", apiKey)
                    .header("X-Goog-FieldMask", FIELD_MASK)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            throw new RoutingException("Google Routes request failed: " + e.getMessage(), e);
        }
        return parse(json);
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
