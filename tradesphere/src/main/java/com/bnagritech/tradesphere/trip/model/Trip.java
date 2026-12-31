package com.bnagritech.tradesphere.trip.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * One run from home through the planned outlets. Started by the agent, ended by the agent or the nightly job.
 * GPS points are kept in their own collection (TripPoint), not in this document.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "trips")
@CompoundIndexes({
        // a user can run only one trip at a time
        @CompoundIndex(name = "one_active_trip_per_user", def = "{'userId': 1}", unique = true,
                partialFilter = "{ 'status': 'ACTIVE' }"),
        @CompoundIndex(name = "user_day_started", def = "{'userId': 1, 'visitDay': 1, 'startedAt': -1}")
})
public class Trip {

    @Id
    private String id;

    // Tracking number shown to users: TR000000001
    @Indexed(unique = true)
    private String tripId;

    // Optimistic lock: two GPS batches at the same time cannot both change the distance
    @Version
    private Long version;

    private String userId;
    private String userName;             // snapshot

    // Calendar day in IST as "yyyy-MM-dd", same convention as Visit.visitDay
    private String visitDay;

    private TripStatus status;

    private GeoJsonPoint origin;         // where the agent was when the trip started (home, usually)
    private Double originAccuracyMeters;

    private Instant startedAt;
    private Instant endedAt;
    private String endReason;

    @Builder.Default
    private List<TripStop> stops = new ArrayList<>();

    private RouteSnapshot route;         // the route in use now; replaced on every re-route
    @Builder.Default
    private List<RouteChange> routeHistory = new ArrayList<>();   // every route of this trip, the first one included
    private double initialDistanceMeters; // planned distance when the trip started; never changes

    private double actualDistanceMeters; // GPS distance travelled so far (only steps that passed the distance rules)

    // The counted point: the last fix that added distance. The next step is measured from here,
    // and it moves only when a step is added.
    private GeoJsonPoint lastLocation;
    private Double lastAccuracyMeters;
    private Instant lastPointAt;

    // The newest usable fix, even if it added no distance. Used for "near the outlet", off-route and next stop.
    private GeoJsonPoint latestLocation;
    private Instant latestPointAt;

    private int offRouteBatches;         // consecutive GPS batches that were off the route
    private boolean offRoute;
    private int rerouteCount;
    private Instant lastRerouteAt;

    @CreatedDate
    private Instant createdAt;

    @LastModifiedDate
    private Instant updatedAt;

    private String createdBy;
    private String updatedBy;
}
