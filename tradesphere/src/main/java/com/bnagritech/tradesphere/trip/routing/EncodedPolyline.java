package com.bnagritech.tradesphere.trip.routing;

import java.util.ArrayList;
import java.util.List;

/**
 * Decodes the "encoded polyline" string used by Google (precision 5) and OSRM polyline6 (precision 6).
 * Both providers send the line this way; the app receives plain lat/lng points instead.
 */
public final class EncodedPolyline {

    private EncodedPolyline() {
    }

    public static List<LatLng> decode(String encoded, int precision) {
        List<LatLng> points = new ArrayList<>();
        if (encoded == null || encoded.isEmpty()) {
            return points;
        }
        double factor = Math.pow(10, precision);
        int[] index = {0};
        int lat = 0;
        int lng = 0;
        while (index[0] < encoded.length()) {
            lat += readSignedValue(encoded, index);
            lng += readSignedValue(encoded, index);
            points.add(new LatLng(lat / factor, lng / factor));
        }
        return points;
    }

    private static int readSignedValue(String encoded, int[] index) {
        int result = 0;
        int shift = 0;
        int b;
        do {
            if (index[0] >= encoded.length()) {
                throw new IllegalArgumentException("Encoded polyline ends in the middle of a value");
            }
            b = encoded.charAt(index[0]++) - 63;
            result |= (b & 0x1f) << shift;
            shift += 5;
        } while (b >= 0x20);
        return (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
    }
}
