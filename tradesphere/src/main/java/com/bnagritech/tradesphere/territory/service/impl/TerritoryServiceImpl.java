package com.bnagritech.tradesphere.territory.service.impl;

import com.bnagritech.tradesphere.common.exception.BadRequestException;
import com.bnagritech.tradesphere.common.exception.ResourceAlreadyExistsException;
import com.bnagritech.tradesphere.common.exception.ResourceNotFoundException;
import com.bnagritech.tradesphere.common.exception.TerritoryNotFoundException;
import com.bnagritech.tradesphere.territory.dto.TerritoryMigrationResponse;
import com.bnagritech.tradesphere.territory.dto.TerritoryRequest;
import com.bnagritech.tradesphere.territory.dto.TerritoryResponse;
import com.bnagritech.tradesphere.territory.dto.TerritoryStateDto;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.model.TerritoryState;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.territory.service.TerritoryService;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TerritoryServiceImpl implements TerritoryService {

    private static final String COLLECTION = "territories";

    private final TerritoryRepository territoryRepository;
    private final MongoTemplate mongoTemplate;

    @Override
    public TerritoryResponse createTerritory(TerritoryRequest request) {
        if (territoryRepository.existsTerritoryByTerritoryName(request.getTerritoryName())) {
            throw new ResourceAlreadyExistsException("Territory name already exists");
        }
        if (territoryRepository.existsTerritoryByTerritoryId(request.getTerritoryId())) {
            throw new ResourceAlreadyExistsException("Territory ID already exists");
        }

        List<String> beatIds = request.getBeatId() != null ? request.getBeatId() : new ArrayList<>();
        // Check duplicate beats inside the request
        Set<String> uniqueBeatIds = new HashSet<>();
        for (String beatId : beatIds) {
            if (!uniqueBeatIds.add(beatId)) {
                throw new ResourceAlreadyExistsException("Duplicate beat ID in request: " + beatId);
            }
            // Check whether beat is already assigned to another territory
            if (territoryRepository.existsByBeatIdContaining(beatId)) {
                throw new ResourceAlreadyExistsException(
                        "Beat ID " + beatId + " is already assigned to another territory");
            }
        }

        List<TerritoryState> states = toStates(request.getStates(), null);

        List<String> cities = request.getCity() != null ? request.getCity() : new ArrayList<>();
        Set<String> uniqueCities = new HashSet<>();
        for (String city : cities) {
            if (!uniqueCities.add(city)) {
                throw new ResourceAlreadyExistsException("Duplicate city in request: " + city);
            }
            if (territoryRepository.existsByCityIn(city)) {
                throw new ResourceAlreadyExistsException("City " + city + " is already assigned to another territory");
            }
        }

        Territory territory = Territory.builder()
                .territoryId(request.getTerritoryId())
                .territoryName(request.getTerritoryName())
                .beatId(new ArrayList<>(beatIds))
                .states(states)
                .city(new ArrayList<>(cities))
                .createdAt(LocalDateTime.now())
                .updatedAt(Instant.now())
                .build();

        return mapToResponse(territoryRepository.save(territory));
    }

    @Override
    public List<TerritoryResponse> getAllTerritories() {
        try {
            return territoryRepository.findAll()
                    .stream()
                    .map(this::mapToResponse)
                    .toList();
        } catch (Exception e) {
            throw new ResourceNotFoundException("Unable to fetch territories");
        }
    }

    @Override
    public TerritoryResponse getTerritoryById(String territoryId) {
        Territory territory = territoryRepository.findByTerritoryId(territoryId)
                .orElseThrow(() -> new TerritoryNotFoundException(
                        "Territory not found with ID: " + territoryId));
        return mapToResponse(territory);
    }

    @Override
    public TerritoryResponse updateTerritory(String territoryId, TerritoryRequest request) {
        Territory territory = territoryRepository.findByTerritoryId(territoryId)
                .orElseThrow(() -> new TerritoryNotFoundException(
                        "Territory not found with ID: " + territoryId));

        if (!territory.getTerritoryId().equals(request.getTerritoryId())
                && territoryRepository.existsTerritoryByTerritoryId(request.getTerritoryId())) {
            throw new ResourceAlreadyExistsException("Territory ID already exists: " + request.getTerritoryId());
        }
        if (!territory.getTerritoryName().equals(request.getTerritoryName())
                && territoryRepository.existsTerritoryByTerritoryName(request.getTerritoryName())) {
            throw new ResourceAlreadyExistsException("Territory Name already exists: " + request.getTerritoryName());
        }

        List<TerritoryState> states = toStates(request.getStates(), territory.getId());

        territory.setTerritoryId(request.getTerritoryId());
        territory.setTerritoryName(request.getTerritoryName());
        territory.setBeatId(request.getBeatId() != null
                ? new ArrayList<>(request.getBeatId())
                : new ArrayList<>());
        territory.setStates(states);
        territory.setCity(request.getCity() != null
                ? new ArrayList<>(request.getCity())
                : new ArrayList<>());
        territory.setUpdatedAt(Instant.now());

        return mapToResponse(territoryRepository.save(territory));
    }

    @Override
    public void deleteTerritory(String territoryId) {
        Territory territory = territoryRepository.findByTerritoryId(territoryId)
                .orElseThrow(() -> new TerritoryNotFoundException(
                        "Territory not found with ID: " + territoryId));
        territoryRepository.delete(territory);
    }

    /**
     * Old data stored "state" and "district" as flat lists. The districts cannot be tied to a state
     * from that data, so a territory with exactly one state keeps all its districts. Any other territory
     * gets its states with no districts, and is listed in needsReview so the admin can enter them again.
     * Territories that already have "states" are skipped, so running this twice changes nothing.
     */
    @Override
    public TerritoryMigrationResponse migrateLegacyStates() {
        Query legacyOnly = Query.query(Criteria.where("states").exists(false));
        List<Document> legacy = mongoTemplate.find(legacyOnly, Document.class, COLLECTION);

        List<String> needsReview = new ArrayList<>();
        int migrated = 0;
        for (Document doc : legacy) {
            String territoryId = doc.getString("territoryId");
            List<String> oldStates = textList(doc.get("state"));
            List<String> oldDistricts = textList(doc.get("district"));

            List<Map<String, Object>> states = new ArrayList<>();
            if (oldStates.size() == 1) {
                states.add(Map.of("state", oldStates.get(0), "districts", oldDistricts));
            } else {
                for (String state : oldStates) {
                    states.add(Map.of("state", state, "districts", List.of()));
                }
                if (!oldDistricts.isEmpty()) {
                    needsReview.add(territoryId);
                }
            }

            // Only the "states" field is written. The old fields stay in the document as a backup.
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(doc.get("_id"))),
                    new Update().set("states", states),
                    COLLECTION);
            migrated++;
        }

        return TerritoryMigrationResponse.builder()
                .migrated(migrated)
                .needsReview(needsReview)
                .build();
    }

    /**
     * Checks and converts the nested states from a request.
     * A state may belong to only one territory; ownTerritoryId is the territory being edited (null on create),
     * so its own states are not reported as taken.
     */
    private List<TerritoryState> toStates(List<TerritoryStateDto> dtos, String ownTerritoryId) {
        List<TerritoryState> result = new ArrayList<>();
        if (dtos == null) {
            return result;
        }

        Set<String> seenStates = new HashSet<>();
        for (TerritoryStateDto dto : dtos) {
            String state = dto.getState() == null ? "" : dto.getState().trim();
            if (state.isEmpty()) {
                throw new BadRequestException("A state name is required");
            }
            if (!seenStates.add(state.toLowerCase(Locale.ROOT))) {
                throw new ResourceAlreadyExistsException("Duplicate state in request: " + state);
            }

            boolean taken = ownTerritoryId == null
                    ? territoryRepository.existsByStatesStateIgnoreCase(state)
                    : territoryRepository.existsByStatesStateIgnoreCaseAndIdNot(state, ownTerritoryId);
            if (taken) {
                throw new ResourceAlreadyExistsException("State " + state + " is already assigned to another territory");
            }

            List<String> districts = new ArrayList<>();
            Set<String> seenDistricts = new HashSet<>();
            if (dto.getDistricts() != null) {
                for (String raw : dto.getDistricts()) {
                    if (raw == null || raw.isBlank()) {
                        continue;
                    }
                    String district = raw.trim();
                    if (!seenDistricts.add(district.toLowerCase(Locale.ROOT))) {
                        throw new ResourceAlreadyExistsException(
                                "Duplicate district in state " + state + ": " + district);
                    }
                    districts.add(district);
                }
            }

            result.add(TerritoryState.builder().state(state).districts(districts).build());
        }
        return result;
    }

    private static List<String> textList(Object value) {
        LinkedHashSet<String> values = new LinkedHashSet<>();
        if (value instanceof Collection<?> items) {
            for (Object item : items) {
                if (item != null && !item.toString().isBlank()) {
                    values.add(item.toString().trim());
                }
            }
        }
        return new ArrayList<>(values);
    }

    private TerritoryResponse mapToResponse(Territory territory) {
        List<TerritoryStateDto> states = new ArrayList<>();
        if (territory.getStates() != null) {
            for (TerritoryState state : territory.getStates()) {
                states.add(TerritoryStateDto.builder()
                        .state(state.getState())
                        .districts(state.getDistricts() != null ? new ArrayList<>(state.getDistricts()) : new ArrayList<>())
                        .build());
            }
        }

        return TerritoryResponse.builder()
                .territoryId(territory.getTerritoryId())
                .territoryName(territory.getTerritoryName())
                .beatId(territory.getBeatId())
                .states(states)
                .city(territory.getCity())
                .build();
    }
}
