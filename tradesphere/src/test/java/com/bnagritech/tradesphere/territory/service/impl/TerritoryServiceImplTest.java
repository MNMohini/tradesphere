package com.bnagritech.tradesphere.territory.service.impl;

import com.bnagritech.tradesphere.common.exception.ResourceAlreadyExistsException;
import com.bnagritech.tradesphere.territory.dto.TerritoryMigrationResponse;
import com.bnagritech.tradesphere.territory.dto.TerritoryRequest;
import com.bnagritech.tradesphere.territory.dto.TerritoryResponse;
import com.bnagritech.tradesphere.territory.dto.TerritoryStateDto;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.model.TerritoryState;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TerritoryServiceImplTest {

    @Mock
    private TerritoryRepository territoryRepository;
    @Mock
    private MongoTemplate mongoTemplate;

    private TerritoryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new TerritoryServiceImpl(territoryRepository, mongoTemplate);
    }

    // ---- create ----

    @Test
    void createSavesStatesWithTheirOwnDistricts() {
        when(territoryRepository.save(any(Territory.class))).thenAnswer(inv -> inv.getArgument(0));

        TerritoryResponse response = service.createTerritory(request("TER-01", List.of(
                state("Karnataka", "Bengaluru Urban", "Mysuru"),
                state("Kerala", "Ernakulam"))));

        assertEquals(2, response.getStates().size());
        assertEquals("Karnataka", response.getStates().get(0).getState());
        assertEquals(List.of("Bengaluru Urban", "Mysuru"), response.getStates().get(0).getDistricts());
        assertEquals(List.of("Ernakulam"), response.getStates().get(1).getDistricts());
    }

    @Test
    void sameDistrictNameIsAllowedUnderDifferentStates() {
        when(territoryRepository.save(any(Territory.class))).thenAnswer(inv -> inv.getArgument(0));

        // "Aurangabad" exists in both Bihar and Maharashtra
        TerritoryResponse response = service.createTerritory(request("TER-02", List.of(
                state("Bihar", "Aurangabad"),
                state("Maharashtra", "Aurangabad"))));

        assertEquals(2, response.getStates().size());
    }

    @Test
    void stateAlreadyInAnotherTerritoryIsRejected() {
        when(territoryRepository.existsByStatesStateIgnoreCase("Karnataka")).thenReturn(true);

        ResourceAlreadyExistsException e = assertThrows(ResourceAlreadyExistsException.class,
                () -> service.createTerritory(request("TER-03", List.of(state("Karnataka", "Mysuru")))));

        assertTrue(e.getMessage().contains("Karnataka"));
        verify(territoryRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void duplicateDistrictInsideOneStateIsRejected() {
        assertThrows(ResourceAlreadyExistsException.class,
                () -> service.createTerritory(request("TER-04", List.of(
                        state("Karnataka", "Mysuru", "mysuru")))));
    }

    @Test
    void duplicateStateInTheRequestIsRejected() {
        assertThrows(ResourceAlreadyExistsException.class,
                () -> service.createTerritory(request("TER-05", List.of(
                        state("Karnataka", "Mysuru"),
                        state("karnataka", "Hassan")))));
    }

    // ---- update ----

    @Test
    void updateIgnoresTheTerritoryBeingEdited() {
        Territory existing = Territory.builder().id("doc-1").territoryId("TER-01").territoryName("South")
                .states(new java.util.ArrayList<>()).build();
        when(territoryRepository.findByTerritoryId("TER-01")).thenReturn(Optional.of(existing));
        when(territoryRepository.existsByStatesStateIgnoreCaseAndIdNot("Karnataka", "doc-1")).thenReturn(false);
        when(territoryRepository.save(any(Territory.class))).thenAnswer(inv -> inv.getArgument(0));

        TerritoryResponse response = service.updateTerritory("TER-01",
                request("TER-01", List.of(state("Karnataka", "Mysuru"))));

        assertEquals("Mysuru", response.getStates().get(0).getDistricts().get(0));
        verify(territoryRepository).existsByStatesStateIgnoreCaseAndIdNot("Karnataka", "doc-1");
    }

    // ---- migration ----

    @Test
    void migrationGivesAOneStateTerritoryItsDistricts() {
        Document old = new Document("_id", "doc-1").append("territoryId", "TER-01")
                .append("state", List.of("Karnataka"))
                .append("district", List.of("Mysuru", "Hassan"));
        when(mongoTemplate.find(any(Query.class), eq(Document.class), eq("territories")))
                .thenReturn(List.of(old));

        TerritoryMigrationResponse response = service.migrateLegacyStates();

        assertEquals(1, response.getMigrated());
        assertTrue(response.getNeedsReview().isEmpty());
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongoTemplate).updateFirst(any(Query.class), update.capture(), eq("territories"));
        assertTrue(update.getValue().toString().contains("Mysuru"));
    }

    @Test
    void migrationFlagsAMultiStateTerritoryWhoseDistrictsCannotBeMatched() {
        Document old = new Document("_id", "doc-2").append("territoryId", "TER-02")
                .append("state", List.of("Karnataka", "Kerala"))
                .append("district", List.of("Mysuru", "Ernakulam"));
        when(mongoTemplate.find(any(Query.class), eq(Document.class), eq("territories")))
                .thenReturn(List.of(old));

        TerritoryMigrationResponse response = service.migrateLegacyStates();

        assertEquals(1, response.getMigrated());
        assertEquals(List.of("TER-02"), response.getNeedsReview());
    }

    @Test
    void migrationOnlyTouchesTerritoriesWithoutNestedStates() {
        when(mongoTemplate.find(any(Query.class), eq(Document.class), eq("territories")))
                .thenReturn(List.of());

        TerritoryMigrationResponse response = service.migrateLegacyStates();

        assertEquals(0, response.getMigrated());
        verify(mongoTemplate, org.mockito.Mockito.never()).updateFirst(any(), any(), anyString());
    }

    // ---- read ----

    @Test
    void getReturnsStatesNested() {
        Territory saved = Territory.builder().territoryId("TER-01").territoryName("South")
                .states(List.of(TerritoryState.builder().state("Karnataka")
                        .districts(List.of("Mysuru")).build()))
                .build();
        when(territoryRepository.findByTerritoryId("TER-01")).thenReturn(Optional.of(saved));

        TerritoryResponse response = service.getTerritoryById("TER-01");

        assertEquals("Karnataka", response.getStates().get(0).getState());
        assertEquals(List.of("Mysuru"), response.getStates().get(0).getDistricts());
    }

    // ---- helpers ----

    private TerritoryRequest request(String territoryId, List<TerritoryStateDto> states) {
        TerritoryRequest request = new TerritoryRequest();
        request.setTerritoryId(territoryId);
        request.setTerritoryName("Territory " + territoryId);
        request.setStates(states);
        return request;
    }

    private TerritoryStateDto state(String state, String... districts) {
        return TerritoryStateDto.builder().state(state).districts(List.of(districts)).build();
    }
}
