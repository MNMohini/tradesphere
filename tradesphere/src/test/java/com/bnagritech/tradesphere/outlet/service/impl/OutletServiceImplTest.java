package com.bnagritech.tradesphere.outlet.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.outlet.dto.UpdateOutletStatusRequest;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.model.OutletStatusHistory;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
