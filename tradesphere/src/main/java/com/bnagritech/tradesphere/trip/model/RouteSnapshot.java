package com.bnagritech.tradesphere.trip.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** The route the agent is following, as returned by the routing provider. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RouteSnapshot {

    private String provider;             // OSRM or GOOGLE
    private double distanceMeters;
    private double durationSeconds;
    private Instant calculatedAt;

    /** The line to draw, as lat/lng pairs, already decoded on the server. */
    @Builder.Default
    private List<PathPoint> path = new ArrayList<>();

    /** One entry per leg: the leg that ends at the stop with this visitId. */
    @Builder.Default
    private List<Leg> legs = new ArrayList<>();

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class PathPoint {
        private double latitude;
        private double longitude;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Leg {
        private String toVisitId;
        private double distanceMeters;
        private double durationSeconds;
    }
}
