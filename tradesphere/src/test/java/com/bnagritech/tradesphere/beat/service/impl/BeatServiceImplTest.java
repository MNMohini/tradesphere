package com.bnagritech.tradesphere.beat.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.dto.UserSummaryResponse;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.beat.dto.BeatsRequest;
import com.bnagritech.tradesphere.beat.dto.BeatsResponse;
import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import com.bnagritech.tradesphere.common.exception.ResourceNotFoundException;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BeatServiceImplTest {

    @Mock
    private BeatRepository beatRepository;

    @Mock
    private TerritoryRepository territoryRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OutletService outletService;

    @InjectMocks
    private BeatServiceImpl beatService;

    @Test
    void createBeatPointsItsOutletsAtTheNewBeat() {
        Territory territory = Territory.builder().territoryId("TERR-1").build();
        when(territoryRepository.findByTerritoryId("TERR-1")).thenReturn(Optional.of(territory));
        when(beatRepository.save(any(Beat.class))).thenAnswer(invocation -> invocation.getArgument(0));

        beatService.createBeat(BeatsRequest.builder()
                .beatId("BEAT-9")
                .territoryId("TERR-1")
                .outletIds(List.of("outlet-1", "OUT-000002"))
                .build());

        verify(outletService).assignOutletsToBeat("BEAT-9", List.of("outlet-1", "OUT-000002"));
    }

    @Test
    void updateBeatReleasesOutletsTakenOutAndPointsTheCurrentOnesAtTheBeat() {
        Beat beat = Beat.builder()
                .beatId("BEAT-7")
                .outletCodes(new ArrayList<>(List.of("outlet-1", "outlet-2")))
                .build();
        when(beatRepository.findByBeatId("BEAT-7")).thenReturn(Optional.of(beat));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.updateBeat("BEAT-7", BeatsRequest.builder()
                .beatId("BEAT-7")
                .outletIds(List.of("outlet-2", "outlet-3"))
                .build());

        verify(outletService).releaseOutletsFromBeat("BEAT-7", List.of("outlet-1"));
        verify(outletService).assignOutletsToBeat("BEAT-7", List.of("outlet-2", "outlet-3"));
    }

    @Test
    void renamingBeatReleasesDroppedOutletsFromTheOldBeatId() {
        Beat beat = Beat.builder()
                .beatId("BEAT-OLD")
                .outletCodes(new ArrayList<>(List.of("outlet-1", "outlet-2")))
                .build();
        when(beatRepository.findByBeatId("BEAT-OLD")).thenReturn(Optional.of(beat));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.updateBeat("BEAT-OLD", BeatsRequest.builder()
                .beatId("BEAT-NEW")
                .outletIds(List.of("outlet-1"))
                .build());

        verify(outletService).releaseOutletsFromBeat("BEAT-OLD", List.of("outlet-2"));
        verify(outletService).assignOutletsToBeat("BEAT-NEW", List.of("outlet-1"));
    }

    @Test
    void beatResponseLeavesOutOutletsThatWereDeleted() {
        Beat beat = Beat.builder()
                .beatId("BEAT-7")
                .outletCodes(new ArrayList<>(List.of("id-1", "id-deleted", "OUT-000002")))
                .build();
        when(beatRepository.findByBeatId("BEAT-7")).thenReturn(Optional.of(beat));
        when(outletService.findExistingOutletRefs(anyCollection())).thenReturn(Set.of("id-1", "OUT-000002"));

        BeatsResponse response = beatService.getBeatById("BEAT-7");

        assertEquals(List.of("id-1", "OUT-000002"), response.getOutletIds());
    }

    @Test
    void createBeatRefusesAnOutletThatIsAlreadyInAnotherBeatAndSavesNothing() {
        Territory territory = Territory.builder().territoryId("TERR-1").build();
        when(territoryRepository.findByTerritoryId("TERR-1")).thenReturn(Optional.of(territory));
        when(outletService.findOutletsInOtherBeats("BEAT-9", List.of("OUT-000002")))
                .thenReturn(Map.of("OUT-000002", "BEAT-OLD"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> beatService.createBeat(BeatsRequest.builder()
                        .beatId("BEAT-9")
                        .territoryId("TERR-1")
                        .outletIds(List.of("OUT-000002"))
                        .build()));

        assertEquals(409, ex.getStatusCode().value());
        verify(beatRepository, never()).save(any());
        verify(outletService, never()).assignOutletsToBeat(any(), any());
    }

    @Test
    void updateBeatRefusesToAddAnOutletAlreadyInAnotherBeatAndLeavesTheBeatUnchanged() {
        Beat beat = Beat.builder()
                .beatId("BEAT-7")
                .outletCodes(new ArrayList<>(List.of("outlet-1")))
                .build();
        when(beatRepository.findByBeatId("BEAT-7")).thenReturn(Optional.of(beat));
        // Only the outlet being added is checked; outlet-1 is already in this beat
        when(outletService.findOutletsInOtherBeats("BEAT-7", List.of("outlet-9")))
                .thenReturn(Map.of("OUT-000009", "BEAT-3"));

        assertThrows(ResponseStatusException.class, () -> beatService.updateBeat("BEAT-7", BeatsRequest.builder()
                .beatId("BEAT-7")
                .outletIds(List.of("outlet-1", "outlet-9"))
                .build()));

        assertEquals(List.of("outlet-1"), beat.getOutletCodes());
        verify(beatRepository, never()).save(any());
        verify(outletService, never()).releaseOutletsFromBeat(any(), any());
        verify(outletService, never()).assignOutletsToBeat(any(), any());
    }

    @Test
    void createBeatAddsItsCodeToTheTerritoryBeatList() {
        Territory territory = Territory.builder().territoryId("TERR-1")
                .beatId(new ArrayList<>(List.of("BEAT-1"))).build();
        when(territoryRepository.findByTerritoryId("TERR-1")).thenReturn(Optional.of(territory));
        when(beatRepository.save(any(Beat.class))).thenAnswer(invocation -> invocation.getArgument(0));

        beatService.createBeat(BeatsRequest.builder().beatId("BEAT-9").territoryId("TERR-1").build());

        ArgumentCaptor<Territory> saved = ArgumentCaptor.forClass(Territory.class);
        verify(territoryRepository).save(saved.capture());
        assertEquals(List.of("BEAT-1", "BEAT-9"), saved.getValue().getBeatId());
    }

    @Test
    void deleteBeatRemovesItsCodeFromTheTerritoryBeatList() {
        Beat beat = Beat.builder().beatId("BEAT-7").territoryId("TERR-1").build();
        when(beatRepository.findByBeatId("BEAT-7")).thenReturn(Optional.of(beat));
        Territory territory = Territory.builder().territoryId("TERR-1")
                .beatId(new ArrayList<>(List.of("BEAT-7", "BEAT-8"))).build();
        when(territoryRepository.findByTerritoryId("TERR-1")).thenReturn(Optional.of(territory));

        beatService.deleteBeat("BEAT-7");

        verify(beatRepository).delete(beat);
        ArgumentCaptor<Territory> saved = ArgumentCaptor.forClass(Territory.class);
        verify(territoryRepository).save(saved.capture());
        assertEquals(List.of("BEAT-8"), saved.getValue().getBeatId());
    }

    @Test
    void deleteBeatReleasesTheOutletsStillPointingAtIt() {
        Beat beat = Beat.builder().beatId("BEAT-7").territoryId("TERR-1").build();
        when(beatRepository.findByBeatId("BEAT-7")).thenReturn(Optional.of(beat));

        beatService.deleteBeat("BEAT-7");

        verify(outletService).releaseAllOutletsOfBeat("BEAT-7");
        verify(beatRepository).delete(beat);
    }

    @Test
    void movingBeatToAnotherTerritoryMovesItsCodeBetweenTerritoryBeatLists() {
        Beat beat = Beat.builder().beatId("BEAT-7").territoryId("TERR-1")
                .outletCodes(new ArrayList<>()).build();
        when(beatRepository.findByBeatId("BEAT-7")).thenReturn(Optional.of(beat));
        when(beatRepository.save(beat)).thenReturn(beat);
        Territory oldTerritory = Territory.builder().territoryId("TERR-1")
                .beatId(new ArrayList<>(List.of("BEAT-7"))).build();
        Territory newTerritory = Territory.builder().territoryId("TERR-2")
                .beatId(new ArrayList<>()).build();
        when(territoryRepository.findByTerritoryId("TERR-1")).thenReturn(Optional.of(oldTerritory));
        when(territoryRepository.findByTerritoryId("TERR-2")).thenReturn(Optional.of(newTerritory));

        beatService.updateBeat("BEAT-7", BeatsRequest.builder().beatId("BEAT-7").territoryId("TERR-2").build());

        assertEquals(List.of(), oldTerritory.getBeatId());
        assertEquals(List.of("BEAT-7"), newTerritory.getBeatId());
        verify(territoryRepository).save(oldTerritory);
        verify(territoryRepository).save(newTerritory);
    }

    @Test
    void salesOfficerCanAssignBeatToPromoterThroughSupervisorAndAddAnotherAssignee() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "so");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        User salesRepresentative = user("sales-rep", "sr", UserRole.SALES_REPRESENTATIVE, "sales-officer");
        stubTeam(supervisor, promoter, salesRepresentative);
        Beat beat = Beat.builder().beatId("BEAT-1").build();
        when(beatRepository.findByBeatId("BEAT-1")).thenReturn(Optional.of(beat));
        when(userRepository.findById("promoter")).thenReturn(Optional.of(promoter));
        when(userRepository.findById("sales-rep")).thenReturn(Optional.of(salesRepresentative));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.assignBeat("BEAT-1", "promoter", salesOfficer);
        beatService.assignBeat("BEAT-1", "sales-rep", salesOfficer);

        assertEquals(List.of("promoter", "sales-rep"), beat.getAssignedUserIds());
        assertEquals(List.of("promoter", "sr"), beat.getAssignedUserNames());
        assertEquals("sales-rep", beat.getAssignedUserId());
    }

    @Test
    void supervisorCanAssignBeatToPromoterInTheirTeam() {
        User supervisor = user("supervisor", "supervisor", UserRole.SUPERVISOR, null);
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        stubTeam(promoter);
        Beat beat = Beat.builder().beatId("BEAT-2").build();
        when(beatRepository.findByBeatId("BEAT-2")).thenReturn(Optional.of(beat));
        when(userRepository.findById("promoter")).thenReturn(Optional.of(promoter));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.assignBeat("BEAT-2", "promoter", supervisor);

        assertEquals(List.of("promoter"), beat.getAssignedUserIds());
    }

    @Test
    void supervisorCannotAssignBeatToSalesRepresentative() {
        User supervisor = user("supervisor", "supervisor", UserRole.SUPERVISOR, null);
        User salesRepresentative = user("sales-rep", "sales-rep", UserRole.SALES_REPRESENTATIVE, "supervisor");
        stubTeam(salesRepresentative);
        Beat beat = Beat.builder().beatId("BEAT-3").build();
        when(beatRepository.findByBeatId("BEAT-3")).thenReturn(Optional.of(beat));
        when(userRepository.findById("sales-rep")).thenReturn(Optional.of(salesRepresentative));

        assertThrows(ResponseStatusException.class,
                () -> beatService.assignBeat("BEAT-3", "sales-rep", supervisor));
        verify(beatRepository, never()).save(beat);
    }

    @Test
    void alreadyAssignedBeatRemainsAssignableToAnotherCurrentTeamMember() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        // Beats are only visible inside the manager's territories, so the manager and the beat share one
        salesOfficer.setTerritoryIds(List.of("TERR-1"));
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "sales-officer");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "sup");
        User salesRepresentative = user("sales-rep", "sr", UserRole.SALES_REPRESENTATIVE, "so");
        stubTeam(supervisor, promoter, salesRepresentative);
        Beat beat = Beat.builder()
                .beatId("BEAT-4")
                .territoryId("TERR-1")
                .assignedUserId("promoter")
                .userName("promoter")
                .assignedUserIds(List.of("promoter"))
                .assignedUserNames(List.of("promoter"))
                .build();
        when(beatRepository.findByTerritoryIdIn(anyCollection())).thenReturn(List.of(beat));

        List<?> assignableBeats = beatService.getAssignableBeats(salesOfficer);

        assertEquals(1, assignableBeats.size());
    }

    @Test
    void managerCannotAssignBeatAlreadyAssignedOutsideTheirCurrentTeam() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User salesRepresentative = user("sales-rep", "sr", UserRole.SALES_REPRESENTATIVE, "sales-officer");
        User otherRepresentative = user("other-rep", "other", UserRole.SALES_REPRESENTATIVE, "other-so");
        stubTeam(salesRepresentative, otherRepresentative);
        Beat beat = Beat.builder()
                .beatId("BEAT-5")
                .assignedUserId("other-rep")
                .userName("other")
                .assignedUserIds(List.of("other-rep"))
                .assignedUserNames(List.of("other"))
                .build();
        when(beatRepository.findByBeatId("BEAT-5")).thenReturn(Optional.of(beat));

        assertThrows(ResponseStatusException.class,
                () -> beatService.assignBeat("BEAT-5", "sales-rep", salesOfficer));
        verify(beatRepository, never()).save(beat);
    }

    @Test
    void userCanLoadBeatsAssignedAsOneOfSeveralTeamMembers() {
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, null);
        Beat sharedBeat = Beat.builder()
                .beatId("BEAT-6")
                .assignedUserId("sales-rep")
                .userName("sr")
                .assignedUserIds(List.of("promoter", "sales-rep"))
                .assignedUserNames(List.of("promoter", "sr"))
                .build();
        when(beatRepository.findByAssignedUserIdsContaining("promoter")).thenReturn(List.of(sharedBeat));

        var beats = beatService.getMyBeats(promoter);

        assertEquals(1, beats.size());
        assertEquals(List.of("promoter", "sales-rep"), beats.get(0).getAssignedUserIds());
    }

    @Test
    void assignableUsersIncludeOnlyActiveRolesInCurrentReportingTeam() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "so");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        User unrelatedPromoter = user("other-promoter", "other", UserRole.PROMOTER, "other-supervisor");
        stubTeam(supervisor, promoter, unrelatedPromoter);

        List<UserSummaryResponse> users = beatService.getAssignableUsers(salesOfficer);

        assertEquals(2, users.size());
        assertTrue(users.stream().anyMatch(user -> "supervisor".equals(user.getId())));
        assertTrue(users.stream().anyMatch(user -> "promoter".equals(user.getId())));
    }

    @Test
    void managerRemovesTheOnlyAssigneeAndBeatGoesBackToTheAssignablePool() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        salesOfficer.setTerritoryIds(List.of("TERR-1"));
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "sales-officer");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        stubTeam(supervisor, promoter);
        Beat beat = Beat.builder()
                .beatId("BEAT-10")
                .territoryId("TERR-1")
                .assignedUserId("promoter")
                .userName("promoter")
                .assignedUserIds(new ArrayList<>(List.of("promoter")))
                .assignedUserNames(new ArrayList<>(List.of("promoter")))
                .build();
        when(beatRepository.findByBeatId("BEAT-10")).thenReturn(Optional.of(beat));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.unassignBeat("BEAT-10", "promoter", salesOfficer);

        assertEquals(List.of(), beat.getAssignedUserIds());
        assertEquals(List.of(), beat.getAssignedUserNames());
        assertNull(beat.getAssignedUserId());
        assertNull(beat.getUserName());

        when(beatRepository.findByTerritoryIdIn(anyCollection())).thenReturn(List.of(beat));
        assertEquals(1, beatService.getAssignableBeats(salesOfficer).size());
    }

    @Test
    void removingOneOfSeveralAssigneesKeepsTheOthersOnTheBeat() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "sales-officer");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        User salesRepresentative = user("sales-rep", "sr", UserRole.SALES_REPRESENTATIVE, "sales-officer");
        stubTeam(supervisor, promoter, salesRepresentative);
        Beat beat = Beat.builder()
                .beatId("BEAT-11")
                .assignedUserId("sales-rep")
                .userName("sr")
                .assignedUserIds(new ArrayList<>(List.of("promoter", "sales-rep")))
                .assignedUserNames(new ArrayList<>(List.of("promoter", "sr")))
                .build();
        when(beatRepository.findByBeatId("BEAT-11")).thenReturn(Optional.of(beat));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.unassignBeat("BEAT-11", "promoter", salesOfficer);

        assertEquals(List.of("sales-rep"), beat.getAssignedUserIds());
        assertEquals(List.of("sr"), beat.getAssignedUserNames());
        assertEquals("sales-rep", beat.getAssignedUserId());
        assertEquals("sr", beat.getUserName());
    }

    @Test
    void removingAssigneeFromLegacyBeatThatOnlyStoresTheUsernameClearsIt() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "sales-officer");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        stubTeam(supervisor, promoter);
        Beat beat = Beat.builder().beatId("BEAT-15").userName("promoter").build();
        when(beatRepository.findByBeatId("BEAT-15")).thenReturn(Optional.of(beat));
        when(beatRepository.save(beat)).thenReturn(beat);

        beatService.unassignBeat("BEAT-15", "promoter", salesOfficer);

        assertNull(beat.getUserName());
        assertEquals(List.of(), beat.getAssignedUserIds());
    }

    @Test
    void managerCannotRemoveAssigneeFromBeatOutsideTheirTerritories() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        salesOfficer.setTerritoryIds(List.of("TERR-1"));
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "sales-officer");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        stubTeam(supervisor, promoter);
        Beat beat = Beat.builder()
                .beatId("BEAT-12")
                .territoryId("TERR-2")
                .assignedUserId("promoter")
                .userName("promoter")
                .assignedUserIds(new ArrayList<>(List.of("promoter")))
                .assignedUserNames(new ArrayList<>(List.of("promoter")))
                .build();
        when(beatRepository.findByBeatId("BEAT-12")).thenReturn(Optional.of(beat));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> beatService.unassignBeat("BEAT-12", "promoter", salesOfficer));

        assertEquals(403, ex.getStatusCode().value());
        assertEquals(List.of("promoter"), beat.getAssignedUserIds());
        verify(beatRepository, never()).save(any());
    }

    @Test
    void managerCannotRemoveSomeoneOutsideTheirTeam() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User salesRepresentative = user("sales-rep", "sr", UserRole.SALES_REPRESENTATIVE, "sales-officer");
        stubTeam(salesRepresentative);
        Beat beat = Beat.builder()
                .beatId("BEAT-13")
                .assignedUserId("other-promoter")
                .userName("other")
                .assignedUserIds(new ArrayList<>(List.of("other-promoter")))
                .assignedUserNames(new ArrayList<>(List.of("other")))
                .build();
        when(beatRepository.findByBeatId("BEAT-13")).thenReturn(Optional.of(beat));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> beatService.unassignBeat("BEAT-13", "other-promoter", salesOfficer));

        assertEquals(403, ex.getStatusCode().value());
        verify(beatRepository, never()).save(any());
    }

    @Test
    void removingTeamMemberWhoIsNotOnTheBeatIsRefused() {
        User salesOfficer = user("sales-officer", "so", UserRole.SALES_OFFICER, null);
        User supervisor = user("supervisor", "sup", UserRole.SUPERVISOR, "sales-officer");
        User promoter = user("promoter", "promoter", UserRole.PROMOTER, "supervisor");
        User salesRepresentative = user("sales-rep", "sr", UserRole.SALES_REPRESENTATIVE, "sales-officer");
        stubTeam(supervisor, promoter, salesRepresentative);
        Beat beat = Beat.builder()
                .beatId("BEAT-14")
                .assignedUserId("sales-rep")
                .userName("sr")
                .assignedUserIds(new ArrayList<>(List.of("sales-rep")))
                .assignedUserNames(new ArrayList<>(List.of("sr")))
                .build();
        when(beatRepository.findByBeatId("BEAT-14")).thenReturn(Optional.of(beat));

        assertThrows(ResourceNotFoundException.class,
                () -> beatService.unassignBeat("BEAT-14", "promoter", salesOfficer));

        verify(beatRepository, never()).save(any());
    }

    private void stubTeam(User... team) {
        when(userRepository.findByManagerUsernameIn(anyCollection())).thenAnswer(invocation -> {
            Collection<String> references = invocation.getArgument(0);
            return List.of(team).stream()
                    .filter(user -> user.getManagerUsername() != null
                            && references.stream().anyMatch(reference ->
                            reference.equalsIgnoreCase(user.getManagerUsername())))
                    .toList();
        });
    }

    private User user(String id, String userName, UserRole role, String managerId) {
        return User.builder()
                .id(id)
                .userName(userName)
                .managerUsername(managerId)
                .role(role)
                .status(UserStatus.ACTIVE)
                .build();
    }
}
