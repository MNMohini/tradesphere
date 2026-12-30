package com.bnagritech.tradesphere.trip.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One GPS point of a trip. Kept apart from Trip so a full day of points never grows one document.
 * Points are deleted 90 days after they were received (TTL index).
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "trip_points")
@CompoundIndexes({
        @CompoundIndex(name = "trip_time", def = "{'tripId': 1, 'recordedAt': 1}"),
        // the phone retries a batch: the same point must not be stored twice
        @CompoundIndex(name = "trip_client_point", def = "{'tripId': 1, 'clientPointId': 1}", unique = true)
})
public class TripPoint {

    public static final int RETENTION_DAYS = 90;

    @Id
    private String id;

    private String tripId;              // TR000000001
    private String userId;

    private GeoJsonPoint location;
    private Double accuracyMeters;
    private Double speedMps;
    private Double headingDeg;
    private boolean mock;               // the phone reported a mock/spoofed location
    private boolean usedForDistance;    // true only if this point added distance (see TripServiceImpl.countsAsDistance)

    private Instant recordedAt;         // phone time
    @Indexed(expireAfter = RETENTION_DAYS + "d")
    private Instant receivedAt;      // server time, the TTL field

    private String clientPointId;       // sent by the app, unique per trip
}
