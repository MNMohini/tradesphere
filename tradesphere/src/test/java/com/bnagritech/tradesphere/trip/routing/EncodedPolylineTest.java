package com.bnagritech.tradesphere.trip.routing;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EncodedPolylineTest {

    // Google's published example: three points, precision 5
    private static final String GOOGLE_EXAMPLE = "_p~iF~ps|U_ulLnnqC_mqNvxq`@";

    @Test
    void decodesTheGoogleExample() {
        List<LatLng> points = EncodedPolyline.decode(GOOGLE_EXAMPLE, 5);

        assertEquals(3, points.size());
        assertEquals(38.5, points.get(0).latitude(), 1e-6);
        assertEquals(-120.2, points.get(0).longitude(), 1e-6);
        assertEquals(40.7, points.get(1).latitude(), 1e-6);
        assertEquals(-120.95, points.get(1).longitude(), 1e-6);
        assertEquals(43.252, points.get(2).latitude(), 1e-6);
        assertEquals(-126.453, points.get(2).longitude(), 1e-6);
    }

    @Test
    void emptyInputGivesNoPoints() {
        assertTrue(EncodedPolyline.decode("", 6).isEmpty());
        assertTrue(EncodedPolyline.decode(null, 6).isEmpty());
    }

    @Test
    void truncatedInputIsRejected() {
        // The last character is removed, so the final value never ends
        String truncated = GOOGLE_EXAMPLE.substring(0, GOOGLE_EXAMPLE.length() - 1);
        assertThrows(IllegalArgumentException.class, () -> EncodedPolyline.decode(truncated, 5));
    }
}
