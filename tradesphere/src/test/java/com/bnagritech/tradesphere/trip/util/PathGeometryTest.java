package com.bnagritech.tradesphere.trip.util;

import com.bnagritech.tradesphere.common.util.GeoUtils;
import com.bnagritech.tradesphere.trip.routing.LatLng;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathGeometryTest {

    // A straight east-west route of about 1.1 km
    private static final List<LatLng> ROUTE = List.of(new LatLng(26.85, 80.95), new LatLng(26.85, 80.96));

    @Test
    void pointOnTheLineIsZeroMetres() {
        double distance = PathGeometry.distanceToPathMeters(new LatLng(26.85, 80.955), ROUTE);
        assertEquals(0, distance, 0.5);
    }

    @Test
    void pointAboutHundredMetresOffTheLine() {
        // 0.0009 degrees of latitude is about 100 m
        double distance = PathGeometry.distanceToPathMeters(new LatLng(26.8509, 80.955), ROUTE);
        assertEquals(100, distance, 2);
    }

    @Test
    void pointBeyondTheEndIsMeasuredToTheEndPoint() {
        LatLng beyond = new LatLng(26.85, 80.97);
        double distance = PathGeometry.distanceToPathMeters(beyond, ROUTE);
        double toEnd = GeoUtils.distanceMeters(26.85, 80.97, 26.85, 80.96);
        assertEquals(toEnd, distance, 0.5);
    }

    @Test
    void emptyPathIsInfinitelyFar() {
        assertTrue(Double.isInfinite(PathGeometry.distanceToPathMeters(new LatLng(26.85, 80.95), List.of())));
    }

    @Test
    void singlePointPathIsMeasuredToThatPoint() {
        double distance = PathGeometry.distanceToPathMeters(new LatLng(26.85, 80.95),
                List.of(new LatLng(26.86, 80.95)));
        assertEquals(GeoUtils.distanceMeters(26.85, 80.95, 26.86, 80.95), distance, 0.01);
    }
}
