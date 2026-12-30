package com.bnagritech.tradesphere.trip.routing;

import java.util.List;

/**
 * One route through the waypoints, in order. For N waypoints there are N-1 legs:
 * leg i goes from waypoint i to waypoint i+1.
 */
public record RouteResult(
        String provider,
        List<LatLng> path,
        double distanceMeters,
        double durationSeconds,
        List<Leg> legs) {

    public record Leg(double distanceMeters, double durationSeconds) {
    }
}
