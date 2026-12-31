package com.bnagritech.tradesphere.trip.dto;

import com.bnagritech.tradesphere.trip.model.TripStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/** The trip as the app sees it. Stop status (PENDING, ARRIVED, DONE, MISSED, CANCELLED, SKIPPED) is read from each visit. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TripResponse {

    private String tripId;
    private TripStatus status;
    private String visitDay;
    private Instant startedAt;
    private Instant endedAt;
    private String endReason;

    private Point origin;
    private List<Stop> stops;
    private Route route;

    private double actualDistanceMeters;
    private boolean offRoute;
    private String nextVisitId;      // first stop still PENDING; null when none is left
    private Summary summary;         // filled once the trip is no longer ACTIVE

    public record Point(double latitude, double longitude) {
    }

    public record Stop(int sequence, String visitId, String outletCode, String outletName,
                       double latitude, double longitude, String status) {
    }

    public record Route(String provider, double distanceMeters, double durationSeconds, Instant calculatedAt,
                        int rerouteCount, List<Point> path, List<Leg> legs) {
    }

    public record Leg(String toVisitId, double distanceMeters, double durationSeconds) {
    }

    public record Summary(double plannedDistanceMeters, double actualDistanceMeters, Double deviationPercent,
                          int outletsDone, int outletsPending, int rerouteCount) {
    }
}
