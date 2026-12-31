package com.bnagritech.tradesphere.trip.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.trip.dto.EndTripRequest;
import com.bnagritech.tradesphere.trip.dto.RerouteRequest;
import com.bnagritech.tradesphere.trip.dto.SkipStopRequest;
import com.bnagritech.tradesphere.trip.dto.StartTripRequest;
import com.bnagritech.tradesphere.trip.dto.TrackPointsRequest;
import com.bnagritech.tradesphere.trip.dto.TrackResponse;
import com.bnagritech.tradesphere.trip.dto.TripResponse;
import com.bnagritech.tradesphere.trip.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Trip endpoints (route from home through the planned outlets, and GPS tracking). All need: Authorization: Bearer <token>
 * Every endpoint answers 404 while app.trip.enabled is false.
 *
 *  POST /api/trips/start                 start a trip from the current location; returns the route
 *  GET  /api/trips/active                the trip in progress (to resume after a restart)
 *  GET  /api/trips/{tripId}              full state: stops, route, progress
 *  POST /api/trips/{tripId}/track        a batch of GPS points (max 100)
 *  POST /api/trips/{tripId}/reroute      new route from the current position through the pending outlets
 *  POST /api/trips/{tripId}/skip         skip the next outlet with a reason; returns the new route
 *  POST /api/trips/{tripId}/end          end the trip; returns the distance summary
 */
@RestController
@RequestMapping("/api/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;

    /** { "origin": { "latitude": 26.85, "longitude": 80.95, "accuracyMeters": 12 } } */
    @PostMapping("/start")
    public ResponseEntity<TripResponse> start(
            @Valid @RequestBody StartTripRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tripService.start(request, currentUser));
    }

    @GetMapping("/active")
    public ResponseEntity<TripResponse> active(@AuthenticationPrincipal User currentUser) {
        return tripService.findActive(currentUser)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No trip is in progress"));
    }

    @GetMapping("/{tripId}")
    public ResponseEntity<TripResponse> get(
            @PathVariable String tripId,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(tripService.get(tripId, currentUser));
    }

    /** { "points": [ { "latitude": 26.85, "longitude": 80.95, "accuracyMeters": 8, "recordedAt": "...", "clientPointId": "..." } ] } */
    @PostMapping("/{tripId}/track")
    public ResponseEntity<TrackResponse> track(
            @PathVariable String tripId,
            @Valid @RequestBody TrackPointsRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(tripService.addPoints(tripId, request, currentUser));
    }

    /** { "location": { "latitude": 26.86, "longitude": 80.94, "accuracyMeters": 10 } } */
    @PostMapping("/{tripId}/reroute")
    public ResponseEntity<TripResponse> reroute(
            @PathVariable String tripId,
            @Valid @RequestBody RerouteRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(tripService.reroute(tripId, request, currentUser));
    }

    /** { "visitId": "VI000000012", "reason": "Road is closed", "location": { "latitude": 26.86, "longitude": 80.94 } } */
    @PostMapping("/{tripId}/skip")
    public ResponseEntity<TripResponse> skip(
            @PathVariable String tripId,
            @Valid @RequestBody SkipStopRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(tripService.skip(tripId, request, currentUser));
    }

    /** Body is optional. { "location": {...}, "reason": "Last outlet done" } */
    @PostMapping("/{tripId}/end")
    public ResponseEntity<TripResponse> end(
            @PathVariable String tripId,
            @Valid @RequestBody(required = false) EndTripRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(tripService.end(tripId, request, currentUser));
    }
}
