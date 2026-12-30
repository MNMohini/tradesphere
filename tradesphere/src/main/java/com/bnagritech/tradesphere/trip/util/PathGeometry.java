package com.bnagritech.tradesphere.trip.util;

import com.bnagritech.tradesphere.common.util.GeoUtils;
import com.bnagritech.tradesphere.trip.routing.LatLng;

import java.util.List;

/** Distance from a GPS point to a route line. Accurate for route-sized distances (a few kilometres). */
public final class PathGeometry {

    private PathGeometry() {
    }

    /** Shortest distance in meters from the point to any segment of the path. Infinity if the path is empty. */
    public static double distanceToPathMeters(LatLng point, List<LatLng> path) {
        if (path == null || path.isEmpty()) {
            return Double.POSITIVE_INFINITY;
        }
        if (path.size() == 1) {
            LatLng only = path.get(0);
            return GeoUtils.distanceMeters(point.latitude(), point.longitude(), only.latitude(), only.longitude());
        }
        double best = Double.POSITIVE_INFINITY;
        for (int i = 0; i < path.size() - 1; i++) {
            best = Math.min(best, distanceToSegmentMeters(point, path.get(i), path.get(i + 1)));
        }
        return best;
    }

    /**
     * Works in degrees around the point, with longitude scaled by cos(latitude) so one degree of
     * each axis is about the same length. Finds the closest point on the segment, then measures
     * the real distance to it with the Haversine formula.
     */
    static double distanceToSegmentMeters(LatLng p, LatLng a, LatLng b) {
        double cosLat = Math.cos(Math.toRadians(p.latitude()));
        double ax = (a.longitude() - p.longitude()) * cosLat;
        double ay = a.latitude() - p.latitude();
        double bx = (b.longitude() - p.longitude()) * cosLat;
        double by = b.latitude() - p.latitude();

        double dx = bx - ax;
        double dy = by - ay;
        double lengthSquared = dx * dx + dy * dy;
        // Position of the closest point along a→b, clamped to the segment ends; the point itself is (0,0)
        double t = lengthSquared == 0 ? 0 : clamp(-(ax * dx + ay * dy) / lengthSquared, 0, 1);
        double closestX = ax + t * dx;
        double closestY = ay + t * dy;

        double closestLat = p.latitude() + closestY;
        double closestLng = p.longitude() + (cosLat == 0 ? 0 : closestX / cosLat);
        return GeoUtils.distanceMeters(p.latitude(), p.longitude(), closestLat, closestLng);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
