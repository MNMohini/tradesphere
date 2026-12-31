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
import com.bnagritech.tradesphere.trip.routing.RouteResult;
import com.bnagritech.tradesphere.trip.routing.RoutingException;
import com.bnagritech.tradesphere.trip.routing.RoutingProvider;
import com.bnagritech.tradesphere.visit.dto.CancelVisitRequest;
import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import com.bnagritech.tradesphere.visit.service.VisitService;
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
    @Mock private VisitService visitService;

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
    void startBuildsTheShortestRouteWhateverTheOrderOfPlanning() {
        Visit v1 = plannedVisit("VI000000001", "v1-id", "OUT-1");
        Visit v2 = plannedVisit("VI000000002", "v2-id", "OUT-2");
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        when(visitRepository.findByUserIdAndVisitDayOrderByCreatedAtAsc("U1", TODAY)).thenReturn(List.of(v2, v1));
        when(outletRepository.findById("OUT-1")).thenReturn(Optional.of(outlet("OUT-1", "Alpha", 26.851, 80.951)));
        when(outletRepository.findById("OUT-2")).thenReturn(Optional.of(outlet("OUT-2", "Beta", 26.853, 80.953)));
        when(sequenceGenerator.next("Trip")).thenReturn(7L);
        // origin, OUT-2, OUT-1: OUT-1 comes first on the road
        when(routingProvider.distances(anyList())).thenReturn(new double[][]{{0, 3000, 1000}, {0, 0, 2000}, {0, 2000, 0}});
        when(routingProvider.route(anyList())).thenReturn(routeResult(3000, 420));
        when(routingProvider.name()).thenReturn("OSRM");
        when(tripRepository.save(any(Trip.class))).thenAnswer(inv -> inv.getArgument(0));
        when(visitRepository.findById("v1-id")).thenReturn(Optional.of(v1));
        when(visitRepository.findById("v2-id")).thenReturn(Optional.of(v2));

        TripResponse response = service.start(startRequest(), agent);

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

        assertEquals(List.of(1, 2), response.getStops().stream().map(TripResponse.Stop::sequence).toList());
        RouteChange first = savedTrip().getRouteHistory().get(0);
        assertEquals(RouteChange.Type.START, first.getType());
        assertEquals(RouteChange.OrderBasis.ROAD, first.getOrderBasis());
        assertEquals(3000, first.getDistanceMeters(), 1e-9);
        assertEquals("VI000000001", first.getLegs().get(0).getToVisitId());
    }

    @Test
    void startUsesStraightDistancesWhenTheRoadDistancesFail() {
        Visit far = plannedVisit("VI000000001", "v1-id", "OUT-1");
        Visit near = plannedVisit("VI000000002", "v2-id", "OUT-2");
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        when(visitRepository.findByUserIdAndVisitDayOrderByCreatedAtAsc("U1", TODAY)).thenReturn(List.of(far, near));
        when(outletRepository.findById("OUT-1")).thenReturn(Optional.of(outlet("OUT-1", "Far", 26.90, 80.94)));
        when(outletRepository.findById("OUT-2")).thenReturn(Optional.of(outlet("OUT-2", "Near", 26.85, 80.94)));
        when(routingProvider.distances(anyList())).thenThrow(new RoutingException("quota"));
        when(routingProvider.route(anyList())).thenReturn(routeResult(3000, 420));
        stubSave();

        TripResponse response = service.start(startRequest(), agent);

        assertEquals(List.of("Near", "Far"), response.getStops().stream().map(TripResponse.Stop::outletName).toList());
        assertEquals(RouteChange.OrderBasis.STRAIGHT_LINE, savedTrip().getRouteHistory().get(0).getOrderBasis());
    }

    @Test
    void startSaysSoWhenThereAreTooManyOutlets() {
        ReflectionTestUtils.setField(service, "maxStops", 1);
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        when(visitRepository.findByUserIdAndVisitDayOrderByCreatedAtAsc("U1", TODAY)).thenReturn(List.of(
                plannedVisit("VI000000001", "v1-id", "OUT-1"), plannedVisit("VI000000002", "v2-id", "OUT-2")));

        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(), agent)).getStatusCode());
    }

    @Test
    void startIsNotFoundWhileTheFeatureIsOff() {
        ReflectionTestUtils.setField(service, "enabled", false);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(), agent));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
        verify(tripRepository, never()).save(any());
    }

    @Test
    void startRejectsASecondActiveTrip() {
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.of(new Trip()));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(), agent));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void startNeedsAPlannedVisit() {
        Visit done = plannedVisit("VI000000003", "v3-id", "OUT-3");
        done.setStatus(VisitStatus.COMPLETED);
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        when(visitRepository.findByUserIdAndVisitDayOrderByCreatedAtAsc("U1", TODAY)).thenReturn(List.of(done));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(), agent));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
    }

    @Test
    void startRejectsAPoorGpsFixBeforeLookingAtVisits() {
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.start(startRequest(500.0), agent));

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
    void aStationaryPhoneForAnHourAddsNoDistance() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(3600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // one fix a minute for an hour, wobbling up to about 16 m around the same spot, accuracy 10 m
        List<TripPointRequest> fixes = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            double lat = 26.85 + ((i % 3) - 1) * 0.00007;
            double lng = 80.95 + ((i % 4) - 2) * 0.00007;
            fixes.add(point(lat, lng, 10.0, now.minusSeconds(3600 - (i + 1) * 60L), "s" + i));
        }

        TrackResponse response = service.addPoints("TR000000001",
                trackRequest(fixes.toArray(new TripPointRequest[0])), agent);

        assertEquals(60, response.getAccepted());
        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
    }

    @Test
    void aSlowWalkerWithTenMetreStepsStillGetsMostOfTheWalkCounted() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(3600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // 20 fixes, each 10 m further east than the last: a 200 m walk
        List<TripPointRequest> fixes = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            fixes.add(point(26.85, metresEast(26.85, 80.95, 10.0 * i), 5.0, now.minusSeconds(3600 - i * 60L), "w" + i));
        }

        service.addPoints("TR000000001", trackRequest(fixes.toArray(new TripPointRequest[0])), agent);

        // Steps count in 30 m jumps from the last counted point, so the last stretch under 30 m waits for the next jump.
        // The total is the walk less at most one 30 m step.
        assertTrue(trip.getActualDistanceMeters() >= 170 && trip.getActualDistanceMeters() <= 200,
                "expected about 200 m, counted " + trip.getActualDistanceMeters());
    }

    @Test
    void aFiveKilometreWalkCountsAboutFiveKilometres() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(6000));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // 100 fixes, each 50 m further east, one a minute: 5 km in all
        List<TripPointRequest> fixes = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            fixes.add(point(26.85, metresEast(26.85, 80.95, 50.0 * i), 5.0, now.minusSeconds(6000 - i * 60L), "k" + i));
        }

        service.addPoints("TR000000001", trackRequest(fixes.toArray(new TripPointRequest[0])), agent);

        assertEquals(5000, trip.getActualDistanceMeters(), 5.0);
    }

    @Test
    void aBatchSentTwiceIsNotCountedTwice() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        stubNextStopVisit(VisitStatus.PLANNED);
        TrackPointsRequest batch = trackRequest(
                point(26.85, metresEast(26.85, 80.95, 100.0), 5.0, now.minusSeconds(60), "retry-1"));

        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        service.addPoints("TR000000001", batch, agent);
        double afterFirstSend = trip.getActualDistanceMeters();
        assertTrue(afterFirstSend > 90, "first send should count about 100 m, counted " + afterFirstSend);

        // the phone did not get the reply and sends the same batch again: the server already has the point
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection()))
                .thenReturn(List.of(TripPoint.builder().clientPointId("retry-1").build()));
        TrackResponse second = service.addPoints("TR000000001", batch, agent);

        assertEquals(afterFirstSend, trip.getActualDistanceMeters(), 1e-9);
        assertEquals(1, second.getDuplicates());
        assertEquals(0, second.getAccepted());
    }

    @Test
    void aFixThatAddsNoDistanceLeavesTheCountedPointAlone() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);
        GeoJsonPoint countedBefore = trip.getLastLocation();
        Instant countedAtBefore = trip.getLastPointAt();

        // 12 m from the counted point: too small a step to count, but it is the newest position
        service.addPoints("TR000000001", trackRequest(
                point(26.85, metresEast(26.85, 80.95, 12.0), 5.0, now.minusSeconds(60), "small")), agent);

        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
        assertEquals(countedBefore, trip.getLastLocation());
        assertEquals(countedAtBefore, trip.getLastPointAt());
        assertEquals(10.0, trip.getLastAccuracyMeters(), 1e-9);
        assertEquals(metresEast(26.85, 80.95, 12.0), trip.getLatestLocation().getX(), 1e-9);
        ArgumentCaptor<List<TripPoint>> stored = listCaptor();
        verify(tripPointRepository).saveAll(stored.capture());
        assertFalse(stored.getValue().get(0).isUsedForDistance());
    }

    @Test
    void theStepMustBeBiggerThanTheCombinedGpsNoise() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        trip.setLastAccuracyMeters(40.0);
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // counted point has 40 m accuracy, new fixes have 10 m: the step must be at least 50 m
        TrackResponse response = service.addPoints("TR000000001", trackRequest(
                point(26.85, metresEast(26.85, 80.95, 45.0), 10.0, now.minusSeconds(120), "a"),
                point(26.85, metresEast(26.85, 80.95, 55.0), 10.0, now.minusSeconds(60), "b")), agent);

        assertEquals(2, response.getAccepted());
        assertEquals(55, trip.getActualDistanceMeters(), 1.0);
        ArgumentCaptor<List<TripPoint>> stored = listCaptor();
        verify(tripPointRepository).saveAll(stored.capture());
        assertFalse(stored.getValue().get(0).isUsedForDistance());
        assertTrue(stored.getValue().get(1).isUsedForDistance());
    }

    @Test
    void aFixBetween50And100MetresMovesTheLatestPositionButAddsNoDistance() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // 80 m east, but the fix is only 70 m accurate: fine for the route checks, too noisy for distance
        service.addPoints("TR000000001", trackRequest(
                point(26.85, metresEast(26.85, 80.95, 80.0), 70.0, now.minusSeconds(60), "loose")), agent);

        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
        assertEquals(metresEast(26.85, 80.95, 80.0), trip.getLatestLocation().getX(), 1e-9);
        ArgumentCaptor<List<TripPoint>> stored = listCaptor();
        verify(tripPointRepository).saveAll(stored.capture());
        assertFalse(stored.getValue().get(0).isUsedForDistance());
    }

    @Test
    void theOutletCheckUsesTheNewestFixEvenWhenItAddsNoDistance() {
        Instant now = Instant.now();
        Trip trip = activeTrip(now.minusSeconds(600));
        // the counted point is 110 m west of the outlet (the outlet is at 80.955)
        GeoJsonPoint counted = new GeoJsonPoint(metresEast(26.85, 80.955, -110.0), 26.85);
        trip.setLastLocation(counted);
        trip.setLatestLocation(counted);
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // the new fix is 95 m from the outlet, only 15 m from the counted point
        TrackResponse response = service.addPoints("TR000000001", trackRequest(
                point(26.85, metresEast(26.85, 80.955, -95.0), 5.0, now.minusSeconds(60), "near")), agent);

        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
        assertTrue(response.getNextStop().arrivalReady());
        assertEquals(95, response.getNextStop().distanceMeters(), 2.0);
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
        assertEquals(RouteChange.Type.REROUTE, trip.getRouteHistory().get(0).getType());
        assertEquals(RouteChange.OrderBasis.KEPT, trip.getRouteHistory().get(0).getOrderBasis());
    }

    // ---------------------------------------------------------------------
    // Skip
    // ---------------------------------------------------------------------

    @Test
    void skipCancelsTheVisitAndFindsANewShortestRouteThroughTheOthers() {
        Trip trip = tripWithThreeStops();
        stubTrip(trip);
        stubSave();
        Visit skipped = stubVisitOf("A", VisitStatus.PLANNED);
        stubVisitOf("B", VisitStatus.PLANNED);
        stubVisitOf("C", VisitStatus.PLANNED);
        when(visitService.cancelVisit(eq("VI-A"), any(), eq(agent))).thenAnswer(inv -> {
            skipped.setStatus(VisitStatus.CANCELLED);
            return null;
        });
        // From here outlet C comes before outlet B
        when(routingProvider.distances(anyList())).thenReturn(new double[][]{{0, 900, 100}, {0, 0, 800}, {0, 800, 0}});
        when(routingProvider.route(anyList())).thenReturn(routeResult(900, 200));

        TripResponse response = service.skip("TR000000001", skipRequest("VI-A"), agent);

        assertEquals(List.of("VI-A", "VI-C", "VI-B"), response.getStops().stream().map(TripResponse.Stop::visitId).toList());
        assertEquals(List.of(1, 2, 3), response.getStops().stream().map(TripResponse.Stop::sequence).toList());
        assertEquals("SKIPPED", response.getStops().get(0).status());
        assertEquals("VI-C", response.getNextVisitId());
        assertEquals("VI-C", response.getRoute().legs().get(0).toVisitId());
        RouteChange change = trip.getRouteHistory().get(0);
        assertEquals(RouteChange.Type.SKIP, change.getType());
        assertEquals("VI-A", change.getSkippedVisitId());
        assertEquals("Road is closed", change.getSkipReason());
        ArgumentCaptor<CancelVisitRequest> cancel = ArgumentCaptor.forClass(CancelVisitRequest.class);
        verify(visitService).cancelVisit(eq("VI-A"), cancel.capture(), eq(agent));
        assertTrue(cancel.getValue().getReason().contains("Road is closed"));
    }

    @Test
    void onlyTheNextOutletCanBeSkipped() {
        stubTrip(tripWithThreeStops());
        stubVisitOf("A", VisitStatus.PLANNED);
        stubVisitOf("B", VisitStatus.PLANNED);
        stubVisitOf("C", VisitStatus.PLANNED);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.skip("TR000000001", skipRequest("VI-B"), agent));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(tripRepository, never()).save(any());
        verify(visitService, never()).cancelVisit(any(), any(), any());
    }

    @Test
    void theLastOutletCanBeSkippedWithoutANewRoute() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        stubTrip(trip);
        stubSave();
        stubNextStopVisit(VisitStatus.PLANNED);

        service.skip("TR000000001", skipRequest("VI000000012"), agent);

        verify(routingProvider, never()).route(anyList());
        verify(visitService).cancelVisit(eq("VI000000012"), any(), eq(agent));
        assertNull(trip.getRouteHistory().get(0).getOrderBasis());
    }

    @Test
    void aSkipSentTwiceIsDoneOnce() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        trip.getStops().get(0).setSkippedAt(Instant.now());
        stubTrip(trip);
        stubNextStopVisit(VisitStatus.CANCELLED);

        TripResponse response = service.skip("TR000000001", skipRequest("VI000000012"), agent);

        assertEquals("SKIPPED", response.getStops().get(0).status());
        verify(tripRepository, never()).save(any());
        verify(visitService, never()).cancelVisit(any(), any(), any());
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
    void aFinalLocationShortOfTheStepRuleAddsNothing() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        stubTrip(trip);
        stubSave();
        stubNextStopVisit(VisitStatus.PLANNED);

        // 20 m from the counted point, under the 30 m rule
        service.end("TR000000001", EndTripRequest.builder()
                .location(GeoPointDto.builder().latitude(26.85).longitude(metresEast(26.85, 80.95, 20.0))
                        .accuracyMeters(5.0).build())
                .build(), agent);

        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
    }

    @Test
    void aFinalStepOfThirtyMetresOrMoreWithAGoodFixIsAdded() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        stubTrip(trip);
        stubSave();
        stubNextStopVisit(VisitStatus.PLANNED);

        service.end("TR000000001", EndTripRequest.builder()
                .location(GeoPointDto.builder().latitude(26.85).longitude(metresEast(26.85, 80.95, 40.0))
                        .accuracyMeters(5.0).build())
                .build(), agent);

        assertEquals(40, trip.getActualDistanceMeters(), 0.5);
    }

    @Test
    void aFinalFixWorseThan50MetresIsNotAddedToDistance() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        stubTrip(trip);
        stubSave();
        stubNextStopVisit(VisitStatus.PLANNED);

        service.end("TR000000001", EndTripRequest.builder()
                .location(GeoPointDto.builder().latitude(26.85).longitude(metresEast(26.85, 80.95, 40.0))
                        .accuracyMeters(60.0).build())
                .build(), agent);

        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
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
    void aGpsJumpAfterALongStopIsRejected() {
        Instant start = Instant.now().minusSeconds(7200);
        Trip trip = activeTrip(start);
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // an hour on one spot, then one fix 3 km away, then back on the spot
        List<TripPointRequest> fixes = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            fixes.add(point(26.85, 80.95, 10.0, start.plusSeconds(i * 60L), "still" + i));
        }
        fixes.add(point(26.85, metresEast(26.85, 80.95, 3000), 20.0, start.plusSeconds(61 * 60L), "jump"));
        fixes.add(point(26.85, 80.95, 10.0, start.plusSeconds(62 * 60L), "back1"));
        fixes.add(point(26.85, 80.95, 10.0, start.plusSeconds(63 * 60L), "back2"));

        TrackResponse response = service.addPoints("TR000000001",
                trackRequest(fixes.toArray(new TripPointRequest[0])), agent);

        assertEquals(1, response.getRejected());
        assertEquals(62, response.getAccepted());
        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
    }

    @Test
    void aRideAfterALongStopIsCounted() {
        Instant start = Instant.now().minusSeconds(7200);
        Trip trip = activeTrip(start);
        stubTrip(trip);
        stubSave();
        when(tripPointRepository.findReceivedClientPointIds(eq("TR000000001"), anyCollection())).thenReturn(List.of());
        stubNextStopVisit(VisitStatus.PLANNED);

        // an hour on one spot, then ten minutes at 30 km/h (500 m a minute)
        List<TripPointRequest> fixes = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            fixes.add(point(26.85, 80.95, 10.0, start.plusSeconds(i * 60L), "still" + i));
        }
        for (int i = 1; i <= 10; i++) {
            fixes.add(point(26.85, metresEast(26.85, 80.95, 500.0 * i), 10.0, start.plusSeconds((60 + i) * 60L), "ride" + i));
        }

        TrackResponse response = service.addPoints("TR000000001",
                trackRequest(fixes.toArray(new TripPointRequest[0])), agent);

        assertEquals(0, response.getRejected());
        assertEquals(5000, trip.getActualDistanceMeters(), 5.0);
    }

    @Test
    void aFinalLocationThatJumpsAfterALongStopAddsNothing() {
        Trip trip = activeTrip(Instant.now().minusSeconds(3600));
        trip.setLatestPointAt(Instant.now().minusSeconds(30));
        stubTrip(trip);
        stubSave();
        stubNextStopVisit(VisitStatus.PLANNED);

        service.end("TR000000001", EndTripRequest.builder()
                .location(GeoPointDto.builder().latitude(26.85).longitude(metresEast(26.85, 80.95, 3000))
                        .accuracyMeters(5.0).build())
                .build(), agent);

        assertEquals(0, trip.getActualDistanceMeters(), 1e-9);
    }

    @Test
    void nightlyJobEndsAnOlderTripWithoutALatestPointAtItsLastPoint() {
        Instant lastPointAt = Instant.now().minusSeconds(40_000);
        Trip trip = activeTrip(Instant.now().minusSeconds(80_000));
        trip.setLatestLocation(null);
        trip.setLatestPointAt(null);
        trip.setLastPointAt(lastPointAt);
        when(tripRepository.findByStatusAndVisitDayLessThan(eq(TripStatus.ACTIVE), any())).thenReturn(List.of(trip));

        assertEquals(1, service.closeStaleTrips());
        assertEquals(TripStatus.AUTO_CLOSED, trip.getStatus());
        assertEquals(lastPointAt, trip.getEndedAt());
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
                .lastAccuracyMeters(10.0)
                .lastPointAt(startedAt)
                .latestLocation(new GeoJsonPoint(80.95, 26.85))
                .latestPointAt(startedAt)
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

    private Trip savedTrip() {
        ArgumentCaptor<Trip> saved = ArgumentCaptor.forClass(Trip.class);
        verify(tripRepository).save(saved.capture());
        return saved.getValue();
    }

    private Trip tripWithThreeStops() {
        Trip trip = activeTrip(Instant.now().minusSeconds(600));
        List<TripStop> stops = new ArrayList<>();
        for (String name : List.of("A", "B", "C")) {
            stops.add(TripStop.builder().sequence(stops.size() + 1).visitId("VI-" + name).visitMongoId(name + "-id")
                    .outletCode("OUT-" + name).outletName(name).location(new GeoJsonPoint(80.955, 26.85)).build());
        }
        trip.setStops(stops);
        return trip;
    }

    private Visit stubVisitOf(String name, VisitStatus status) {
        Visit visit = Visit.builder().id(name + "-id").visitId("VI-" + name).status(status).build();
        when(visitRepository.findById(name + "-id")).thenReturn(Optional.of(visit));
        return visit;
    }

    private SkipStopRequest skipRequest(String visitId) {
        return SkipStopRequest.builder().visitId(visitId).reason("Road is closed")
                .location(GeoPointDto.builder().latitude(26.84).longitude(80.94).accuracyMeters(10.0).build())
                .build();
    }

    private StartTripRequest startRequest() {
        return startRequest(10.0);
    }

    private StartTripRequest startRequest(Double accuracy) {
        return StartTripRequest.builder()
                .origin(GeoPointDto.builder().latitude(26.84).longitude(80.94).accuracyMeters(accuracy).build())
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

    private static final double EARTH_RADIUS_M = 6_371_000.0;

    /** The longitude that lies the given metres east of (lat, lng), along the same latitude. */
    private static double metresEast(double lat, double lng, double metres) {
        double metresPerDegree = Math.PI * EARTH_RADIUS_M / 180.0 * Math.cos(Math.toRadians(lat));
        return lng + metres / metresPerDegree;
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<List<TripPoint>> listCaptor() {
        return ArgumentCaptor.forClass(List.class);
    }
}
