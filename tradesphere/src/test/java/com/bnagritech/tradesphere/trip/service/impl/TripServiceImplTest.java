package com.bnagritech.tradesphere.trip.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.common.util.GeoUtils;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.trip.dto.EndTripRequest;
import com.bnagritech.tradesphere.trip.dto.RerouteRequest;
import com.bnagritech.tradesphere.trip.dto.StartTripRequest;
import com.bnagritech.tradesphere.trip.dto.TrackPointsRequest;
import com.bnagritech.tradesphere.trip.dto.TrackResponse;
import com.bnagritech.tradesphere.trip.dto.TripPointRequest;
import com.bnagritech.tradesphere.trip.dto.TripResponse;
import com.bnagritech.tradesphere.trip.model.RouteSnapshot;
import com.bnagritech.tradesphere.trip.model.Trip;
import com.bnagritech.tradesphere.trip.model.TripPoint;
import com.bnagritech.tradesphere.trip.model.TripStatus;
import com.bnagritech.tradesphere.trip.model.TripStop;
import com.bnagritech.tradesphere.trip.repository.TripPointRepository;
import com.bnagritech.tradesphere.trip.repository.TripRepository;
import com.bnagritech.tradesphere.trip.routing.LatLng;
import com.bnagritech.tradesphere.trip.routing.RouteResult;
import com.bnagritech.tradesphere.trip.routing.RoutingProvider;
import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripServiceImplTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final String TODAY = LocalDate.now(IST).toString();

    @Mock private TripRepository tripRepository;
    @Mock private TripPointRepository tripPointRepository;
    @Mock private VisitRepository visitRepository;
    @Mock private OutletRepository outletRepository;
    @Mock private RoutingProvider routingProvider;
    @Mock private SequenceGenerator sequenceGenerator;

    @InjectMocks private TripServiceImpl service;

    private final User agent = User.builder().id("U1").userName("agent1").role(UserRole.SALES_REPRESENTATIVE).build();

    @BeforeEach
    void enableFeature() {
        ReflectionTestUtils.setField(service, "enabled", true);
    }

    // ---------------------------------------------------------------------
    // Start
    // ---------------------------------------------------------------------

    @Test
    void startBuildsTheRouteThroughTheOutletsInVisitOrder() {
        Visit v1 = plannedVisit("VI000000001", "v1-id", "OUT-1");
        Visit v2 = plannedVisit("VI000000002", "v2-id", "OUT-2");
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        when(visitRepository.findByUserIdAndVisitDayOrderByCreatedAtAsc("U1", TODAY)).thenReturn(List.of(v1, v2));
        when(outletRepository.findById("OUT-1")).thenReturn(Optional.of(outlet("OUT-1", "Alpha", 26.851, 80.951)));
        when(outletRepository.findById("OUT-2")).thenReturn(Optional.of(outlet("OUT-2", "Beta", 26.853, 80.953)));
        when(sequenceGenerator.next("Trip")).thenReturn(7L);
        when(routingProvider.route(anyList())).thenReturn(routeResult(3000, 420));
        when(routingProvider.name()).thenReturn("OSRM");
        when(tripRepository.save(any(Trip.class))).thenAnswer(inv -> inv.getArgument(0));
        when(visitRepository.findById("v1-id")).thenReturn(Optional.of(v1));
        when(visitRepository.findById("v2-id")).thenReturn(Optional.of(v2));

        TripResponse response = service.start(startRequest(null), agent);

        assertEquals("TR000000007", response.getTripId());
        assertEquals(TripStatus.ACTIVE, response.getStatus());
        assertEquals(List.of("VI000000001", "VI000000002"),
                response.getStops().stream().map(TripResponse.Stop::visitId).toList());
        assertEquals("PENDING", response.getStops().get(0).status());
        assertEquals("VI000000001", response.getNextVisitId());
        assertEquals(3000, response.getRoute().distanceMeters(), 1e-9);
        assertEquals("VI000000002", response.getRoute().legs().get(1).toVisitId());

        // One routing call, origin first, then the outlets in visiting order
        ArgumentCaptor<List<LatLng>> waypoints = ArgumentCaptor.forClass(List.class);
        verify(routingProvider).route(waypoints.capture());
        assertEquals(3, waypoints.getValue().size());
        assertEquals(26.84, waypoints.getValue().get(0).latitude(), 1e-9);
        assertEquals(26.851, waypoints.getValue().get(1).latitude(), 1e-9);
        assertEquals(26.853, waypoints.getValue().get(2).latitude(), 1e-9);
    }

    @Test
    void startIsNotFoundWhileTheFeatureIsOff() {
        ReflectionTestUtils.setField(service, "enabled", false);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(null), agent));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(tripRepository, never()).save(any());
    }

    @Test
    void startRejectsASecondActiveTrip() {
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.of(new Trip()));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(null), agent));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void startRejectsAVisitThatIsNotPlanned() {
        Visit done = plannedVisit("VI000000003", "v3-id", "OUT-3");
        done.setStatus(VisitStatus.COMPLETED);
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        when(visitRepository.findByVisitId("VI000000003")).thenReturn(Optional.of(done));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(List.of("VI000000003")), agent));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void startRejectsAPoorGpsFixBeforeLookingAtVisits() {
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(null, 500.0), agent));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(visitRepository, never()).findByUserIdAndVisitDayOrderByCreatedAtAsc(any(), any());
    }

    // ---------------------------------------------------------------------
    // GPS batches
    // ---------------------------------------------------------------------

    @Test
    void batchAddsDistanceAndSkipsPointsAlreadyReceived() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection()))
                .thenReturn(List.of(TripPoint.builder().clientPointId("b").build()));
        stubNextStopVisit(VisitStatus.PLANNED);

        // about 99 m east of the origin, accurate, one minute ago
        TrackPointsRequest batch = trackRequest(
                point(26.85, 80.951, 5.0, now.minusSeconds(60), "a"),
                point(26.85, 80.952, 5.0, now.minusSeconds(50), "b"));   // already received

        TrackResponse response = service.addPoints("TR000000001", batch, agent);

        assertEquals(1, response.getAccepted());
        assertEquals(1, response.getDuplicates());
        assertEquals(0, response.getRejected());
        assertEquals(99.4, response.getActualDistanceMeters(), 1.0);
        assertFalse(response.isOffRoute());
        assertEquals("VI000000012", response.getNextStop().visitId());
        assertFalse(response.getNextStop().arrivalReady());
    }

    @Test
    void aGpsJumpIsRejectedAndNotStored() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // about 9 km away, one minute later: 150 m/s
        TrackResponse response = service.addPoints("TR000000001",
                trackRequest(point(26.85, 81.04, 5.0, now.minusSeconds(540), "jump")), agent);

        assertEquals(0, response.getAccepted());
        assertEquals(1, response.getRejected());
        assertTrue(response.getRejectedReasons().get(0).contains("GPS error"));
        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
        verify(tripPointRepository, never()).saveAll(anyList());
    }

    @Test
    void inaccuratePointsAreStoredButNotUsedForDistance() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        TrackResponse response = service.addPoints("TR000000001",
                trackRequest(point(26.85, 80.955, 400.0, now.minusSeconds(60), "noisy")), agent);

        assertEquals(1, response.getAccepted());
        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
        ArgumentCaptor<List<TripPoint>> stored = listCaptor();
        verify(tripPointRepository).saveAll(stored.capture());
        assertFalse(stored.getValue().get(0).isUsedForDistance());
    }

    @Test
    void threeBatchesAwayFromTheRouteFlagOffRoute() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // about 220 m north of the route each time
        TrackResponse first = service.addPoints("TR000000001",
                trackRequest(point(26.852, 80.951, 5.0, now.minusSeconds(480), "p1")), agent);
        TrackResponse second = service.addPoints("TR000000001",
                trackRequest(point(26.852, 80.9512, 5.0, now.minusSeconds(420), "p2")), agent);
        TrackResponse third = service.addPoints("TR000000001",
                trackRequest(point(26.852, 80.9514, 5.0, now.minusSeconds(360), "p3")), agent);

        assertFalse(first.isOffRoute());
        assertFalse(second.isOffRoute());
        assertTrue(third.isOffRoute());
        assertTrue(third.getDistanceFromRouteMeters() > 100);
    }

    @Test
    void arrivalIsReadyInsideTheCheckInRadius() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // the outlet is at 26.85, 80.955: this point is about 50 m away
        TrackResponse response = service.addPoints("TR000000001",
                trackRequest(point(26.85045, 80.955, 5.0, now.minusSeconds(60), "near")), agent);

        assertTrue(response.getNextStop().arrivalReady());
        assertTrue(response.getNextStop().distanceMeters() < 100);
    }

    @Test
    void batchCannotBeSentToSomeoneElsesTrip() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        trip.setUserId("SOMEONE-ELSE");
        stubTrip(trip);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.addPoints("TR000000001", trackRequest(point(26.85, 80.95, 5.0, Instant.now(), "x")), agent));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    // ---------------------------------------------------------------------
    // Re-route and end
    // ---------------------------------------------------------------------

    @Test
    void rerouteIsThrottled() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        trip.setLastRerouteAt(Instant.now().minusSeconds(30));
        stubTrip(trip);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.reroute("TR000000001", rerouteRequest(), agent));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatusCode());
    }

    @Test
    void rerouteReplacesTheRouteFromTheCurrentPosition() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        stubTrip(trip);
        stubNextStopVisit(VisitStatus.PLANNED);
        when(routingProvider.route(anyList())).thenReturn(routeResult(900, 200));
        stubSave();

        TripResponse response = service.reroute("TR000000001", rerouteRequest(), agent);

        assertEquals(1, response.getRoute().rerouteCount());
        assertEquals(900, response.getRoute().distanceMeters(), 1e-9);
        assertFalse(response.isOffRoute());
        // initial distance is kept for the final comparison
        assertEquals(1000, trip.getInitialDistanceMeters(), 1e-9);
    }

    @Test
    void endFixesTheDistanceAndReturnsTheSummary() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        trip.setActualDistanceMeters(500);
        stubTrip(trip);
        stubNextStopVisit(VisitStatus.COMPLETED);
        when(tripRepository.save(any(Trip.class))).thenAnswer(inv -> inv.getArgument(0));

        TripResponse response = service.end("TR000000001",
                EndTripRequest.builder().reason("Last outlet done").build(), agent);

        assertEquals(TripStatus.ENDED, response.getStatus());
        assertEquals("Last outlet done", response.getEndReason());
        assertNotNull(response.getEndedAt());
        assertEquals(-50.0, response.getSummary().deviationPercent(), 1e-9);
        assertEquals(1, response.getSummary().outletsDone());
        assertEquals(0, response.getSummary().outletsPending());
    }

    @Test
    void endedTripCannotBeEndedAgain() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        trip.setStatus(TripStatus.ENDED);
        stubTrip(trip);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.end("TR000000001", null, agent));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void nightlyJobDoesNothingWhileTheFeatureIsOff() {
        ReflectionTestUtils.setField(service, "enabled", false);

        assertEquals(0, service.closeStaleTrips());
        verify(tripRepository, never()).findByStatusAndVisitDayLessThan(any(), any());
    }

    // ---------------------------------------------------------------------
    // Test data
    // ---------------------------------------------------------------------

    private void stubTrip(Trip trip) {
        when(tripRepository.findByTripId("TR000000001")).thenReturn(Optional.of(trip));
    }

    /** The nearest pending stop's visit, looked up when the response is built. */
    private void stubNextStopVisit(VisitStatus status) {
        when(visitRepository.findById("v2-id")).thenReturn(Optional.of(
                Visit.builder().id("v2-id").visitId("VI000000012").status(status).build()));
    }

    /** The service saves the trip and returns what it saved. */
    private void stubSave() {
        when(tripRepository.save(any(Trip.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Trip activeTrip(Instant startedAt) {
        // Route along latitude 26.85 from longitude 80.95 to 80.96, one stop at 26.85 / 80.955
        List<RouteSnapshot.PathPoint> path = new ArrayList<>(List.of(
                new RouteSnapshot.PathPoint(26.85, 80.95),
                new RouteSnapshot.PathPoint(26.85, 80.96)));
        RouteSnapshot route = RouteSnapshot.builder()
                .provider("OSRM")
                .distanceMeters(1000)
                .durationSeconds(120)
                .calculatedAt(startedAt)
                .path(path)
                .legs(new ArrayList<>())
                .build();
        TripStop stop = TripStop.builder()
                .sequence(1)
                .visitId("VI000000012")
                .visitMongoId("v2-id")
                .outletCode("OUT-9")
                .outletName("Gamma")
                .location(new GeoJsonPoint(80.955, 26.85))
                .build();
        return Trip.builder()
                .id("trip-mongo-id")
                .tripId("TR000000001")
                .userId("U1")
                .visitDay(TODAY)
                .status(TripStatus.ACTIVE)
                .startedAt(startedAt)
                .stops(new ArrayList<>(List.of(stop)))
                .route(route)
                .initialDistanceMeters(1000)
                .actualDistanceMeters(0)
                .lastLocation(new GeoJsonPoint(80.95, 26.85))
                .lastPointAt(startedAt)
                .build();
    }

    private Visit plannedVisit(String visitId, String mongoId, String outletCode) {
        return Visit.builder()
                .id(mongoId)
                .visitId(visitId)
                .userId("U1")
                .visitDay(TODAY)
                .status(VisitStatus.PLANNED)
                .outletCodes(new ArrayList<>(List.of(outletCode)))
                .build();
    }

    private Outlet outlet(String code, String name, double lat, double lng) {
        return Outlet.builder()
                .id(code + "-id")
                .outletCode(code)
                .name(name)
                .status(OutletStatus.ACTIVE)
                .location(new GeoJsonPoint(lng, lat))
                .build();
    }

    private RouteResult routeResult(double distance, double duration) {
        return new RouteResult("OSRM",
                List.of(new LatLng(26.84, 80.94), new LatLng(26.85, 80.95), new LatLng(26.85, 80.96)),
                distance, duration,
                List.of(new RouteResult.Leg(distance / 2, duration / 2), new RouteResult.Leg(distance / 2, duration / 2)));
    }

    private StartTripRequest startRequest(List<String> visitIds) {
        return startRequest(visitIds, 10.0);
    }

    private StartTripRequest startRequest(List<String> visitIds, Double accuracy) {
        return StartTripRequest.builder()
                .origin(GeoPointDto.builder().latitude(26.84).longitude(80.94).accuracyMeters(accuracy).build())
                .visitIds(visitIds)
                .build();
    }

    private TrackPointsRequest trackRequest(TripPointRequest... points) {
        return TrackPointsRequest.builder().points(List.of(points)).build();
    }

    private TripPointRequest point(double lat, double lng, double accuracy, Instant recordedAt, String clientPointId) {
        return TripPointRequest.builder()
                .latitude(lat)
                .longitude(lng)
                .accuracyMeters(accuracy)
                .recordedAt(recordedAt)
                .clientPointId(clientPointId)
                .build();
    }

    private RerouteRequest rerouteRequest() {
        return RerouteRequest.builder()
                .location(GeoPointDto.builder().latitude(26.84).longitude(80.94).accuracyMeters(10.0).build())
                .build();
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<List<TripPoint>> listCaptor() {
        return ArgumentCaptor.forClass(List.class);
    }
}
