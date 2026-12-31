package com.bnagritech.tradesphere.trip.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** One route of a trip and why it was made. Entries are only added, so the distances can be checked later. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RouteChange {

    public enum Type { START, REROUTE, SKIP }

    /** How the order of the outlets was chosen. */
    public enum OrderBasis {
        /** Shortest by road distance. */
        ROAD,
        /** Shortest by straight distance, because the road distances were not available. */
        STRAIGHT_LINE,
        /** The order did not change. */
        KEPT
    }

    private Type type;
    private Instant changedAt;
    private GeoJsonPoint from;          // where the agent was

    // Null when no outlet was left to route to
    private OrderBasis orderBasis;
    private String provider;
    private double distanceMeters;

    /** The outlets of this route in order, each with the distance from the one before. */
    @Builder.Default
    private List<RouteSnapshot.Leg> legs = new ArrayList<>();

    // Only for SKIP
    private String skippedVisitId;
    private String skipReason;
}
