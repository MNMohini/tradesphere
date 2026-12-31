package com.bnagritech.tradesphere.trip.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.trip.dto.EndTripRequest;
import com.bnagritech.tradesphere.trip.dto.RerouteRequest;
import com.bnagritech.tradesphere.trip.dto.SkipStopRequest;
import com.bnagritech.tradesphere.trip.dto.StartTripRequest;
import com.bnagritech.tradesphere.trip.dto.TrackPointsRequest;
import com.bnagritech.tradesphere.trip.dto.TrackResponse;
import com.bnagritech.tradesphere.trip.dto.TripResponse;

import java.util.Optional;

public interface TripService {

    /** Builds the shortest route from the origin through today's planned outlets, and starts the trip. */
    TripResponse start(StartTripRequest request, User currentUser);

    /** The trip the user has in progress, if any. */
    Optional<TripResponse> findActive(User currentUser);

    TripResponse get(String tripId, User currentUser);

    /** Stores a batch of GPS points and checks the route. */
    TrackResponse addPoints(String tripId, TrackPointsRequest request, User currentUser);

    /** Recalculates the remaining route from the agent's current position. The order of the outlets stays the same. */
    TripResponse reroute(String tripId, RerouteRequest request, User currentUser);

    /** Skips the next outlet with a reason, cancels its visit, and finds the shortest route through the others. */
    TripResponse skip(String tripId, SkipStopRequest request, User currentUser);

    /** Ends the trip and fixes the actual distance. */
    TripResponse end(String tripId, EndTripRequest request, User currentUser);

    /** Nightly: closes trips from earlier days that were never ended. Returns how many were closed. */
    int closeStaleTrips();
}
