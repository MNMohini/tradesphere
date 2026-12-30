package com.bnagritech.tradesphere.outlet.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.order.repository.OrderRepository;
import com.bnagritech.tradesphere.outlet.dto.CreateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.OutletAddressDto;
import com.bnagritech.tradesphere.outlet.dto.OutletLocationDto;
import com.bnagritech.tradesphere.outlet.dto.OutletResponse;
import com.bnagritech.tradesphere.outlet.dto.UpdateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.UpdateOutletStatusRequest;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.model.OutletStatusHistory;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.model.VisitOutlet;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
class OutletServiceImplTest {

    @Mock
    private OutletRepository outletRepository;

    @Mock
    private BeatRepository beatRepository;

    @Mock
    private VisitRepository visitRepository;

    @Mock
    private DistributorRepository distributorRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private SequenceGenerator sequenceGenerator;

    @InjectMocks
    private OutletServiceImpl outletService;

    @Test
    void deletingAnOutletRemovesItsIdAndCodeFromEveryBeatThatListsIt() {
        Outlet outlet = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        Beat beat = Beat.builder().beatId("BEAT-7")
                .outletCodes(new ArrayList<>(List.of("id-1", "OUT-000002", "OUT-000001")))
                .build();
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(outlet));
        when(beatRepository.findByOutletCodesIn(List.of("id-1", "OUT-000001"))).thenReturn(List.of(beat));

        outletService.deleteOutlet("OUT-000001", ADMIN);

        verify(outletRepository).delete(outlet);
        assertEquals(List.of("OUT-000002"), beat.getOutletCodes());
        verify(beatRepository).saveAll(List.of(beat));
    }

    @Test
    void deletingAnOutletNotInAnyBeatLeavesBeatsAlone() {
        Outlet outlet = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(outlet));
        when(beatRepository.findByOutletCodesIn(List.of("id-1", "OUT-000001"))).thenReturn(List.of());

        outletService.deleteOutlet("OUT-000001", ADMIN);

        verify(outletRepository).delete(outlet);
        verify(beatRepository, never()).saveAll(any());
    }

    private static VisitOutlet visitEntry(String outletCode, VisitStatus status) {
        return VisitOutlet.builder().outletCode(outletCode).status(status).build();
    }

    @Test
    void deletingAnOutletRemovesItFromPlannedVisitsAndDeletesVisitsLeftEmpty() {
        Outlet outlet = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        Visit withOtherOutlet = Visit.builder().id("v-1").visitId("VI000000001").status(VisitStatus.PLANNED)
                .outletCodes(new ArrayList<>(List.of("OUT-000001", "OUT-000002")))
                .outletVisits(new ArrayList<>(List.of(
                        visitEntry("OUT-000001", VisitStatus.PLANNED),
                        visitEntry("OUT-000002", VisitStatus.PLANNED))))
                .build();
        Visit onlyThisOutlet = Visit.builder().id("v-2").visitId("VI000000002").status(VisitStatus.PLANNED)
                .outletCodes(new ArrayList<>(List.of("OUT-000001")))
                .outletVisits(new ArrayList<>(List.of(visitEntry("OUT-000001", VisitStatus.PLANNED))))
                .build();
        Visit completed = Visit.builder().id("v-3").visitId("VI000000003").status(VisitStatus.COMPLETED)
                .outletCodes(new ArrayList<>(List.of("OUT-000001")))
                .outletVisits(new ArrayList<>(List.of(visitEntry("OUT-000001", VisitStatus.COMPLETED))))
                .build();
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(outlet));
        when(visitRepository.findByOutletCodesIn(List.of("id-1", "OUT-000001")))
                .thenReturn(List.of(withOtherOutlet, onlyThisOutlet, completed));
        when(orderRepository.existsByVisitId("VI000000002")).thenReturn(false);

        outletService.deleteOutlet("OUT-000001", ADMIN);

        assertEquals(List.of("OUT-000002"), withOtherOutlet.getOutletCodes());
        assertEquals(List.of("OUT-000002"), withOtherOutlet.getOutletVisits().stream()
                .map(VisitOutlet::getOutletCode).toList());
        assertEquals(VisitStatus.PLANNED, withOtherOutlet.getStatus());
        verify(visitRepository).saveAll(List.of(withOtherOutlet));
        verify(visitRepository).deleteAll(List.of(onlyThisOutlet));
        // A completed visit is history and is left as it was
        assertEquals(List.of("OUT-000001"), completed.getOutletCodes());
        assertEquals(VisitStatus.COMPLETED, completed.getOutletVisits().get(0).getStatus());
        verify(outletRepository).delete(outlet);
    }

    @Test
    void plannedVisitThatAlreadyHasOrdersIsCancelledInsteadOfDeleted() {
        Outlet outlet = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        Visit visit = Visit.builder().id("v-4").visitId("VI000000004").status(VisitStatus.PLANNED)
                .outletCodes(new ArrayList<>(List.of("OUT-000001")))
                .outletVisits(new ArrayList<>(List.of(visitEntry("OUT-000001", VisitStatus.PLANNED))))
                .build();
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(outlet));
        when(visitRepository.findByOutletCodesIn(List.of("id-1", "OUT-000001"))).thenReturn(List.of(visit));
        when(orderRepository.existsByVisitId("VI000000004")).thenReturn(true);

        outletService.deleteOutlet("OUT-000001", ADMIN);

        assertEquals(VisitStatus.CANCELLED, visit.getStatus());
        assertEquals("Outlet was deleted", visit.getCancellationReason());
        assertEquals(List.of(), visit.getOutletCodes());
        verify(visitRepository).saveAll(List.of(visit));
        verify(visitRepository, never()).deleteAll(any());
    }

    @Test
    void deletingAnOutletRemovesItFromDistributorsThatServeIt() {
        Outlet outlet = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        Distributor distributor = Distributor.builder().distributorId("DIST-1")
                .associatedOutlets(new ArrayList<>(List.of("OUT-000001", "OUT-000002")))
                .build();
        when(outletRepository.findByOutletCode("OUT-000001")).thenReturn(Optional.of(outlet));
        when(distributorRepository.findByAssociatedOutletsIn(List.of("id-1", "OUT-000001")))
                .thenReturn(List.of(distributor));

        outletService.deleteOutlet("OUT-000001", ADMIN);

        assertEquals(List.of("OUT-000002"), distributor.getAssociatedOutlets());
        assertNotNull(distributor.getUpdatedAt());
        assertEquals(ADMIN.getUsername(), distributor.getUpdatedBy());
        verify(distributorRepository).saveAll(List.of(distributor));
    }

    // Startup sweep: removes links left behind by outlets deleted before the delete cleaned them up

    @Test
    void startupSweepRemovesLinksToOutletsThatNoLongerExist() {
        Visit visit = Visit.builder().id("v-5").visitId("VI000000005").status(VisitStatus.PLANNED)
                .outletCodes(new ArrayList<>(List.of("OUT-000001", "OUT-000002")))
                .outletVisits(new ArrayList<>(List.of(
                        visitEntry("OUT-000001", VisitStatus.PLANNED),
                        visitEntry("OUT-000002", VisitStatus.PLANNED))))
                .build();
        Distributor distributor = Distributor.builder().distributorId("DIST-2")
                .associatedOutlets(new ArrayList<>(List.of("OUT-000001", "OUT-000002")))
                .build();
        when(visitRepository.findByStatusIn(anyCollection())).thenReturn(List.of(visit));
        when(distributorRepository.findAll()).thenReturn(List.of(distributor));
        // Only OUT-000002 still exists
        when(outletRepository.findByIdInOrOutletCodeIn(anyCollection(), anyCollection()))
                .thenReturn(List.of(Outlet.builder().outletCode("OUT-000002").build()));
        when(visitRepository.findByOutletCodesIn(anyCollection())).thenReturn(List.of(visit));
        when(distributorRepository.findByAssociatedOutletsIn(anyCollection())).thenReturn(List.of(distributor));

        outletService.removeLinksToDeletedOutlets();

        assertEquals(List.of("OUT-000002"), visit.getOutletCodes());
        assertEquals(List.of("OUT-000002"), distributor.getAssociatedOutlets());
        verify(visitRepository).saveAll(List.of(visit));
        verify(distributorRepository).saveAll(List.of(distributor));
    }

    @Test
    void startupSweepLeavesLinksAloneWhenEveryOutletStillExists() {
        Visit visit = Visit.builder().id("v-6").visitId("VI000000006").status(VisitStatus.PLANNED)
                .outletCodes(new ArrayList<>(List.of("OUT-000001")))
                .outletVisits(new ArrayList<>(List.of(visitEntry("OUT-000001", VisitStatus.PLANNED))))
                .build();
        when(visitRepository.findByStatusIn(anyCollection())).thenReturn(List.of(visit));
        when(distributorRepository.findAll()).thenReturn(List.of());
        when(outletRepository.findByIdInOrOutletCodeIn(anyCollection(), anyCollection()))
                .thenReturn(List.of(Outlet.builder().outletCode("OUT-000001").build()));

        outletService.removeLinksToDeletedOutlets();

        assertEquals(List.of("OUT-000001"), visit.getOutletCodes());
        verify(visitRepository, never()).saveAll(any());
        verify(distributorRepository, never()).saveAll(any());
    }

    @Test
    void startupSweepFailureIsLoggedAndDoesNotStopStartup() {
        when(visitRepository.findByStatusIn(anyCollection())).thenThrow(new RuntimeException("database unavailable"));

        assertDoesNotThrow(() -> outletService.removeLinksToDeletedOutlets());
        verify(visitRepository, never()).saveAll(any());
    }

    @Test
    void releaseAllOutletsOfBeatClearsEveryOutletPointingAtIt() {
        Outlet listed = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-7").build();
        Outlet notListed = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-7").build();
        when(outletRepository.findByBeatId("BEAT-7")).thenReturn(List.of(listed, notListed));

        outletService.releaseAllOutletsOfBeat("BEAT-7");

        assertNull(listed.getBeatId());
        assertNull(notListed.getBeatId());
        verify(outletRepository).saveAll(List.of(listed, notListed));
    }

    @Test
    void beatLinkSweepClearsOutletsWhoseBeatNoLongerExists() {
        Outlet orphaned = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-GONE").build();
        Outlet valid = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-7").build();
        when(beatRepository.findAll()).thenReturn(List.of(Beat.builder().beatId("BEAT-7").build()));
        when(outletRepository.findByBeatIdNotNull()).thenReturn(List.of(orphaned, valid));

        outletService.removeBeatLinksToDeletedBeats();

        assertNull(orphaned.getBeatId());
        assertEquals("BEAT-7", valid.getBeatId());
        verify(outletRepository).saveAll(List.of(orphaned));
    }

    @Test
    void beatLinkSweepLeavesLinksAloneWhenEveryBeatStillExists() {
        Outlet valid = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-7").build();
        when(beatRepository.findAll()).thenReturn(List.of(Beat.builder().beatId("BEAT-7").build()));
        when(outletRepository.findByBeatIdNotNull()).thenReturn(List.of(valid));

        outletService.removeBeatLinksToDeletedBeats();

        assertEquals("BEAT-7", valid.getBeatId());
        verify(outletRepository, never()).saveAll(any());
    }

    @Test
    void beatLinkSweepFailureIsLoggedAndDoesNotStopStartup() {
        when(beatRepository.findAll()).thenThrow(new RuntimeException("database unavailable"));

        assertDoesNotThrow(() -> outletService.removeBeatLinksToDeletedBeats());
        verify(outletRepository, never()).saveAll(any());
    }

    // Creating an outlet: whether it waits for approval is the app.outlet.require-approval switch

    @Test
    void newOutletIsActiveAtOnceWhenApprovalIsSwitchedOff() {
        ReflectionTestUtils.setField(outletService, "requireApproval", false);
        when(outletRepository.save(any(Outlet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OutletResponse response = outletService.createOutlet(newOutletRequest(), CREATOR);

        assertEquals(OutletStatus.ACTIVE, response.getStatus());
    }

    @Test
    void newOutletWaitsForApprovalWhileTheSwitchIsOn() {
        ReflectionTestUtils.setField(outletService, "requireApproval", true);
        when(outletRepository.save(any(Outlet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OutletResponse response = outletService.createOutlet(newOutletRequest(), CREATOR);

        assertEquals(OutletStatus.PENDING_APPROVAL, response.getStatus());
    }

    private static CreateOutletRequest newOutletRequest() {
        return CreateOutletRequest.builder()
                .name("Sharma General Store")
                .phoneNumber("9999999999")
                .address(OutletAddressDto.builder().address("Main Road").city("Lucknow").state("Uttar Pradesh").build())
                .location(OutletLocationDto.builder().latitude(26.85).longitude(80.95).accuracyMeters(8.0).build())
                .ignoreDuplicateWarning(true)
                .build();
    }

    @Test
    void assignOutletsToBeatSetsBeatIdOnOutletsNotAlreadyInThatBeat() {
        Outlet notLinked = Outlet.builder().id("id-1").outletCode("OUT-000001").build();
        Outlet linkedElsewhere = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-OLD").build();
        Outlet alreadyInBeat = Outlet.builder().id("id-3").outletCode("OUT-000003").beatId("BEAT-9").build();
        when(outletRepository.findByIdInOrOutletCodeIn(
                List.of("id-1", "OUT-000002", "id-3"), List.of("id-1", "OUT-000002", "id-3")))
                .thenReturn(List.of(notLinked, linkedElsewhere, alreadyInBeat));

        outletService.assignOutletsToBeat("BEAT-9", List.of("id-1", "OUT-000002", "id-3"));

        assertEquals("BEAT-9", notLinked.getBeatId());
        assertEquals("BEAT-9", linkedElsewhere.getBeatId());
        assertEquals("BEAT-9", alreadyInBeat.getBeatId());
        verify(outletRepository).saveAll(List.of(notLinked, linkedElsewhere));
    }

    @Test
    void releaseOutletsFromBeatClearsOnlyOutletsStillPointingAtThatBeat() {
        Outlet stillInBeat = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-7").build();
        Outlet movedToOtherBeat = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-9").build();
        when(outletRepository.findByIdInOrOutletCodeIn(List.of("id-1", "id-2"), List.of("id-1", "id-2")))
                .thenReturn(List.of(stillInBeat, movedToOtherBeat));

        outletService.releaseOutletsFromBeat("BEAT-7", List.of("id-1", "id-2"));

        assertNull(stillInBeat.getBeatId());
        assertEquals("BEAT-9", movedToOtherBeat.getBeatId());
        verify(outletRepository).saveAll(List.of(stillInBeat));
    }

    @Test
    void findOutletsInOtherBeatsReportsOutletsOwnedByAnotherBeatByBeatIdOrByThatBeatsList() {
        Outlet inOtherBeat = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-OLD").build();
        Outlet inThisBeat = Outlet.builder().id("id-2").outletCode("OUT-000002").beatId("BEAT-7").build();
        Outlet listedElsewhere = Outlet.builder().id("id-3").outletCode("OUT-000003").build();
        when(outletRepository.findByIdInOrOutletCodeIn(List.of("id-1", "id-2", "id-3"), List.of("id-1", "id-2", "id-3")))
                .thenReturn(List.of(inOtherBeat, inThisBeat, listedElsewhere));
        Beat thisBeat = Beat.builder().beatId("BEAT-7").outletCodes(new ArrayList<>(List.of("id-2"))).build();
        Beat otherBeat = Beat.builder().beatId("BEAT-3").outletCodes(new ArrayList<>(List.of("id-3"))).build();
        when(beatRepository.findByOutletCodesIn(anyCollection())).thenReturn(List.of(thisBeat, otherBeat));
        when(beatRepository.findByBeatIdIn(anyCollection()))
                .thenReturn(List.of(Beat.builder().beatId("BEAT-OLD").build()));

        Map<String, String> taken = outletService.findOutletsInOtherBeats("BEAT-7", List.of("id-1", "id-2", "id-3"));

        assertEquals(Map.of("OUT-000001", "BEAT-OLD", "OUT-000003", "BEAT-3"), taken);
    }

    @Test
    void findOutletsInOtherBeatsIgnoresABeatIdLeftOverFromADeletedBeat() {
        Outlet orphaned = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-GONE").build();
        when(outletRepository.findByIdInOrOutletCodeIn(List.of("id-1"), List.of("id-1"))).thenReturn(List.of(orphaned));
        when(beatRepository.findByBeatIdIn(anyCollection())).thenReturn(List.of());

        // BEAT-GONE was deleted and never cleared the outlet, so the outlet is free to join another beat
        assertEquals(Map.of(), outletService.findOutletsInOtherBeats("BEAT-9", List.of("id-1")));
    }

    @Test
    void updateOutletRefusesToMoveAnOutletThatIsAlreadyInAnotherBeat() {
        Outlet outlet = Outlet.builder().id("id-1").outletCode("OUT-000001").beatId("BEAT-OLD")
                .status(OutletStatus.ACTIVE).build();
        when(outletRepository.findById("id-1")).thenReturn(Optional.of(outlet));
        when(outletRepository.findByIdInOrOutletCodeIn(List.of("id-1"), List.of("id-1"))).thenReturn(List.of(outlet));
        when(beatRepository.findByBeatIdIn(anyCollection()))
                .thenReturn(List.of(Beat.builder().beatId("BEAT-OLD").build()));
        UpdateOutletRequest request = UpdateOutletRequest.builder().beatId("BEAT-9").build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> outletService.updateOutlet("id-1", request, ADMIN));

        assertEquals(409, ex.getStatusCode().value());
        assertEquals("BEAT-OLD", outlet.getBeatId());
        verify(outletRepository, never()).save(any());
    }

    @Test
    void emptyOutletListDoesNotTouchOutletsAtAll() {
        outletService.assignOutletsToBeat("BEAT-7", List.of());
        outletService.releaseOutletsFromBeat("BEAT-7", null);
        outletService.assignOutletsToBeat(null, List.of("id-1"));

        verifyNoInteractions(outletRepository);
        verify(outletRepository, never()).saveAll(any());
    }

    // =====================================================================
    // updateOutletStatus: only an admin changes status; admin can move a BLOCKED outlet
    // =====================================================================

    private static final User ADMIN = User.builder().id("admin-1").userName("admin").role(UserRole.ADMIN).build();
    private static final User AREA_MANAGER = User.builder().id("manager-1").userName("manager").role(UserRole.AREA_MANAGER).build();
    private static final User CREATOR = User.builder().id("creator-1").userName("creator").role(UserRole.PROMOTER).build();

    private static Outlet outletIn(OutletStatus status) {
        return Outlet.builder()
                .id("outlet-1")
                .outletCode("OUT-000001")
                .name("Sharma Store")
                .status(status)
                .statusReason("Earlier reason")
                .createdBy("creator-1")
                .userPath(new ArrayList<>(List.of("manager-1")))
                .build();
    }

    private static UpdateOutletStatusRequest change(OutletStatus to, String remarks) {
        return UpdateOutletStatusRequest.builder().status(to).remarks(remarks).build();
    }

    private void stubFind(Outlet outlet) {
        when(outletRepository.findById("outlet-1")).thenReturn(Optional.of(outlet));
    }

    private void stubFindAndSave(Outlet outlet) {
        stubFind(outlet);
        when(outletRepository.save(any(Outlet.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static void assertLastHistory(Outlet outlet, OutletStatus from, OutletStatus to, String by) {
        OutletStatusHistory last = outlet.getStatusHistory().get(outlet.getStatusHistory().size() - 1);
        assertEquals(from, last.getFromStatus());
        assertEquals(to, last.getToStatus());
        assertEquals(by, last.getUpdatedBy());
    }

    @Test
    void adminCanUnblockBlockedOutletToActive() {
        Outlet outlet = outletIn(OutletStatus.BLOCKED);
        stubFindAndSave(outlet);

        outletService.updateOutletStatus("outlet-1", change(OutletStatus.ACTIVE, null), ADMIN);

        assertEquals(OutletStatus.ACTIVE, outlet.getStatus());
        assertNull(outlet.getStatusReason());
        assertLastHistory(outlet, OutletStatus.BLOCKED, OutletStatus.ACTIVE, "admin-1");
    }

    @Test
    void adminCanDeactivateBlockedOutletWhenReasonIsGiven() {
        Outlet outlet = outletIn(OutletStatus.BLOCKED);
        stubFindAndSave(outlet);

        outletService.updateOutletStatus("outlet-1", change(OutletStatus.INACTIVE, "Shop closed"), ADMIN);

        assertEquals(OutletStatus.INACTIVE, outlet.getStatus());
        assertEquals("Shop closed", outlet.getStatusReason());
        assertLastHistory(outlet, OutletStatus.BLOCKED, OutletStatus.INACTIVE, "admin-1");
    }

    @Test
    void deactivatingBlockedOutletWithoutReasonIsRejected() {
        Outlet outlet = outletIn(OutletStatus.BLOCKED);
        stubFind(outlet);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> outletService.updateOutletStatus("outlet-1", change(OutletStatus.INACTIVE, null), ADMIN));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertTrue(error.getReason().contains("remarks"), error.getReason());
        assertEquals(OutletStatus.BLOCKED, outlet.getStatus());
        verify(outletRepository, never()).save(any(Outlet.class));
    }

    @Test
    void adminCanSendBlockedOutletBackForApproval() {
        Outlet outlet = outletIn(OutletStatus.BLOCKED);
        stubFindAndSave(outlet);

        outletService.updateOutletStatus("outlet-1", change(OutletStatus.PENDING_APPROVAL, null), ADMIN);

        assertEquals(OutletStatus.PENDING_APPROVAL, outlet.getStatus());
        assertNull(outlet.getStatusReason());
        assertLastHistory(outlet, OutletStatus.BLOCKED, OutletStatus.PENDING_APPROVAL, "admin-1");
    }

    @Test
    void managerAndCreatorCannotChangeStatusOfBlockedOutlet() {
        ResponseStatusException managerError = assertThrows(ResponseStatusException.class,
                () -> outletService.updateOutletStatus("outlet-1", change(OutletStatus.ACTIVE, null), AREA_MANAGER));
        ResponseStatusException creatorError = assertThrows(ResponseStatusException.class,
                () -> outletService.updateOutletStatus("outlet-1", change(OutletStatus.PENDING_APPROVAL, null), CREATOR));

        assertEquals(HttpStatus.FORBIDDEN, managerError.getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN, creatorError.getStatusCode());
        verifyNoInteractions(outletRepository);
    }

    @Test
    void adminCanApprovePendingOutlet() {
        Outlet outlet = outletIn(OutletStatus.PENDING_APPROVAL);
        stubFindAndSave(outlet);

        outletService.updateOutletStatus("outlet-1", change(OutletStatus.ACTIVE, null), ADMIN);

        assertEquals(OutletStatus.ACTIVE, outlet.getStatus());
        assertLastHistory(outlet, OutletStatus.PENDING_APPROVAL, OutletStatus.ACTIVE, "admin-1");
    }

    @Test
    void adminCanDeactivateAndReactivateActiveOutlet() {
        Outlet outlet = outletIn(OutletStatus.ACTIVE);
        stubFindAndSave(outlet);

        outletService.updateOutletStatus("outlet-1", change(OutletStatus.INACTIVE, "Seasonal closure"), ADMIN);
        assertEquals(OutletStatus.INACTIVE, outlet.getStatus());
        assertEquals("Seasonal closure", outlet.getStatusReason());

        outletService.updateOutletStatus("outlet-1", change(OutletStatus.ACTIVE, null), ADMIN);
        assertEquals(OutletStatus.ACTIVE, outlet.getStatus());
        assertNull(outlet.getStatusReason());
    }

    @Test
    void adminCannotMoveActiveOutletBackToPendingApproval() {
        Outlet outlet = outletIn(OutletStatus.ACTIVE);
        stubFind(outlet);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> outletService.updateOutletStatus("outlet-1", change(OutletStatus.PENDING_APPROVAL, null), ADMIN));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals(OutletStatus.ACTIVE, outlet.getStatus());
        verify(outletRepository, never()).save(any(Outlet.class));
    }
}
