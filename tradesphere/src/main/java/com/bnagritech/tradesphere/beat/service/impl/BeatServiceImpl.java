package com.bnagritech.tradesphere.beat.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.dto.UserSummaryResponse;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.beat.dto.BeatsRequest;
import com.bnagritech.tradesphere.beat.dto.BeatsResponse;
import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.beat.service.BeatService;
import com.bnagritech.tradesphere.common.enums.BeatStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import com.bnagritech.tradesphere.common.exception.ResourceNotFoundException;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BeatServiceImpl implements BeatService {
    private final BeatRepository beatRepository;
    private final TerritoryRepository territoryRepository;
    private final UserRepository userRepository;
    private final OutletService outletService;

    @Override
    public BeatsResponse createBeat(BeatsRequest request) {

        Territory territory = territoryRepository.findByTerritoryId(request.getTerritoryId())
                .orElseThrow(()-> new ResourceNotFoundException("Territory Id doesn't Exists"));
                if (beatRepository.existsByTerritoryIdAndBeatId(request.getTerritoryId(), request.getBeatId())) {
            throw new RuntimeException("Beat already exists for this territory");
        }

        if (beatRepository.existsByBeatId(request.getBeatId())) {
            throw new RuntimeException("Beat ID already exists: " + request.getBeatId());
        }

        // Checked before the beat is saved, so a refused outlet leaves nothing half-written
        requireOutletsAvailableForBeat(request.getBeatId(), request.getOutletIds());

        Beat beat = Beat.builder()
                .beatId(request.getBeatId())
                .territoryId(territory.getTerritoryId())
                .beatStatus(request.getBeatStatus())
                .state(request.getState())
                .city(request.getCity())
                .outletCodes(
                        request.getOutletIds() != null
                                ? new ArrayList<>(request.getOutletIds())
                                : new ArrayList<>()
                )
                .beatDays(request.getBeatDays())
                .frequency(request.getFrequency())
                .build();

        Beat savedBeat = beatRepository.save(beat);
        // The territory keeps the list of its beat codes (territory.beatId), so the new beat goes in it too
        addBeatToTerritory(savedBeat.getTerritoryId(), savedBeat.getBeatId());
        // Every outlet added to the beat now points at it (outlet.beatId)
        outletService.assignOutletsToBeat(savedBeat.getBeatId(), savedBeat.getOutletCodes());

        return mapToResponse(savedBeat);
    }

    @Override
    public BeatsResponse getBeatById(String beatId) {

       Beat beat = beatRepository.findByBeatId(beatId).orElseThrow(
                       ()-> new ResourceNotFoundException("Beat Id isn't exists"));
        return mapToResponse(beat);
    }

    @Override
    public List<BeatsResponse> getAllBeats() {

        return mapToResponses(beatRepository.findAll());
    }

    @Override
    public List<BeatsResponse> getMyBeats(User currentUser) {
        LinkedHashMap<String, Beat> assignedBeats = new LinkedHashMap<>();
        beatRepository.findByAssignedUserIdsContaining(currentUser.getId())
                .forEach(beat -> assignedBeats.put(beat.getBeatId(), beat));
        beatRepository.findByAssignedUserId(currentUser.getId())
                .forEach(beat -> assignedBeats.put(beat.getBeatId(), beat));
        beatRepository.findByUserNameIgnoreCase(currentUser.getUsername())
                .forEach(beat -> assignedBeats.put(beat.getBeatId(), beat));
        return mapToResponses(assignedBeats.values());
    }

    @Override
    public List<BeatsResponse> getAssignableBeats(User currentUser) {
        requireBeatManager(currentUser);
        List<User> team = resolveTeamMembers(currentUser);
        Set<String> teamIds = team.stream().map(User::getId).collect(Collectors.toSet());
        Set<String> teamNames = team.stream().map(User::getUsername)
                .filter(name -> name != null)
                .map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());

        Set<String> territoryIds = collectTerritoryIds(currentUser, team);
        if (territoryIds.isEmpty()) {
            return List.of();
        }

        List<Beat> visible = beatRepository.findByTerritoryIdIn(territoryIds).stream()
                .filter(beat -> isUnassigned(beat) || isAssignedToTeam(beat, teamIds, teamNames))
                .toList();
        return mapToResponses(visible);
    }

    @Override
    public List<UserSummaryResponse> getAssignableUsers(User currentUser) {
        requireBeatManager(currentUser);
        return resolveTeamMembers(currentUser).stream()
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .filter(user -> isAllowedAssignee(currentUser.getRole(), user.getRole()))
                .map(user -> UserSummaryResponse.builder()
                        .id(user.getId())
                        .userName(user.getUsername())
                        .fullName(user.getFullName())
                        .phoneNumber(user.getPhoneNumber())
                        .role(user.getRole())
                        .managerId(user.getManagerUsername())
                        .status(user.getStatus())
                        .lastLoginAt(user.getLastLoginAt())
                        .build())
                .toList();
    }

    @Override
    public BeatsResponse assignBeat(String beatId, String userId, User currentUser) {
        requireBeatManager(currentUser);

        Beat beat = beatRepository.findByBeatId(beatId)
                .orElseThrow(() -> new ResourceNotFoundException("Beat Id not found"));

        Set<String> territoryIds = collectTerritoryIds(currentUser, resolveTeamMembers(currentUser));
        if (beat.getTerritoryId() != null && !territoryIds.contains(beat.getTerritoryId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This beat belongs to a territory outside your scope");
        }

        List<User> team = resolveTeamMembers(currentUser);
        Set<String> teamIds = team.stream().map(User::getId).collect(Collectors.toSet());
        Set<String> teamNames = team.stream().map(User::getUsername)
                .filter(name -> name != null)
                .map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());

        boolean assignedToTeam = isAssignedToTeam(beat, teamIds, teamNames);
        if (!isUnassigned(beat) && !assignedToTeam) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This beat is assigned outside your team");
        }

        User assignee = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Assigned user not found"));
        if (assignee.getStatus() != UserStatus.ACTIVE || !teamIds.contains(assignee.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can assign beats only to active team members");
        }
        if (!isAllowedAssignee(currentUser.getRole(), assignee.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot assign a beat to this role");
        }

        LinkedHashSet<String> assignedUserIds = new LinkedHashSet<>(getAssignedUserIds(beat));
        if (assignedUserIds.isEmpty() && beat.getUserName() != null && !beat.getUserName().isBlank()) {
            userRepository.findByUserName(beat.getUserName().toLowerCase(Locale.ROOT))
                    .map(User::getId)
                    .filter(id -> id != null && !id.isBlank())
                    .ifPresent(assignedUserIds::add);
        }
        LinkedHashSet<String> assignedUserNames = new LinkedHashSet<>();
        if (beat.getAssignedUserNames() != null) {
            beat.getAssignedUserNames().stream()
                    .filter(name -> name != null && !name.isBlank())
                    .forEach(assignedUserNames::add);
        }
        if (assignedUserNames.isEmpty() && beat.getUserName() != null && !beat.getUserName().isBlank()) {
            assignedUserNames.add(beat.getUserName());
        }
        assignedUserIds.add(assignee.getId());
        if (assignee.getUsername() != null && !assignee.getUsername().isBlank()) {
            assignedUserNames.add(assignee.getUsername());
        }
        beat.setAssignedUserIds(new ArrayList<>(assignedUserIds));
        beat.setAssignedUserNames(new ArrayList<>(assignedUserNames));
        beat.setAssignedUserId(assignee.getId());
        beat.setUserName(assignee.getUsername());
        return mapToResponse(beatRepository.save(beat));
    }

    @Override
    public BeatsResponse unassignBeat(String beatId, String userId, User currentUser) {
        requireBeatManager(currentUser);

        Beat beat = beatRepository.findByBeatId(beatId)
                .orElseThrow(() -> new ResourceNotFoundException("Beat Id not found"));

        List<User> team = resolveTeamMembers(currentUser);
        Set<String> territoryIds = collectTerritoryIds(currentUser, team);
        if (beat.getTerritoryId() != null && !territoryIds.contains(beat.getTerritoryId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This beat belongs to a territory outside your scope");
        }

        User assignee = team.stream()
                .filter(member -> userId != null && userId.equals(member.getId()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "You can remove only members of your team from a beat"));

        List<String> assignedIds = getAssignedUserIds(beat);
        boolean assignedById = assignedIds.contains(assignee.getId());
        // A beat assigned before user ids were stored only carries the username
        boolean assignedByName = beat.getUserName() != null && assignee.getUsername() != null
                && beat.getUserName().equalsIgnoreCase(assignee.getUsername());
        if (!assignedById && !assignedByName) {
            throw new ResourceNotFoundException("This user is not assigned to this beat");
        }

        List<String> remainingIds = assignedIds.stream()
                .filter(id -> !id.equals(assignee.getId()))
                .toList();
        List<String> remainingNames = getAssignedUserNames(beat).stream()
                .filter(name -> assignee.getUsername() == null || !name.equalsIgnoreCase(assignee.getUsername()))
                .toList();

        beat.setAssignedUserIds(new ArrayList<>(remainingIds));
        beat.setAssignedUserNames(new ArrayList<>(remainingNames));
        // The single-user fields follow the most recent assignee still on the beat; none left means unassigned
        beat.setAssignedUserId(remainingIds.isEmpty() ? null : remainingIds.get(remainingIds.size() - 1));
        beat.setUserName(remainingNames.isEmpty() ? null : remainingNames.get(remainingNames.size() - 1));
        return mapToResponse(beatRepository.save(beat));
    }

    private List<User> resolveTeamMembers(User manager) {
        Map<String, User> members = new LinkedHashMap<>();
        Set<String> visitedIds = new LinkedHashSet<>();
        if (manager.getId() != null) {
            visitedIds.add(manager.getId());
        }
        List<User> level = List.of(manager);

        while (!level.isEmpty()) {
            Set<String> managerReferences = new LinkedHashSet<>();
            for (User parent : level) {
                addReference(managerReferences, parent.getId());
                addReference(managerReferences, parent.getUsername());
            }
            if (managerReferences.isEmpty()) {
                break;
            }

            List<User> nextLevel = new ArrayList<>();
            for (User report : userRepository.findByManagerUsernameIn(managerReferences)) {
                User parent = level.stream()
                        .filter(candidate -> isManagedBy(report, candidate))
                        .findFirst()
                        .orElse(null);
                if (parent == null || parent.getRole() == null || report.getRole() == null
                        || !parent.getRole().allowedChildren().contains(report.getRole())
                        || report.getId() == null || !visitedIds.add(report.getId())) {
                    continue;
                }
                members.put(report.getId(), report);
                nextLevel.add(report);
            }
            level = nextLevel;
        }
        return new ArrayList<>(members.values());
    }

    private void addReference(Collection<String> references, String value) {
        if (value != null && !value.isBlank()) {
            references.add(value);
            references.add(value.toLowerCase(Locale.ROOT));
        }
    }

    private boolean isManagedBy(User report, User manager) {
        String managerUsername = report.getManagerUsername();
        return managerUsername != null && (
                manager.getId() != null && managerUsername.equalsIgnoreCase(manager.getId())
                        || manager.getUsername() != null && managerUsername.equalsIgnoreCase(manager.getUsername())
        );
    }

    private boolean isAssignedToTeam(Beat beat, Set<String> teamIds, Set<String> teamNames) {
        if (getAssignedUserIds(beat).stream().anyMatch(teamIds::contains)) {
            return true;
        }
        return beat.getUserName() != null
                && teamNames.contains(beat.getUserName().toLowerCase(Locale.ROOT));
    }

    private List<String> getAssignedUserIds(Beat beat) {
        LinkedHashSet<String> userIds = new LinkedHashSet<>();
        if (beat.getAssignedUserIds() != null) {
            beat.getAssignedUserIds().stream()
                    .filter(id -> id != null && !id.isBlank())
                    .forEach(userIds::add);
        }
        if (beat.getAssignedUserId() != null && !beat.getAssignedUserId().isBlank()) {
            userIds.add(beat.getAssignedUserId());
        }
        return new ArrayList<>(userIds);
    }

    private void requireBeatManager(User user) {
        if (user.getRole() != UserRole.SALES_OFFICER && user.getRole() != UserRole.SUPERVISOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only Sales Officers and Supervisors can assign beats");
        }
    }

    private boolean isAllowedAssignee(UserRole managerRole, UserRole assigneeRole) {
        return switch (managerRole) {
            case SALES_OFFICER -> assigneeRole == UserRole.SALES_REPRESENTATIVE
                    || assigneeRole == UserRole.SUPERVISOR || assigneeRole == UserRole.PROMOTER;
            case SUPERVISOR -> assigneeRole == UserRole.PROMOTER;
            default -> false;
        };
    }

    private Set<String> collectTerritoryIds(User manager, List<User> team) {
        Set<String> ids = new LinkedHashSet<>();
        if (manager.getTerritoryIds() != null) {
            manager.getTerritoryIds().stream()
                    .filter(id -> id != null && !id.isBlank())
                    .forEach(ids::add);
        }
        for (User member : team) {
            if (member.getTerritoryIds() != null) {
                member.getTerritoryIds().stream()
                        .filter(id -> id != null && !id.isBlank())
                        .forEach(ids::add);
            }
        }
        return ids;
    }

    private boolean isUnassigned(Beat beat) {
        return getAssignedUserIds(beat).isEmpty()
                && (beat.getUserName() == null || beat.getUserName().isBlank());
    }

    @Override
    public List<BeatsResponse> getBeatsByTerritory(String territoryId) {

         territoryRepository.findByTerritoryId(territoryId)
                .orElseThrow(()-> new ResourceNotFoundException("Territory Id doesn't Exists"));

        List<Beat> beatList = beatRepository.findByTerritoryId(territoryId);
        if (beatList.isEmpty()){
            throw new ResourceNotFoundException("No beat is exists");
        }
        return mapToResponses(beatList);
    }

    @Override
    public List<BeatsResponse> searchByCity(String city) {
        List<Beat> beatList = beatRepository.findBeatByCityIgnoreCase(city);
        if (beatList.isEmpty()){
            throw new ResourceNotFoundException("No beat is exists");
        }

        return mapToResponses(beatList);
    }

    @Override
    public List<BeatsResponse> searchByState(String state) {

        List<Beat> beatList = beatRepository.findBeatByStateIgnoreCase(state);
        if (beatList.isEmpty()){
            throw new ResourceNotFoundException("No beat is exists");
        }
        return mapToResponses(beatList);
    }

    @Override
    public List<BeatsResponse> getByBeatStatus(BeatStatus beatStatus) {

        List<Beat> beatList = beatRepository.findByBeatStatus(beatStatus);
        if (beatList.isEmpty()){
            throw new ResourceNotFoundException("No beat is exists");
        }
        return mapToResponses(beatList);
    }

    @Override
    public BeatsResponse updateBeat(String beatId, BeatsRequest request) {
       Beat beat = beatRepository.findByBeatId(beatId)
                .orElseThrow(
                        ()-> new ResourceNotFoundException("Beat Id not found"));
        String previousBeatId = beat.getBeatId();
        String previousTerritoryId = beat.getTerritoryId();
        List<String> previousOutletRefs = beat.getOutletCodes() != null
                ? new ArrayList<>(beat.getOutletCodes())
                : new ArrayList<>();
        if (request.getOutletIds() != null) {
            // Only outlets being added are checked; outlets already in this beat stay as they are
            List<String> added = request.getOutletIds().stream()
                    .filter(ref -> ref != null && !previousOutletRefs.contains(ref))
                    .toList();
            requireOutletsAvailableForBeat(previousBeatId, added);
        }
        beat.setBeatId(request.getBeatId());
        beat.setTerritoryId(request.getTerritoryId());
        beat.setBeatStatus(request.getBeatStatus());
        beat.setState(request.getState());
        beat.setCity(request.getCity());
        beat.setBeatDays(request.getBeatDays());
        beat.setFrequency(request.getFrequency());
        if (request.getOutletIds() != null) {
            beat.setOutletCodes(new ArrayList<>(request.getOutletIds()));}

        Beat updatedBeat = beatRepository.save(beat);
        syncOutletBeatLinks(previousBeatId, updatedBeat, previousOutletRefs);
        // A renamed beat or a beat moved to another territory: move its code between the territories' lists
        if (!Objects.equals(previousBeatId, updatedBeat.getBeatId())
                || !Objects.equals(previousTerritoryId, updatedBeat.getTerritoryId())) {
            removeBeatFromTerritory(previousTerritoryId, previousBeatId);
            addBeatToTerritory(updatedBeat.getTerritoryId(), updatedBeat.getBeatId());
        }
        return mapToResponse(updatedBeat);
    }

    /**
     * Keeps outlet.beatId in step with the beat after a save: outlets removed from the beat are released,
     * and the outlets now in the beat point at it (also covers a change of the beat's own beatId).
     */
    private void syncOutletBeatLinks(String previousBeatId, Beat savedBeat, List<String> previousOutletRefs) {
        List<String> currentOutletRefs = savedBeat.getOutletCodes() != null
                ? savedBeat.getOutletCodes()
                : List.of();
        Set<String> current = new LinkedHashSet<>(currentOutletRefs);
        List<String> removedOutletRefs = previousOutletRefs.stream()
                .filter(ref -> !current.contains(ref))
                .toList();

        outletService.releaseOutletsFromBeat(previousBeatId, removedOutletRefs);
        outletService.assignOutletsToBeat(savedBeat.getBeatId(), currentOutletRefs);
    }

    @Override
    public BeatsResponse updateBeatStatus(String beatId, BeatsRequest request) {
        Beat beat = beatRepository.findByBeatId(beatId)
                .orElseThrow(()-> new ResourceNotFoundException("Beat Id not found"));
        beat.setBeatStatus(request.getBeatStatus());
        Beat updatedBeat = beatRepository.save(beat);
        return mapToResponse(updatedBeat);
    }

    @Override
    public void deleteBeat(String beatId) {

        Beat beat = beatRepository.findByBeatId(beatId)
                .orElseThrow(
                        ()-> new ResourceNotFoundException("Beat Id not found"));
        // Outlets still pointing at this beat are released first, so none keeps a link to a beat that is gone
        outletService.releaseAllOutletsOfBeat(beat.getBeatId());
        beatRepository.delete(beat);
        removeBeatFromTerritory(beat.getTerritoryId(), beat.getBeatId());
    }

    @Override
    public void requireOutletsAvailableForBeat(String beatId, Collection<String> outletRefs) {
        Map<String, String> taken = outletService.findOutletsInOtherBeats(beatId, outletRefs);
        if (!taken.isEmpty()) {
            String details = taken.entrySet().stream()
                    .map(entry -> entry.getKey() + " (in beat " + entry.getValue() + ")")
                    .collect(Collectors.joining(", "));
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An outlet can belong to only one beat. Already in another beat: " + details
                            + ". Remove it from that beat first.");
        }
    }

    /** Adds a beat code to its territory's beatId list (the list the territory API reads). No-op if already there. */
    private void addBeatToTerritory(String territoryId, String beatCode) {
        if (territoryId == null || beatCode == null) {
            return;
        }
        territoryRepository.findByTerritoryId(territoryId).ifPresent(territory -> {
            List<String> beatIds = territory.getBeatId() != null
                    ? new ArrayList<>(territory.getBeatId())
                    : new ArrayList<>();
            if (beatIds.contains(beatCode)) {
                return;
            }
            beatIds.add(beatCode);
            territory.setBeatId(beatIds);
            territory.setUpdatedAt(Instant.now());
            territoryRepository.save(territory);
        });
    }

    /** Removes a beat code from its territory's beatId list. No-op if it is not there. */
    private void removeBeatFromTerritory(String territoryId, String beatCode) {
        if (territoryId == null || beatCode == null) {
            return;
        }
        territoryRepository.findByTerritoryId(territoryId).ifPresent(territory -> {
            if (territory.getBeatId() == null || !territory.getBeatId().contains(beatCode)) {
                return;
            }
            List<String> beatIds = new ArrayList<>(territory.getBeatId());
            beatIds.removeIf(beatCode::equals);
            territory.setBeatId(beatIds);
            territory.setUpdatedAt(Instant.now());
            territoryRepository.save(territory);
        });
    }

    private BeatsResponse mapToResponse(Beat beat) {
        return mapToResponses(List.of(beat)).get(0);
    }

    /**
     * Maps beats for a response. Outlet refs whose outlet was deleted are left out, so a beat never asks for
     * an outlet that no longer exists. One lookup covers the whole list.
     */
    private List<BeatsResponse> mapToResponses(Collection<Beat> beats) {
        Set<String> refs = new LinkedHashSet<>();
        for (Beat beat : beats) {
            if (beat.getOutletCodes() != null) {
                beat.getOutletCodes().stream().filter(ref -> ref != null).forEach(refs::add);
            }
        }
        Set<String> existing = refs.isEmpty() ? Set.of() : outletService.findExistingOutletRefs(refs);
        return beats.stream()
                .map(beat -> toBeatResponse(beat, existing))
                .toList();
    }

    private BeatsResponse toBeatResponse(Beat beat, Set<String> existingOutletRefs) {
        List<String> outletIds = beat.getOutletCodes() == null
                ? new ArrayList<>()
                : beat.getOutletCodes().stream()
                        .filter(ref -> ref != null && existingOutletRefs.contains(ref))
                        .toList();

        return BeatsResponse.builder()
                .beatId(beat.getBeatId())
                .assignedUserId(beat.getAssignedUserId())
                .userName(beat.getUserName())
                .assignedUserIds(getAssignedUserIds(beat))
                .assignedUserNames(getAssignedUserNames(beat))
                .territoryId(beat.getTerritoryId())
                .beatStatus(beat.getBeatStatus())
                .state(beat.getState())
                .city(beat.getCity())
                .outletIds(outletIds)
                .beatDays(beat.getBeatDays())
                .frequency(beat.getFrequency())
                .createdAt(beat.getCreatedAt())
                .updatedAt(beat.getUpdatedAt())
                .createdBy(beat.getCreatedBy())
                .updatedBy(beat.getUpdatedBy())
                .build();
    }

    private List<String> getAssignedUserNames(Beat beat) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (beat.getAssignedUserNames() != null) {
            beat.getAssignedUserNames().stream()
                    .filter(name -> name != null && !name.isBlank())
                    .forEach(names::add);
        }
        if (names.isEmpty() && beat.getUserName() != null && !beat.getUserName().isBlank()) {
            names.add(beat.getUserName());
        }
        return new ArrayList<>(names);
    }

}
