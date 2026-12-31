package com.bnagritech.tradesphere.trip.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

import java.time.Instant;

/** One planned outlet on the trip, in the order the agent will visit it. Its status comes from the Visit, not from here. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TripStop {

    private int sequence;
    private String visitId;        // tracking number, e.g. VI000000012
    private String visitMongoId;   // used to read the visit's current status
    private String outletCode;
    private String outletName;
    private GeoJsonPoint location; // the outlet's saved location

    // Set when the agent skipped this outlet on the trip. Its visit is cancelled with the same reason.
    private Instant skippedAt;
    private String skipReason;
}
