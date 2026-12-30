package com.bnagritech.tradesphere.trip.repository;

import com.bnagritech.tradesphere.trip.model.TripPoint;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Collection;
import java.util.List;

public interface TripPointRepository extends MongoRepository<TripPoint, String> {

    /** Only the client point ids are needed, to find which points of a batch were already stored. */
    @Query(value = "{ 'tripId': ?0, 'clientPointId': { $in: ?1 } }", fields = "{ 'clientPointId': 1 }")
    List<TripPoint> findReceivedClientPointIds(String tripId, Collection<String> clientPointIds);
}
