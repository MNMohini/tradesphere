package com.bnagritech.tradesphere.trip.service;

import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.trip.model.Trip;
import com.bnagritech.tradesphere.trip.model.TripStatus;
import com.bnagritech.tradesphere.trip.model.TripStop;
import com.bnagritech.tradesphere.trip.repository.TripRepository;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TripOrderGuardTest {

    @Mock private TripRepository tripRepository;
    @Mock private VisitRepository visitRepository;

    @InjectMocks private TripOrderGuard guard;

    @BeforeEach
    void enableFeature() {
        ReflectionTestUtils.setField(guard, "enabled", true);
    }

    @Test
    void aLaterOutletIsRefusedWhileAnEarlierOneIsWaiting() {
        stubTrip();
        stubFirstVisit(VisitStatus.PLANNED);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> guard.requireNextStop(visit("v2-id")));

        assertEquals(400, e.getStatusCode().value());
        assertTrue(e.getReason().contains("Alpha"));
    }

    @Test
    void theNextOutletIsAllowed() {
        stubTrip();
        assertDoesNotThrow(() -> guard.requireNextStop(visit("v1-id")));
    }

    @Test
    void aLaterOutletIsAllowedOnceTheEarlierOneIsDoneOrSkipped() {
        stubTrip();
        stubFirstVisit(VisitStatus.COMPLETED);
        assertDoesNotThrow(() -> guard.requireNextStop(visit("v2-id")));
        stubFirstVisit(VisitStatus.CANCELLED);
        assertDoesNotThrow(() -> guard.requireNextStop(visit("v2-id")));
    }

    @Test
    void aVisitThatIsNotOnTheTripIsNotAffected() {
        stubTrip();
        assertDoesNotThrow(() -> guard.requireNextStop(visit("other-id")));
    }

    @Test
    void nothingIsCheckedWithoutATripOrWhileTheFeatureIsOff() {
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.empty());
        assertDoesNotThrow(() -> guard.requireNextStop(visit("v2-id")));

        ReflectionTestUtils.setField(guard, "enabled", false);
        assertDoesNotThrow(() -> guard.requireNextStop(visit("v2-id")));
        verifyNoInteractions(visitRepository);
    }

    private void stubTrip() {
        when(tripRepository.findFirstByUserIdAndStatus("U1", TripStatus.ACTIVE)).thenReturn(Optional.of(Trip.builder()
                .stops(List.of(
                        TripStop.builder().visitMongoId("v1-id").outletName("Alpha").build(),
                        TripStop.builder().visitMongoId("v2-id").outletName("Beta").build()))
                .build()));
    }

    private void stubFirstVisit(VisitStatus status) {
        when(visitRepository.findById("v1-id")).thenReturn(Optional.of(Visit.builder().id("v1-id").status(status).build()));
    }

    private static Visit visit(String id) {
        return Visit.builder().id(id).userId("U1").status(VisitStatus.PLANNED).build();
    }
}
