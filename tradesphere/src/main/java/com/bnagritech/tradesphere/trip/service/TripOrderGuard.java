package com.bnagritech.tradesphere.trip.service;

import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.trip.model.TripStatus;
import com.bnagritech.tradesphere.trip.model.TripStop;
import com.bnagritech.tradesphere.trip.repository.TripRepository;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * Keeps check-ins in the order of the running trip. The visit module asks this before a check-in.
 * Visits that are not on the trip, and users without a running trip, are not affected.
 */
@Component
@RequiredArgsConstructor
public class TripOrderGuard {

    private final TripRepository tripRepository;
    private final VisitRepository visitRepository;

    @Value("${app.trip.enabled:false}")
    private boolean enabled = false;

    /** Refuses the check-in when an earlier outlet of the trip is still waiting. */
    public void requireNextStop(Visit visit) {
        if (!enabled || visit.getId() == null) {
            return;
        }
        List<TripStop> stops = tripRepository.findFirstByUserIdAndStatus(visit.getUserId(), TripStatus.ACTIVE)
                .map(trip -> trip.getStops())
                .orElse(List.of());
        if (stops.stream().noneMatch(stop -> visit.getId().equals(stop.getVisitMongoId()))) {
            return;
        }
        for (TripStop stop : stops) {
            if (visit.getId().equals(stop.getVisitMongoId())) {
                return;
            }
            boolean waiting = visitRepository.findById(stop.getVisitMongoId())
                    .filter(earlier -> earlier.getStatus() == VisitStatus.PLANNED)
                    .isPresent();
            if (waiting) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The next outlet of your trip is "
                        + stop.getOutletName() + ". Go there first, or skip it on the trip screen.");
            }
        }
    }
}
