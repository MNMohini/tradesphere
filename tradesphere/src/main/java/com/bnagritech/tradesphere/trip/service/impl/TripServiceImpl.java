package com.bnagritech.tradesphere.trip.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.common.util.GeoUtils;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.trip.dto.EndTripRequest;
import com.bnagritech.tradesphere.trip.dto.RerouteRequest;
import com.bnagritech.tradesphere.trip.dto.SkipStopRequest;
import com.bnagritech.tradesphere.trip.dto.StartTripRequest;
import com.bnagritech.tradesphere.trip.dto.TrackPointsRequest;
import com.bnagritech.tradesphere.trip.dto.TrackResponse;
import com.bnagritech.tradesphere.trip.dto.TripPointRequest;
import com.bnagritech.tradesphere.trip.dto.TripResponse;
import com.bnagritech.tradesphere.trip.model.RouteChange;
import com.bnagritech.tradesphere.trip.model.RouteSnapshot;
import com.bnagritech.tradesphere.trip.model.Trip;
import com.bnagritech.tradesphere.trip.model.TripPoint;
import com.bnagritech.tradesphere.trip.model.TripStatus;
import com.bnagritech.tradesphere.trip.model.TripStop;
import com.bnagritech.tradesphere.trip.repository.TripPointRepository;
import com.bnagritech.tradesphere.trip.repository.TripRepository;
import com.bnagritech.tradesphere.trip.routing.LatLng;
import com.bnagritech.tradesphere.trip.routing.RouteOptimizer;
import com.bnagritech.tradesphere.trip.routing.RouteResult;
import com.bnagritech.tradesphere.trip.routing.RoutingException;
import com.bnagritech.tradesphere.trip.routing.RoutingProvider;
import com.bnagritech.tradesphere.trip.service.TripService;
import com.bnagritech.tradesphere.trip.util.PathGeometry;
import com.bnagritech.tradesphere.visit.dto.CancelVisitRequest;
import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import com.bnagritech.tradesphere.visit.service.VisitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class TripServiceImpl implements TripService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(10);
    private static final Duration MAX_OFFLINE_AGE = Duration.ofHours(24);
    // A point may be a little older than the start tap (the GPS fix came first); anything older is not this trip
    private static final Duration START_TOLERANCE = Duration.ofMinutes(2);
    private static final int MAX_REJECT_REASONS = 5;

    private final TripRepository tripRepository;
    private final TripPointRepository tripPointRepository;
    private final VisitRepository visitRepository;
    private final OutletRepository outletRepository;
    private final RoutingProvider routingProvider;
    private final SequenceGenerator sequenceGenerator;
    private final VisitService visitService;

    // The trip feature is off until app.trip.enabled=true. With it off, every endpoint answers 404.
    @Value("${app.trip.enabled:false}")
    private boolean enabled = false;

    @Value("${app.trip.max-stops:25}")
    private int maxStops = 25;

    // Fixes less accurate than this are not used for route checks. Start and re-route also need a fix this good.
    @Value("${app.trip.max-accuracy-meters:100}")
    private double maxAccuracyMeters = 100.0;

    // Distance only counts fixes at least this accurate; a noisier fix can look like a few metres of walking
    @Value("${app.trip.distance-max-accuracy-meters:50}")
    private double distanceMaxAccuracyMeters = 50.0;

    // A move adds distance only if it is at least this far from the last counted point (or more, if the GPS is noisy)
    @Value("${app.trip.min-step-meters:30}")
    private double minStepMeters = 30.0;

    // Faster than this between two points is a GPS jump, not travel (42 m/s is about 150 km/h)
    @Value("${app.trip.max-speed-mps:42}")
    private double maxSpeedMps = 42.0;

    @Value("${app.trip.offroute-threshold-meters:100}")
    private double offRouteThresholdMeters = 100.0;

    @Value("${app.trip.offroute-consecutive-batches:3}")
    private int offRouteBatchesToFlag = 3;

    // Same radius as the outlet check-in, so "arrival ready" means the check-in will pass
    @Value("${app.trip.arrival-radius-meters:${app.visit.checkin-radius-meters:100}}")
    private double arrivalRadiusMeters = 100.0;

    @Value("${app.routing.reroute-min-interval-seconds:120}")
    private long rerouteMinIntervalSeconds = 120;

    private record PendingPoint(TripPointRequest request, Instant time) {
    }

    /** The stops in the order to visit them, and the road route through them. */
    private record PlannedRoute(List<TripStop> stops, RouteResult result, RouteChange.OrderBasis orderBasis) {
    }

    // ---------------------------------------------------------------------
    // Start
    // ---------------------------------------------------------------------

    @Override
    public TripResponse start(StartTripRequest request, User currentUser) {
        requireEnabled();
        if (tripRepository.findFirstByUserIdAndStatus(currentUser.getId(), TripStatus.ACTIVE).isPresent()) {
            throw alreadyActive();
        }
        GeoPointDto origin = request.getOrigin();
        requireGoodFix(origin.getAccuracyMeters(), "Your location");

        String today = LocalDate.now(IST).toString();
        List<TripStop> planned = new ArrayList<>();
        for (Visit visit : todaysPlannedVisits(currentUser, today)) {
            Outlet outlet = outletForVisit(visit);
            if (outlet.getLocation() == null) {
                throw badRequest(outlet.getName() + " has no saved location. Ask an administrator to add it before starting a trip.");
            }
            planned.add(TripStop.builder()
                    .visitId(visit.getVisitId())
                    .visitMongoId(visit.getId())
                    .outletCode(outlet.getOutletCode())
                    .outletName(outlet.getName())
                    .location(outlet.getLocation())
                    .build());
        }

        // The server chooses the order, so nobody can make the route longer
        PlannedRoute route = planShortestRoute(new LatLng(origin.getLatitude(), origin.getLongitude()), planned);
        RouteResult result = route.result();
        List<TripStop> stops = renumbered(route.stops());
        Instant now = Instant.now();
        GeoJsonPoint originPoint = point(origin.getLatitude(), origin.getLongitude());
        Trip trip = Trip.builder()
                .tripId(String.format("TR%09d", sequenceGenerator.next("Trip")))
                .userId(currentUser.getId())
                .userName(currentUser.getUsername())
                .visitDay(today)
                .status(TripStatus.ACTIVE)
                .origin(originPoint)
                .originAccuracyMeters(origin.getAccuracyMeters())
                .startedAt(now)
                .stops(stops)
                .route(toSnapshot(result, stops, now))
                .routeHistory(new ArrayList<>(List.of(
                        routeChange(RouteChange.Type.START, now, originPoint, route).build())))
                .initialDistanceMeters(result.distanceMeters())
                .actualDistanceMeters(0)
                .lastLocation(originPoint)
                .lastAccuracyMeters(origin.getAccuracyMeters())
                .lastPointAt(now)
                .latestLocation(originPoint)
                .latestPointAt(now)
                .createdBy(currentUser.getId())
                .updatedBy(currentUser.getId())
                .build();
        try {
            trip = tripRepository.save(trip);
        } catch (DuplicateKeyException e) {
            // Two start taps at the same moment: the unique index lets only one through
            throw alreadyActive();
        }
        log.info("Trip {} started by {} with {} stops ({} route)", trip.getTripId(), currentUser.getUsername(),
                stops.size(), routingProvider.name());
        return toResponse(trip);
    }

    // ---------------------------------------------------------------------
    // Read
    // ---------------------------------------------------------------------

    @Override
    public Optional<TripResponse> findActive(User currentUser) {
        requireEnabled();
        return tripRepository.findFirstByUserIdAndStatus(currentUser.getId(), TripStatus.ACTIVE).map(this::toResponse);
    }

    @Override
    public TripResponse get(String tripId, User currentUser) {
        requireEnabled();
        return toResponse(loadOwnedTrip(tripId, currentUser));
    }

    // ---------------------------------------------------------------------
    // GPS batches
    // ---------------------------------------------------------------------

    @Override
    public TrackResponse addPoints(String tripId, TrackPointsRequest request, User currentUser) {
        requireEnabled();
        Trip trip = loadOwnedTrip(tripId, currentUser);
        requireActive(trip);
        Instant now = Instant.now();

        // Points the server already has (the app retried the batch): skip them, do not count them again
        Set<String> alreadyReceived = tripPointRepository
                .findReceivedClientPointIds(trip.getTripId(), request.getPoints().stream()
                        .map(TripPointRequest::getClientPointId).toList())
                .stream()
                .map(TripPoint::getClientPointId)
                .collect(Collectors.toSet());

        int duplicates = 0;
        int rejected = 0;
        List<String> reasons = new ArrayList<>();
        Set<String> seenInBatch = new HashSet<>();
        List<PendingPoint> pending = new ArrayList<>();
        for (TripPointRequest p : request.getPoints()) {
            if (alreadyReceived.contains(p.getClientPointId()) || !seenInBatch.add(p.getClientPointId())) {
                duplicates++;
                continue;
            }
            String problem = timeProblem(p.getRecordedAt(), now);
            Instant time = p.getRecordedAt() == null ? now : p.getRecordedAt();
            if (problem == null && time.isBefore(trip.getStartedAt().minus(START_TOLERANCE))) {
                problem = "a point was recorded before the trip started";
            }
            if (problem != null) {
                rejected++;
                addReason(reasons, problem);
                continue;
            }
            pending.add(new PendingPoint(p, time));
        }
        pending.sort(Comparator.comparing(PendingPoint::time));

        // Two positions are kept. The "counted" point is the last one that added distance: the next step is measured
        // from it, and it moves only when a step is added, so a slow walker's distance is not lost. The "latest" point
        // is the newest usable fix; the outlet check, the off-route check and the next stop use it.
        GeoJsonPoint counted = trip.getLastLocation();
        Instant countedAt = trip.getLastPointAt();
        Double countedAccuracy = trip.getLastAccuracyMeters();
        GeoJsonPoint latest = trip.getLatestLocation() != null ? trip.getLatestLocation() : trip.getLastLocation();
        Instant latestAt = trip.getLatestPointAt() != null ? trip.getLatestPointAt() : trip.getLastPointAt();
        LatLng latestUsed = null;
        List<TripPoint> toStore = new ArrayList<>();
        int accepted = 0;

        for (PendingPoint pp : pending) {
            TripPointRequest p = pp.request();
            Instant time = pp.time();
            boolean accurate = p.getAccuracyMeters() == null || p.getAccuracyMeters() <= maxAccuracyMeters;
            boolean inOrder = latestAt == null || !time.isBefore(latestAt);
            boolean mock = Boolean.TRUE.equals(p.getIsMock());
            boolean usable = accurate && inOrder && !mock;

            double step = 0;
            boolean addsDistance = false;
            if (usable && counted != null) {
                // The speed is checked from the latest point. The counted point can be hours old after a long stop,
                // and over that time even a jump of some kilometres would look slow.
                double moved = GeoUtils.distanceMeters(latest.getY(), latest.getX(), p.getLatitude(), p.getLongitude());
                double seconds = Duration.between(latestAt, time).toMillis() / 1000.0;
                if (seconds > 0 && moved / seconds > maxSpeedMps) {
                    rejected++;
                    addReason(reasons, "a point jumped " + Math.round(moved) + " m in " + Math.round(seconds)
                            + " s, which is not possible (GPS error)");
                    continue;
                }
                step = GeoUtils.distanceMeters(counted.getY(), counted.getX(), p.getLatitude(), p.getLongitude());
                addsDistance = countsAsDistance(step, countedAccuracy, p.getAccuracyMeters());
            } else if (usable) {
                // the first usable point has nothing to measure from, so it becomes the counted point
                addsDistance = true;
            }

            if (usable) {
                latest = point(p.getLatitude(), p.getLongitude());
                latestAt = time;
                latestUsed = new LatLng(p.getLatitude(), p.getLongitude());
            }
            if (addsDistance) {
                trip.setActualDistanceMeters(trip.getActualDistanceMeters() + step);
                counted = point(p.getLatitude(), p.getLongitude());
                countedAt = time;
                countedAccuracy = p.getAccuracyMeters();
            }
            toStore.add(TripPoint.builder()
                    .tripId(trip.getTripId())
                    .userId(trip.getUserId())
                    .location(point(p.getLatitude(), p.getLongitude()))
                    .accuracyMeters(p.getAccuracyMeters())
                    .speedMps(p.getSpeedMps())
                    .headingDeg(p.getHeadingDeg())
                    .mock(mock)
                    .usedForDistance(addsDistance)
                    .recordedAt(time)
                    .receivedAt(now)
                    .clientPointId(p.getClientPointId())
                    .build());
            accepted++;
        }

        Double distanceFromRoute = null;
        if (latestUsed != null && trip.getRoute() != null) {
            distanceFromRoute = PathGeometry.distanceToPathMeters(latestUsed, toLatLngs(trip.getRoute().getPath()));
            trip.setOffRouteBatches(distanceFromRoute > offRouteThresholdMeters ? trip.getOffRouteBatches() + 1 : 0);
            trip.setOffRoute(trip.getOffRouteBatches() >= offRouteBatchesToFlag);
        }
        trip.setLastLocation(counted);
        trip.setLastPointAt(countedAt);
        trip.setLastAccuracyMeters(countedAccuracy);
        trip.setLatestLocation(latest);
        trip.setLatestPointAt(latestAt);
        trip.setUpdatedBy(currentUser.getId());

        // The trip is saved first. Its version check stops two batches from adding the same distance twice.
        Trip saved = tripRepository.save(trip);
        if (!toStore.isEmpty()) {
            try {
                tripPointRepository.saveAll(toStore);
            } catch (DuplicateKeyException e) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Some of these points were already received. Send the batch again.");
            }
        }

        // The distance to the next stop is measured from the newest fix, not from the counted point
        GeoJsonPoint here = saved.getLatestLocation() != null ? saved.getLatestLocation() : saved.getLastLocation();
        TrackResponse.NextStop nextStop = firstPendingStop(saved)
                .map(stop -> {
                    double distance = GeoUtils.distanceMeters(here.getY(), here.getX(),
                            stop.getLocation().getY(), stop.getLocation().getX());
                    return new TrackResponse.NextStop(stop.getVisitId(), stop.getSequence(), stop.getOutletName(),
                            Math.round(distance * 10.0) / 10.0, distance <= arrivalRadiusMeters);
                })
                .orElse(null);

        return TrackResponse.builder()
                .accepted(accepted)
                .duplicates(duplicates)
                .rejected(rejected)
                .rejectedReasons(reasons)
                .offRoute(saved.isOffRoute())
                .distanceFromRouteMeters(distanceFromRoute == null ? null : Math.round(distanceFromRoute * 10.0) / 10.0)
                .actualDistanceMeters(Math.round(saved.getActualDistanceMeters() * 10.0) / 10.0)
                .nextStop(nextStop)
                .build();
    }

    // ---------------------------------------------------------------------
    // Re-route and end
    // ---------------------------------------------------------------------

    @Override
    public TripResponse reroute(String tripId, RerouteRequest request, User currentUser) {
        requireEnabled();
        Trip trip = loadOwnedTrip(tripId, currentUser);
        requireActive(trip);
        Instant now = Instant.now();

        if (trip.getLastRerouteAt() != null) {
            long wait = rerouteMinIntervalSeconds - Duration.between(trip.getLastRerouteAt(), now).getSeconds();
            if (wait > 0) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "The route was recalculated a moment ago. Try again in " + wait + " seconds.");
            }
        }
        GeoPointDto current = request.getLocation();
        requireGoodFix(current.getAccuracyMeters(), "Your location");

        List<TripStop> remaining = pendingStops(trip);
        if (remaining.isEmpty()) {
            throw badRequest("No outlets are left on this trip to route to.");
        }
        List<LatLng> waypoints = new ArrayList<>();
        waypoints.add(new LatLng(current.getLatitude(), current.getLongitude()));
        remaining.forEach(stop -> waypoints.add(toLatLng(stop.getLocation())));

        RouteResult result = calculateRoute(waypoints);
        trip.setRoute(toSnapshot(result, remaining, now));
        addHistory(trip, routeChange(RouteChange.Type.REROUTE, now, point(current.getLatitude(), current.getLongitude()),
                new PlannedRoute(remaining, result, RouteChange.OrderBasis.KEPT)).build());
        trip.setRerouteCount(trip.getRerouteCount() + 1);
        trip.setLastRerouteAt(now);
        trip.setOffRouteBatches(0);
        trip.setOffRoute(false);
        trip.setUpdatedBy(currentUser.getId());
        return toResponse(tripRepository.save(trip));
    }

    @Override
    public TripResponse skip(String tripId, SkipStopRequest request, User currentUser) {
        requireEnabled();
        Trip trip = loadOwnedTrip(tripId, currentUser);
        requireActive(trip);
        String visitId = request.getVisitId().trim();
        String reason = request.getReason().trim();

        TripStop stop = stopOf(trip, visitId)
                .orElseThrow(() -> badRequest("Visit " + visitId + " is not on this trip"));
        if (stop.getSkippedAt() != null) {
            // The app sends it again when the answer got lost
            cancelSkippedVisit(trip, stop, currentUser);
            return toResponse(trip);
        }
        List<TripStop> pending = pendingStops(trip);
        if (pending.isEmpty() || !visitId.equals(pending.get(0).getVisitId())) {
            throw badRequest("Only the next outlet of the trip can be skipped");
        }
        GeoPointDto current = request.getLocation();
        requireGoodFix(current.getAccuracyMeters(), "Your location");

        List<TripStop> remaining = pending.subList(1, pending.size());
        PlannedRoute route = remaining.isEmpty() ? null
                : planShortestRoute(new LatLng(current.getLatitude(), current.getLongitude()), remaining);

        // Routing takes a while and GPS batches change the trip meanwhile, so the change is made on the newest version
        trip = loadOwnedTrip(tripId, currentUser);
        requireActive(trip);
        stop = stopOf(trip, visitId).orElseThrow(() -> badRequest("Visit " + visitId + " is not on this trip"));
        Instant now = Instant.now();
        stop.setSkippedAt(now);
        stop.setSkipReason(reason);
        if (route != null) {
            trip.setStops(withNewOrder(trip.getStops(), route.stops()));
            trip.setRoute(toSnapshot(route.result(), route.stops(), now));
            trip.setOffRouteBatches(0);
            trip.setOffRoute(false);
        }
        addHistory(trip, routeChange(RouteChange.Type.SKIP, now, point(current.getLatitude(), current.getLongitude()), route)
                .skippedVisitId(visitId)
                .skipReason(reason)
                .build());
        trip.setUpdatedBy(currentUser.getId());
        Trip saved = tripRepository.save(trip);
        cancelSkippedVisit(saved, stop, currentUser);
        log.info("Trip {}: {} skipped outlet {}", saved.getTripId(), currentUser.getUsername(), stop.getOutletCode());
        return toResponse(saved);
    }

    @Override
    public TripResponse end(String tripId, EndTripRequest request, User currentUser) {
        requireEnabled();
        Trip trip = loadOwnedTrip(tripId, currentUser);
        requireActive(trip);
        Instant now = Instant.now();
        EndTripRequest body = request == null ? new EndTripRequest() : request;

        // An optional last position adds the final stretch under the same rules as GPS batches:
        // accurate enough for distance, far enough from the counted point, and not a GPS jump
        GeoPointDto last = body.getLocation();
        GeoJsonPoint latest = trip.getLatestLocation() != null ? trip.getLatestLocation() : trip.getLastLocation();
        Instant latestAt = trip.getLatestPointAt() != null ? trip.getLatestPointAt() : trip.getLastPointAt();
        if (last != null && trip.getLastLocation() != null && latestAt != null && !now.isBefore(latestAt)) {
            GeoJsonPoint counted = trip.getLastLocation();
            double step = GeoUtils.distanceMeters(counted.getY(), counted.getX(), last.getLatitude(), last.getLongitude());
            double moved = GeoUtils.distanceMeters(latest.getY(), latest.getX(), last.getLatitude(), last.getLongitude());
            double seconds = Duration.between(latestAt, now).toMillis() / 1000.0;
            boolean jump = seconds > 0 && moved / seconds > maxSpeedMps;
            if (!jump && countsAsDistance(step, trip.getLastAccuracyMeters(), last.getAccuracyMeters())) {
                trip.setActualDistanceMeters(trip.getActualDistanceMeters() + step);
                trip.setLastLocation(point(last.getLatitude(), last.getLongitude()));
                trip.setLastPointAt(now);
                trip.setLastAccuracyMeters(last.getAccuracyMeters());
            }
        }

        trip.setStatus(TripStatus.ENDED);
        trip.setEndedAt(now);
        trip.setEndReason(blankToNull(body.getReason()) == null ? "MANUAL" : body.getReason().trim());
        trip.setUpdatedBy(currentUser.getId());
        Trip saved = tripRepository.save(trip);
        log.info("Trip {} ended: {} m travelled, {} re-routes", saved.getTripId(),
                Math.round(saved.getActualDistanceMeters()), saved.getRerouteCount());
        return toResponse(saved);
    }

    // ---------------------------------------------------------------------
    // Nightly job
    // ---------------------------------------------------------------------

    @Override
    public int closeStaleTrips() {
        if (!enabled) {
            return 0;
        }
        String today = LocalDate.now(IST).toString();
        int closed = 0;
        for (Trip trip : tripRepository.findByStatusAndVisitDayLessThan(TripStatus.ACTIVE, today)) {
            try {
                trip.setStatus(TripStatus.AUTO_CLOSED);
                // Trips from before latestPointAt was added only have lastPointAt
                Instant lastSeenAt = trip.getLatestPointAt() != null ? trip.getLatestPointAt() : trip.getLastPointAt();
                trip.setEndedAt(lastSeenAt != null ? lastSeenAt : trip.getStartedAt());
                trip.setEndReason("AUTO_CLOSED_END_OF_DAY");
                trip.setUpdatedBy("system");
                tripRepository.save(trip);
                closed++;
            } catch (OptimisticLockingFailureException e) {
                log.info("Trip {} changed while it was being closed; skipped", trip.getTripId());
            }
        }
        return closed;
    }

    // ---------------------------------------------------------------------
    // Helpers: visits and outlets
    // ---------------------------------------------------------------------

    /** All of them: an outlet cannot be left out before the trip, only skipped with a reason during it. */
    private List<Visit> todaysPlannedVisits(User user, String today) {
        List<Visit> visits = visitRepository.findByUserIdAndVisitDayOrderByCreatedAtAsc(user.getId(), today).stream()
                .filter(v -> v.getStatus() == VisitStatus.PLANNED)
                .toList();
        if (visits.isEmpty()) {
            throw badRequest("You have no planned visits for today. Plan visits first.");
        }
        if (visits.size() > maxStops) {
            throw badRequest("A trip can have at most " + maxStops + " outlets. You have " + visits.size()
                    + " planned visits today. Complete some of them before you start the trip.");
        }
        return visits;
    }

    private Outlet outletForVisit(Visit visit) {
        String ref = visit.getOutletCodes() == null || visit.getOutletCodes().isEmpty()
                ? null : visit.getOutletCodes().get(0);
        if (ref == null) {
            throw badRequest("Visit " + visit.getVisitId() + " has no outlet");
        }
        Outlet outlet = outletRepository.findById(ref)
                .or(() -> outletRepository.findByOutletCode(ref))
                .orElseThrow(() -> badRequest("The outlet for visit " + visit.getVisitId() + " was not found"));
        if (outlet.getStatus() != OutletStatus.ACTIVE) {
            throw badRequest(outlet.getName() + " is not active, so it cannot be on a trip");
        }
        return outlet;
    }

    /** Stops still PENDING, in route order. A stop is pending while its visit is still PLANNED. */
    private List<TripStop> pendingStops(Trip trip) {
        return trip.getStops().stream()
                .filter(stop -> "PENDING".equals(stopStatus(stop)))
                .toList();
    }

    private static Optional<TripStop> stopOf(Trip trip, String visitId) {
        return trip.getStops().stream().filter(stop -> visitId.equals(stop.getVisitId())).findFirst();
    }

    /** The visit of a skipped stop is cancelled, so it is no longer waiting. Does nothing when that is already done. */
    private void cancelSkippedVisit(Trip trip, TripStop stop, User user) {
        if ("PENDING".equals(stopStatus(stop))) {
            visitService.cancelVisit(stop.getVisitId(), CancelVisitRequest.builder()
                    .reason("Skipped on trip " + trip.getTripId() + ": " + stop.getSkipReason())
                    .build(), user);
        }
    }

    /** The stops that are not on the new route stay in front; the others follow in the new order. */
    private static List<TripStop> withNewOrder(List<TripStop> stops, List<TripStop> newOrder) {
        List<String> newIds = newOrder.stream().map(TripStop::getVisitId).toList();
        List<TripStop> result = new ArrayList<>(stops.stream()
                .filter(stop -> !newIds.contains(stop.getVisitId()))
                .toList());
        stops.stream()
                .filter(stop -> newIds.contains(stop.getVisitId()))
                .sorted(Comparator.comparingInt(stop -> newIds.indexOf(stop.getVisitId())))
                .forEach(result::add);
        return renumbered(result);
    }

    private static List<TripStop> renumbered(List<TripStop> stops) {
        for (int i = 0; i < stops.size(); i++) {
            stops.get(i).setSequence(i + 1);
        }
        return stops;
    }

    private Optional<TripStop> firstPendingStop(Trip trip) {
        return trip.getStops().stream()
                .filter(stop -> "PENDING".equals(stopStatus(stop)))
                .findFirst();
    }

    /** Reads the visit's current status and maps it to the stop status the app shows. */
    private String stopStatus(TripStop stop) {
        if (stop.getVisitMongoId() == null) {
            return "UNKNOWN";
        }
        return visitRepository.findById(stop.getVisitMongoId())
                .map(visit -> visit.getStatus() == VisitStatus.CANCELLED && stop.getSkippedAt() != null
                        ? "SKIPPED" : toStopStatus(visit.getStatus()))
                .orElse("UNKNOWN");
    }

    private static String toStopStatus(VisitStatus status) {
        if (status == null) {
            return "UNKNOWN";
        }
        return switch (status) {
            case PLANNED -> "PENDING";
            case IN_PROGRESS -> "ARRIVED";
            case COMPLETED -> "DONE";
            case MISSED -> "MISSED";
            case CANCELLED -> "CANCELLED";
            default -> "UNKNOWN";
        };
    }

    // ---------------------------------------------------------------------
    // Helpers: routing
    // ---------------------------------------------------------------------

    /** The order with the shortest total distance from the origin to the last outlet, and the route in that order. */
    private PlannedRoute planShortestRoute(LatLng origin, List<TripStop> stops) {
        List<LatLng> points = new ArrayList<>();
        points.add(origin);
        stops.forEach(stop -> points.add(toLatLng(stop.getLocation())));

        RouteChange.OrderBasis basis = RouteChange.OrderBasis.ROAD;
        List<TripStop> ordered = new ArrayList<>(stops);
        if (stops.size() > 1) {
            double[][] distances;
            try {
                distances = routingProvider.distances(points);
            } catch (RoutingException e) {
                log.warn("Road distances from {} failed, using straight distances for the order: {}",
                        routingProvider.name(), e.getMessage());
                distances = straightDistances(points);
                basis = RouteChange.OrderBasis.STRAIGHT_LINE;
            }
            ordered = new ArrayList<>(RouteOptimizer.shortestOrder(distances).stream()
                    .map(number -> stops.get(number - 1))
                    .toList());
        }

        List<LatLng> waypoints = new ArrayList<>();
        waypoints.add(origin);
        ordered.forEach(stop -> waypoints.add(toLatLng(stop.getLocation())));
        return new PlannedRoute(ordered, calculateRoute(waypoints), basis);
    }

    private static double[][] straightDistances(List<LatLng> points) {
        double[][] distances = new double[points.size()][points.size()];
        for (int i = 0; i < points.size(); i++) {
            for (int j = 0; j < points.size(); j++) {
                distances[i][j] = GeoUtils.distanceMeters(points.get(i).latitude(), points.get(i).longitude(),
                        points.get(j).latitude(), points.get(j).longitude());
            }
        }
        return distances;
    }

    /** route is null when no outlet was left to route to. */
    private RouteChange.RouteChangeBuilder routeChange(RouteChange.Type type, Instant now, GeoJsonPoint from,
                                                       PlannedRoute route) {
        RouteChange.RouteChangeBuilder change = RouteChange.builder().type(type).changedAt(now).from(from);
        return route == null ? change : change
                .orderBasis(route.orderBasis())
                .provider(route.result().provider())
                .distanceMeters(route.result().distanceMeters())
                .legs(toLegs(route.result(), route.stops()));
    }

    private static void addHistory(Trip trip, RouteChange change) {
        List<RouteChange> history = trip.getRouteHistory() == null
                ? new ArrayList<>() : new ArrayList<>(trip.getRouteHistory());
        history.add(change);
        trip.setRouteHistory(history);
    }

    private RouteResult calculateRoute(List<LatLng> waypoints) {
        try {
            return routingProvider.route(waypoints);
        } catch (RoutingException e) {
            log.warn("Routing with {} failed: {}", routingProvider.name(), e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The route could not be calculated right now. Try again in a moment.");
        }
    }

    private static List<RouteSnapshot.Leg> toLegs(RouteResult result, List<TripStop> stops) {
        List<RouteSnapshot.Leg> legs = new ArrayList<>();
        for (int i = 0; i < result.legs().size(); i++) {
            RouteResult.Leg leg = result.legs().get(i);
            String toVisitId = i < stops.size() ? stops.get(i).getVisitId() : null;
            legs.add(new RouteSnapshot.Leg(toVisitId, leg.distanceMeters(), leg.durationSeconds()));
        }
        return legs;
    }

    private RouteSnapshot toSnapshot(RouteResult result, List<TripStop> stops, Instant now) {
        List<RouteSnapshot.PathPoint> path = result.path().stream()
                .map(p -> new RouteSnapshot.PathPoint(p.latitude(), p.longitude()))
                .collect(Collectors.toCollection(ArrayList::new));
        return RouteSnapshot.builder()
                .provider(result.provider())
                .distanceMeters(result.distanceMeters())
                .durationSeconds(result.durationSeconds())
                .calculatedAt(now)
                .path(path)
                .legs(toLegs(result, stops))
                .build();
    }

    private static List<LatLng> toLatLngs(List<RouteSnapshot.PathPoint> path) {
        return path == null ? List.of() : path.stream()
                .map(p -> new LatLng(p.getLatitude(), p.getLongitude()))
                .toList();
    }

    // ---------------------------------------------------------------------
    // Helpers: responses and guards
    // ---------------------------------------------------------------------

    private TripResponse toResponse(Trip trip) {
        List<TripResponse.Stop> stops = new ArrayList<>();
        int done = 0;
        int pending = 0;
        String nextVisitId = null;
        for (TripStop stop : trip.getStops()) {
            String status = stopStatus(stop);
            stops.add(new TripResponse.Stop(stop.getSequence(), stop.getVisitId(), stop.getOutletCode(),
                    stop.getOutletName(), stop.getLocation().getY(), stop.getLocation().getX(), status));
            if ("DONE".equals(status)) {
                done++;
            }
            if ("PENDING".equals(status)) {
                pending++;
                if (nextVisitId == null) {
                    nextVisitId = stop.getVisitId();
                }
            }
        }

        TripResponse.Route route = null;
        RouteSnapshot snapshot = trip.getRoute();
        if (snapshot != null) {
            List<TripResponse.Point> path = snapshot.getPath() == null ? List.of() : snapshot.getPath().stream()
                    .map(p -> new TripResponse.Point(p.getLatitude(), p.getLongitude()))
                    .toList();
            List<TripResponse.Leg> legs = snapshot.getLegs() == null ? List.of() : snapshot.getLegs().stream()
                    .map(l -> new TripResponse.Leg(l.getToVisitId(), l.getDistanceMeters(), l.getDurationSeconds()))
                    .toList();
            route = new TripResponse.Route(snapshot.getProvider(), snapshot.getDistanceMeters(),
                    snapshot.getDurationSeconds(), snapshot.getCalculatedAt(), trip.getRerouteCount(), path, legs);
        }

        TripResponse.Summary summary = null;
        if (trip.getStatus() != TripStatus.ACTIVE) {
            Double deviation = trip.getInitialDistanceMeters() > 0
                    ? Math.round((trip.getActualDistanceMeters() - trip.getInitialDistanceMeters())
                    / trip.getInitialDistanceMeters() * 1000.0) / 10.0
                    : null;
            summary = new TripResponse.Summary(trip.getInitialDistanceMeters(), trip.getActualDistanceMeters(),
                    deviation, done, pending, trip.getRerouteCount());
        }

        return TripResponse.builder()
                .tripId(trip.getTripId())
                .status(trip.getStatus())
                .visitDay(trip.getVisitDay())
                .startedAt(trip.getStartedAt())
                .endedAt(trip.getEndedAt())
                .endReason(trip.getEndReason())
                .origin(trip.getOrigin() == null ? null
                        : new TripResponse.Point(trip.getOrigin().getY(), trip.getOrigin().getX()))
                .stops(stops)
                .route(route)
                .actualDistanceMeters(Math.round(trip.getActualDistanceMeters() * 10.0) / 10.0)
                .offRoute(trip.isOffRoute())
                .nextVisitId(nextVisitId)
                .summary(summary)
                .build();
    }

    private Trip loadOwnedTrip(String tripId, User user) {
        return tripRepository.findByTripId(tripId).or(() -> tripRepository.findById(tripId))
                .filter(t -> user.getId().equals(t.getUserId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found: " + tripId));
    }

    private void requireActive(Trip trip) {
        if (trip.getStatus() != TripStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This trip has already ended (" + trip.getStatus() + ").");
        }
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip tracking is not enabled on this server");
        }
    }

    private void requireGoodFix(Double accuracyMeters, String what) {
        if (accuracyMeters != null && accuracyMeters > maxAccuracyMeters) {
            throw badRequest(what + " is not accurate enough (" + Math.round(accuracyMeters)
                    + " m). Wait for a better GPS fix and try again.");
        }
    }

    /**
     * A move adds distance only when the fix is accurate enough for distance (50 m) and the step is bigger than the
     * GPS noise of the two fixes: at least 30 m, or their accuracies added together if that is more.
     * A shorter step is not counted and the counted point stays where it was.
     */
    private boolean countsAsDistance(double step, Double countedAccuracy, Double accuracy) {
        if (accuracy != null && accuracy > distanceMaxAccuracyMeters) {
            return false;
        }
        double noise = orZero(countedAccuracy) + orZero(accuracy);
        return step >= Math.max(minStepMeters, noise);
    }

    private static double orZero(Double value) {
        return value == null ? 0 : value;
    }

    /** null when the time is acceptable; otherwise the reason the point is rejected. */
    private static String timeProblem(Instant recordedAt, Instant now) {
        if (recordedAt == null) {
            return null;
        }
        if (recordedAt.isAfter(now.plus(MAX_CLOCK_SKEW))) {
            return "a point time is in the future (check the phone clock)";
        }
        if (recordedAt.isBefore(now.minus(MAX_OFFLINE_AGE))) {
            return "a point is older than " + MAX_OFFLINE_AGE.toHours() + " hours";
        }
        return null;
    }

    private static void addReason(List<String> reasons, String reason) {
        if (reasons.size() < MAX_REJECT_REASONS && !reasons.contains(reason)) {
            reasons.add(reason);
        }
    }

    private static GeoJsonPoint point(double latitude, double longitude) {
        return new GeoJsonPoint(longitude, latitude);
    }

    private static LatLng toLatLng(GeoJsonPoint point) {
        return new LatLng(point.getY(), point.getX());
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException alreadyActive() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "You already have a trip in progress. Resume it, or end it before starting another.");
    }
}
