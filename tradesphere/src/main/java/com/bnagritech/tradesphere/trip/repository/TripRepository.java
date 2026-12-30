package com.bnagritech.tradesphere.trip.repository;

import com.bnagritech.tradesphere.trip.model.Trip;
import com.bnagritech.tradesphere.trip.model.TripStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface TripRepository extends MongoRepository<Trip, String> {

    Optional<Trip> findByTripId(String tripId);

    /** The trip a user has in progress right now (a user may have only one). */
    Optional<Trip> findFirstByUserIdAndStatus(String userId, TripStatus status);

    /** Used by the nightly job: trips still open from an earlier day. */
    List<Trip> findByStatusAndVisitDayLessThan(TripStatus status, String visitDay);
}
