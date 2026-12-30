package com.bnagritech.tradesphere.trip.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** What the app gets back after sending a GPS batch. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TrackResponse {

    private int accepted;            // stored and used for distance (or stored, if inaccurate)
    private int duplicates;          // already received earlier: safe to ignore
    private int rejected;            // not stored, see rejectedReasons
    private List<String> rejectedReasons;

    private boolean offRoute;        // true after several batches in a row away from the route
    private Double distanceFromRouteMeters;
    private double actualDistanceMeters;
    private NextStop nextStop;       // null when no stop is left

    public record NextStop(String visitId, int sequence, String outletName,
                           double distanceMeters, boolean arrivalReady) {
    }
}
