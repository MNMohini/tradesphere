package com.bnagritech.tradesphere.trip.routing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Routing with a self-hosted OSRM server (OpenStreetMap data). No cost per call.
 * Endpoint used: GET {base}/route/v1/{profile}/{lng,lat;lng,lat;...}
 * Created by TripRoutingConfig when app.routing.provider is OSRM (the default).
 */
public class OsrmRoutingProvider implements RoutingProvider {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String baseUrl;
    private final String profile;
    private final RestClient restClient;

    public OsrmRoutingProvider(String baseUrl, String profile, long timeoutSeconds) {
        this.baseUrl = baseUrl;
        this.profile = profile;
        this.restClient = RoutingHttp.restClient(timeoutSeconds);
    }

    @Override
    public String name() {
        return "OSRM";
    }

    @Override
    public RouteResult route(List<LatLng> waypoints) {
        if (waypoints.size() < 2) {
            throw new RoutingException("At least two waypoints are needed");
        }
        // OSRM takes longitude first
        String coordinates = waypoints.stream()
                .map(p -> p.longitude() + "," + p.latitude())
                .collect(Collectors.joining(";"));
        String url = baseUrl + "/route/v1/" + profile + "/" + coordinates
                + "?overview=full&geometries=polyline6&steps=false";
        String body;
        try {
            body = restClient.get().uri(url).retrieve().body(String.class);
        } catch (RestClientException e) {
            throw new RoutingException("OSRM request failed: " + e.getMessage(), e);
        }
        return parse(body);
    }

    /** Reads an OSRM /route response. Package-private so it can be tested without a server. */
    static RouteResult parse(String body) {
        if (body == null || body.isBlank()) {
            throw new RoutingException("OSRM returned an empty response");
        }
        try {
            JsonNode root = JSON.readTree(body);
            String code = root.path("code").asText();
            if (!"Ok".equals(code)) {
                throw new RoutingException("OSRM could not route: " + code);
            }
            JsonNode route = root.path("routes").path(0);
            if (route.isMissingNode()) {
                throw new RoutingException("OSRM returned no route");
            }
            List<RouteResult.Leg> legs = new ArrayList<>();
            for (JsonNode leg : route.path("legs")) {
                legs.add(new RouteResult.Leg(leg.path("distance").asDouble(), leg.path("duration").asDouble()));
            }
            return new RouteResult(
                    "OSRM",
                    EncodedPolyline.decode(route.path("geometry").asText(), 6),
                    route.path("distance").asDouble(),
                    route.path("duration").asDouble(),
                    legs);
        } catch (JsonProcessingException e) {
            throw new RoutingException("OSRM response could not be read", e);
        }
    }
}
