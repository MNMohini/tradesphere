package com.bnagritech.tradesphere.outlet.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.beat.repository.BeatRepository;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.common.exception.ResourceNotFoundException;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.order.repository.OrderRepository;
import com.bnagritech.tradesphere.outlet.dto.CreateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.NearByOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.NearByOutletResponse;
import com.bnagritech.tradesphere.outlet.dto.OutletAddressDto;
import com.bnagritech.tradesphere.outlet.dto.OutletLocationDto;
import com.bnagritech.tradesphere.outlet.dto.OutletResponse;
import com.bnagritech.tradesphere.outlet.dto.OutletSearchRequest;
import com.bnagritech.tradesphere.outlet.dto.OutletSummaryResponse;
import com.bnagritech.tradesphere.outlet.dto.UpdateOutletRequest;
import com.bnagritech.tradesphere.outlet.dto.UpdateOutletStatusRequest;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.model.OutletAddress;
import com.bnagritech.tradesphere.outlet.model.OutletStatusHistory;
import com.bnagritech.tradesphere.outlet.repository.OutletDistance;
import com.bnagritech.tradesphere.outlet.repository.OutletFilter;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import com.bnagritech.tradesphere.visit.dto.GeoPointDto;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.model.VisitOutlet;
import com.bnagritech.tradesphere.visit.model.VisitStatusHistory;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutletServiceImpl implements OutletService {

    private static final int DEFAULT_SEARCH_LIMIT = 100;
    private static final int DEFAULT_NEARBY_RADIUS_METERS = 500;
    private static final int DEFAULT_NEARBY_LIMIT = 20;

    // Visits that are still open: their PLANNED outlets are removed when the outlet is deleted
    private static final Set<VisitStatus> OPEN_VISIT_STATUSES = EnumSet.of(VisitStatus.PLANNED, VisitStatus.IN_PROGRESS);

    // Roles that may create outlets
    private static final Set<UserRole> CREATE_ROLES = EnumSet.of(
            UserRole.SUPERVISOR, UserRole.PROMOTER, UserRole.SALES_REPRESENTATIVE, UserRole.ADMIN, UserRole.SALES_OFFICER);

    // Outlets created by these roles are ACTIVE immediately, with no approval step
    private static final Set<UserRole> AUTO_ACTIVE_ROLES = EnumSet.of(
            UserRole.SALES_OFFICER, UserRole.AREA_MANAGER, UserRole.REGIONAL_MANAGER,
            UserRole.NATIONAL_HEAD, UserRole.ADMIN);

    // Roles that may see every outlet in every status
    private static final Set<UserRole> SEE_ALL_ROLES = EnumSet.of(UserRole.ADMIN, UserRole.NATIONAL_HEAD,
            UserRole.REGIONAL_MANAGER, UserRole.SALES_OFFICER, UserRole.AREA_MANAGER);

    // Allowed status changes. Anything not listed is rejected.
    private static final Map<OutletStatus, Set<OutletStatus>> TRANSITIONS = Map.of(
            OutletStatus.PENDING_APPROVAL, EnumSet.of(OutletStatus.ACTIVE, OutletStatus.REJECTED),
            OutletStatus.ACTIVE, EnumSet.of(OutletStatus.INACTIVE, OutletStatus.BLOCKED),
            OutletStatus.INACTIVE, EnumSet.of(OutletStatus.ACTIVE, OutletStatus.BLOCKED),
            OutletStatus.BLOCKED, EnumSet.of(OutletStatus.ACTIVE, OutletStatus.INACTIVE, OutletStatus.PENDING_APPROVAL)
    );

    private final OutletRepository outletRepository;
    private final BeatRepository beatRepository;
    private final VisitRepository visitRepository;
    private final DistributorRepository distributorRepository;
    private final OrderRepository orderRepository;
    private final SequenceGenerator sequenceGenerator;

    // application.properties:  app.outlet.require-approval / app.outlet.duplicate-radius-meters
    // false = every new outlet is ACTIVE at once, whoever creates it
    @Value("${app.outlet.require-approval:true}")
    private boolean requireApproval = true;

    // A new outlet with the same name this close (in meters) to an existing one is treated as a duplicate
    @Value("${app.outlet.duplicate-radius-meters:30}")
    private double duplicateRadiusMeters = 30.0;

    // =====================================================================
    // Create / update / status
    // =====================================================================

    @Override
    public OutletResponse createOutlet(CreateOutletRequest request, User currentUser) {
        if (currentUser == null || !CREATE_ROLES.contains(currentUser.getRole())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Your role cannot create outlets");
        }

        // A retried request carries the same clientOutletId: return the outlet already created
        String clientOutletId = blankToNull(request.getClientOutletId());
        if (clientOutletId != null) {
            Optional<Outlet> existing = outletRepository.findByClientOutletId(clientOutletId);
            if (existing.isPresent()) {
                return toResponse(ownedOrConflict(existing.get(), currentUser));
            }
        }

        String externalCode = blankToNull(request.getExternalCode());
        if (externalCode != null && outletRepository.existsByExternalCode(externalCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "externalCode is already used by another outlet");
        }

        GeoJsonPoint point = toPoint(request.getLocation());
        if (!request.isIgnoreDuplicateWarning()) {
            rejectIfDuplicateNearby(request.getName(), point);
        }

        Instant now = Instant.now();
        OutletStatus status = (!requireApproval || AUTO_ACTIVE_ROLES.contains(currentUser.getRole()))
                ? OutletStatus.ACTIVE
                : OutletStatus.PENDING_APPROVAL;

        // Copy of the creator's ancestors; their managers can then see and approve the outlet
        List<String> userPath = new ArrayList<>();
        if (currentUser.getPath() != null) {
            userPath.addAll(currentUser.getPath());
        }

        String outletCode = blankToNull(request.getOutletCode());
        if (outletCode != null) {
            if (outletRepository.findByOutletCode(outletCode).isPresent()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "outletCode is already used by another outlet");
            }
        } else {
            outletCode = String.format("OUT-%06d", sequenceGenerator.next("OUTLET"));
        }

        Outlet outlet = Outlet.builder()
                .outletCode(outletCode)
                .externalCode(externalCode)
                .clientOutletId(clientOutletId)
                .name(request.getName().trim())
                .ownerName(request.getOwnerName())
                .phoneNumber(request.getPhoneNumber())
                .alternatePhoneNumber(request.getAlternatePhoneNumber())
                .email(request.getEmail())
                .gstNumber(request.getGstNumber())
                .outletImage(request.getOutletImage())
                .type(request.getType())
                .grade(request.getGrade())
                .address(toAddress(request.getAddress()))
                .location(point)
                .locationAccuracyMeters(request.getLocation().getAccuracyMeters())
                .territoryId(request.getTerritoryId())
                .beatId(request.getBeatId())
                .status(status)
                .createdBy(currentUser.getId())
                .createdByName(currentUser.getUsername())
                .userPath(userPath)
                .updatedBy(currentUser.getId())
                .build();

        outlet.getStatusHistory().add(OutletStatusHistory.builder()
                .fromStatus(null)
                .toStatus(status)
                .updatedBy(currentUser.getId())
                .remarks(status == OutletStatus.ACTIVE ? "Outlet created" : "Outlet created, waiting for approval")
                .updatedAt(now)
                .build());

        try {
            return toResponse(outletRepository.save(outlet));
        } catch (DuplicateKeyException e) {
            // Two requests with the same clientOutletId arrived at the same moment
            if (clientOutletId != null) {
                Optional<Outlet> winner = outletRepository.findByClientOutletId(clientOutletId);
                if (winner.isPresent()) {
                    return toResponse(ownedOrConflict(winner.get(), currentUser));
                }
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "An outlet with the same code or externalCode already exists");
        }
    }

    @Override
    public OutletResponse updateOutlet(String outletId, UpdateOutletRequest request, User currentUser) {
        Outlet outlet = loadVisibleOutlet(outletId, currentUser);
        boolean creator = isCreator(outlet, currentUser);
        boolean approver = isApprover(outlet, currentUser);
        require(creator || approver, "You are not allowed to change this outlet");

        // The creator may change sensitive fields only while the outlet is not yet live
        boolean notYetLive = outlet.getStatus() == OutletStatus.PENDING_APPROVAL
                || outlet.getStatus() == OutletStatus.BLOCKED;
        boolean privileged = approver || (creator && notYetLive);
        if (!privileged && touchesPrivilegedFields(request)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only a manager can change location, grade, territory, beat or distributor of a live outlet");
        }

        if (request.getName() != null) {
            if (request.getName().isBlank()) {
                throw badRequest("name cannot be blank");
            }
            outlet.setName(request.getName().trim());
        }



        if (request.getOwnerName() != null) {
            outlet.setOwnerName(request.getOwnerName());
        }
        if (request.getPhoneNumber() != null) {
            outlet.setPhoneNumber(request.getPhoneNumber());
        }
        if (request.getAlternatePhoneNumber() != null) {
            outlet.setAlternatePhoneNumber(request.getAlternatePhoneNumber());
        }
        if (request.getEmail() != null) {
            outlet.setEmail(request.getEmail());
        }
        if (request.getOutletImage() != null) {
            outlet.setOutletImage(request.getOutletImage());
        }
        if (request.getGstNumber() != null) {
            outlet.setGstNumber(request.getGstNumber());
        }
        if (request.getType() != null) {
            outlet.setType(request.getType());
        }
        if (request.getAddress() != null) {
            outlet.setAddress(toAddress(request.getAddress()));
        }

        // Sensitive fields (checked above)
        if (request.getGrade() != null) {
            outlet.setGrade(request.getGrade());
        }
        if (request.getLocation() != null) {
            outlet.setLocation(toPoint(request.getLocation()));
            outlet.setLocationAccuracyMeters(request.getLocation().getAccuracyMeters());
        }
        if (request.getTerritoryId() != null) {
            outlet.setTerritoryId(request.getTerritoryId());
        }
        if (request.getBeatId() != null) {
            if (!request.getBeatId().equals(outlet.getBeatId())) {
                requireNotInAnotherBeat(request.getBeatId(), outlet);
            }
            outlet.setBeatId(request.getBeatId());
        }

        outlet.setUpdatedBy(currentUser.getId());
        try {
            return toResponse(outletRepository.save(outlet));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "externalCode is already used by another outlet");
        }
    }

    @Override
    public OutletResponse updateOutletStatus(String outletId, UpdateOutletStatusRequest request, User currentUser) {
        // Only an admin may change an outlet's status (approve, block, deactivate, reactivate, resubmit)
        require(currentUser != null && currentUser.getRole() == UserRole.ADMIN,
                "Only an admin can change the status of an outlet");

        Outlet outlet = loadVisibleOutlet(outletId, currentUser);

        OutletStatus from = outlet.getStatus();
        OutletStatus to = request.getStatus();
        if (!TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw badRequest("Cannot change an outlet from " + from + " to " + to);
        }

        String reason = blankToNull(request.getRemarks());
        if ((to == OutletStatus.BLOCKED || to == OutletStatus.INACTIVE) && reason == null) {
            throw badRequest("remarks are required when an outlet is " + to);
        }

        outlet.setStatus(to);
        outlet.setStatusReason((to == OutletStatus.BLOCKED || to == OutletStatus.INACTIVE) ? reason : null);
        outlet.setUpdatedBy(currentUser.getId());
        outlet.getStatusHistory().add(OutletStatusHistory.builder()
                .fromStatus(from)
                .toStatus(to)
                .updatedBy(currentUser.getId())
                .remarks(reason)
                .updatedAt(Instant.now())
                .build());

        return toResponse(outletRepository.save(outlet));
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Override
    public OutletResponse getOutletById(String outletId, User currentUser) {
        return toResponse(loadVisibleOutlet(outletId, currentUser));
    }

    @Override
    public OutletResponse getOutletByCode(String outletCode, User currentUser) {
        return outletRepository.findByOutletCode(outletCode)
                .filter(outlet -> canView(outlet, currentUser))
                .map(this::toResponse)
                .orElseThrow(this::notFound);
    }

    @Override
    public List<OutletSummaryResponse> searchOutlets(OutletSearchRequest request, User currentUser) {
        int limit = request.getLimit() != null ? request.getLimit() : DEFAULT_SEARCH_LIMIT;

        OutletFilter filter = new OutletFilter(
                SEE_ALL_ROLES.contains(currentUser.getRole()) ? null : currentUser.getId(),
                request.getKeyword(),
                request.getStatus(),
                request.getType(),
                request.getGrade(),
                request.getBeatId(),
                request.getTerritoryId(),
                request.getCity(),
                request.getPinCode(),
                limit);

        return outletRepository.searchSummaries(filter).stream().map(this::toSummary).toList();
    }

    @Override
    public List<NearByOutletResponse> findNearbyOutlets(NearByOutletRequest request, User currentUser) {
        int radius = request.getRadiusMeters() != null ? request.getRadiusMeters() : DEFAULT_NEARBY_RADIUS_METERS;
        int limit = request.getLimit() != null ? request.getLimit() : DEFAULT_NEARBY_LIMIT;
        GeoJsonPoint center = new GeoJsonPoint(request.getLongitude(), request.getLatitude());

        return outletRepository.findNearby(center, radius, limit, List.of(OutletStatus.ACTIVE)).stream()
                .map(this::toNearby)
                .toList();
    }

    @Override
    public List<OutletSummaryResponse> getOutletsByBeat(String beatId, User currentUser) {
        return outletRepository.findSummariesByBeatIdAndStatus(beatId, OutletStatus.ACTIVE).stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public void deleteOutlet(String outletCode, User currentUser) {
        Outlet outlet = outletRepository.findByOutletCode(outletCode)
                .orElseThrow(this::notFound);

        // Beats, planned visits and distributors list their outlets by Mongo id or outlet code: drop both
        // so nothing keeps a dangling reference. This runs before the outlet is removed, so if it fails
        // part-way the outlet still exists and the delete can simply be retried.
        List<String> refs = new ArrayList<>();
        if (outlet.getId() != null) {
            refs.add(outlet.getId());
        }
        if (outlet.getOutletCode() != null) {
            refs.add(outlet.getOutletCode());
        }
        removeRefsFromBeats(refs);
        removeRefsFromPlannedVisits(refs, currentUser);
        removeRefsFromDistributors(refs, currentUser);

        outletRepository.delete(outlet);
    }

    /**
     * Startup sweep for links left behind by outlets deleted before planned visits and distributors were cleaned
     * on delete. Removes the planned entries and distributor links that point at outlets which no longer exist.
     * A failure is logged and never stops the application from starting.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void removeLinksToDeletedOutlets() {
        try {
            Set<String> referenced = new HashSet<>();
            for (Visit visit : visitRepository.findByStatusIn(OPEN_VISIT_STATUSES)) {
                if (visit.getOutletCodes() != null) {
                    referenced.addAll(visit.getOutletCodes());
                }
            }
            for (Distributor distributor : distributorRepository.findAll()) {
                if (distributor.getAssociatedOutlets() != null) {
                    referenced.addAll(distributor.getAssociatedOutlets());
                }
            }
            referenced.remove(null);

            Set<String> existing = findExistingOutletRefs(referenced);
            List<String> gone = referenced.stream().filter(ref -> !existing.contains(ref)).toList();
            if (gone.isEmpty()) {
                return;
            }
            removeRefsFromPlannedVisits(gone, null);
            removeRefsFromDistributors(gone, null);
            log.info("Removed links to {} deleted outlet(s) from planned visits and distributors: {}", gone.size(), gone);
        } catch (RuntimeException e) {
            log.warn("Could not remove links to deleted outlets: {}", e.getMessage());
        }
    }

    /**
     * Startup sweep for outlets left pointing at a beat that was deleted before the delete released its outlets.
     * Clears their beatId, so outlet details stop showing a beat that no longer exists.
     * A failure is logged and never stops the application from starting.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void removeBeatLinksToDeletedBeats() {
        try {
            Set<String> existingBeatIds = beatRepository.findAll().stream()
                    .map(Beat::getBeatId)
                    .filter(beatId -> beatId != null)
                    .collect(Collectors.toSet());
            List<Outlet> orphaned = outletRepository.findByBeatIdNotNull().stream()
                    .filter(outlet -> !existingBeatIds.contains(outlet.getBeatId()))
                    .toList();
            if (orphaned.isEmpty()) {
                return;
            }
            orphaned.forEach(outlet -> outlet.setBeatId(null));
            outletRepository.saveAll(orphaned);
            log.info("Cleared the beat link of {} outlet(s) whose beat no longer exists", orphaned.size());
        } catch (RuntimeException e) {
            log.warn("Could not clear beat links to deleted beats: {}", e.getMessage());
        }
    }

    @Override
    public List<OutletSummaryResponse> getAllOutlets() {
        return outletRepository.findAllSummaries()
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public List<OutletAddress> searchByCity(String city) {
        List<Outlet> outlets = outletRepository.findByAddressCityIgnoreCase(city);
        if (outlets.isEmpty()){
            throw new ResourceNotFoundException("No city is exists");
        }

        return outlets
                .stream()
                .map(Outlet::getAddress)
                .filter(address -> address != null)
                .map(this::toAddress)
                .toList();
    }

    @Override
    public List<OutletAddress> searchByState(String state) {
        List<Outlet> outlets = outletRepository.findByAddressStateIgnoreCase(state);
        if (outlets.isEmpty()){
            throw new ResourceNotFoundException("No state is exists");
        }

        return outlets
                .stream()
                .map(Outlet::getAddress)
                .filter(address -> address != null)
                .map(this::toAddress)
                .toList();
    }

    // =====================================================================
    // Beat links (outlet.beatId follows the beat's outlet list)
    // =====================================================================

    @Override
    public void assignOutletsToBeat(String beatId, Collection<String> outletRefs) {
        List<String> refs = cleanRefs(outletRefs);
        if (blankToNull(beatId) == null || refs.isEmpty()) {
            return;
        }

        List<Outlet> changed = new ArrayList<>();
        for (Outlet outlet : outletRepository.findByIdInOrOutletCodeIn(refs, refs)) {
            if (!beatId.equals(outlet.getBeatId())) {
                outlet.setBeatId(beatId);
                changed.add(outlet);
            }
        }
        if (!changed.isEmpty()) {
            outletRepository.saveAll(changed);
        }
    }

    @Override
    public void releaseOutletsFromBeat(String beatId, Collection<String> outletRefs) {
        List<String> refs = cleanRefs(outletRefs);
        if (blankToNull(beatId) == null || refs.isEmpty()) {
            return;
        }

        List<Outlet> changed = new ArrayList<>();
        for (Outlet outlet : outletRepository.findByIdInOrOutletCodeIn(refs, refs)) {
            // Only clear outlets that still point at this beat; an outlet moved to another beat keeps its link
            if (beatId.equals(outlet.getBeatId())) {
                outlet.setBeatId(null);
                changed.add(outlet);
            }
        }
        if (!changed.isEmpty()) {
            outletRepository.saveAll(changed);
        }
    }

    @Override
    public void releaseAllOutletsOfBeat(String beatId) {
        if (blankToNull(beatId) == null) {
            return;
        }
        List<Outlet> changed = outletRepository.findByBeatId(beatId);
        if (changed.isEmpty()) {
            return;
        }
        changed.forEach(outlet -> outlet.setBeatId(null));
        outletRepository.saveAll(changed);
    }

    @Override
    public Set<String> findExistingOutletRefs(Collection<String> outletRefs) {
        List<String> refs = cleanRefs(outletRefs);
        if (refs.isEmpty()) {
            return Set.of();
        }

        Set<String> existing = new HashSet<>();
        for (Outlet outlet : outletRepository.findIdAndOutletCodeOnly(refs, refs)) {
            if (outlet.getId() != null) {
                existing.add(outlet.getId());
            }
            if (outlet.getOutletCode() != null) {
                existing.add(outlet.getOutletCode());
            }
        }
        return existing;
    }

    @Override
    public Map<String, String> findOutletsInOtherBeats(String beatId, Collection<String> outletRefs) {
        Map<String, String> taken = new LinkedHashMap<>();
        List<String> refs = cleanRefs(outletRefs);
        if (refs.isEmpty()) {
            return taken;
        }

        List<Outlet> outlets = outletRepository.findByIdInOrOutletCodeIn(refs, refs);
        // An outlet's own beatId says which beat it is in, but only while that beat exists: deleting a beat does
        // not clear its outlets, and a leftover beatId must not block the outlet from joining another beat
        Set<String> otherBeatIds = new HashSet<>();
        for (Outlet outlet : outlets) {
            if (outlet.getBeatId() != null && !outlet.getBeatId().equals(beatId)) {
                otherBeatIds.add(outlet.getBeatId());
            }
        }
        if (!otherBeatIds.isEmpty()) {
            Set<String> existingBeatIds = beatRepository.findByBeatIdIn(otherBeatIds).stream()
                    .map(Beat::getBeatId).collect(Collectors.toSet());
            for (Outlet outlet : outlets) {
                if (outlet.getBeatId() != null && !outlet.getBeatId().equals(beatId)
                        && existingBeatIds.contains(outlet.getBeatId())) {
                    taken.put(outletLabel(outlet), outlet.getBeatId());
                }
            }
        }

        // A beat that lists the outlet counts too, in case the outlet's own beatId was never set
        Set<String> keys = new HashSet<>();
        for (Outlet outlet : outlets) {
            if (outlet.getId() != null) keys.add(outlet.getId());
            if (outlet.getOutletCode() != null) keys.add(outlet.getOutletCode());
        }
        if (!keys.isEmpty()) {
            for (Beat beat : beatRepository.findByOutletCodesIn(keys)) {
                if (beat.getOutletCodes() == null || beatId != null && beatId.equals(beat.getBeatId())) {
                    continue;
                }
                for (Outlet outlet : outlets) {
                    if (beat.getOutletCodes().contains(outlet.getId())
                            || beat.getOutletCodes().contains(outlet.getOutletCode())) {
                        taken.putIfAbsent(outletLabel(outlet), beat.getBeatId());
                    }
                }
            }
        }
        return taken;
    }

    /** Removes the given outlet refs from every beat that lists them (used when an outlet is deleted). */
    private void removeRefsFromBeats(List<String> refs) {
        if (refs.isEmpty()) {
            return;
        }

        List<Beat> beats = beatRepository.findByOutletCodesIn(refs);
        for (Beat beat : beats) {
            List<String> remaining = beat.getOutletCodes().stream()
                    .filter(ref -> !refs.contains(ref))
                    .toList();
            beat.setOutletCodes(new ArrayList<>(remaining));
        }
        if (!beats.isEmpty()) {
            beatRepository.saveAll(beats);
        }
    }

    /**
     * Takes the outlet out of planned visits. Only entries still PLANNED are removed, so visits already checked
     * in or completed keep their history. A visit left with no outlets is deleted; if it already has orders it
     * is cancelled instead, so those orders keep their visit.
     */
    private void removeRefsFromPlannedVisits(List<String> refs, User currentUser) {
        if (refs.isEmpty()) {
            return;
        }
        String by = currentUser != null ? currentUser.getId() : "system";
        Instant now = Instant.now();
        List<Visit> toSave = new ArrayList<>();
        List<Visit> toDelete = new ArrayList<>();

        for (Visit visit : visitRepository.findByOutletCodesIn(refs)) {
            if (!OPEN_VISIT_STATUSES.contains(visit.getStatus())) {
                continue;
            }
            boolean removedEntry = visit.getOutletVisits().removeIf(
                    o -> o.getStatus() == VisitStatus.PLANNED && refs.contains(o.getOutletCode()));

            // outletCodes follows the outlet entries: drop a code only when no entry of the visit still uses it
            Set<String> stillListed = visit.getOutletVisits().stream()
                    .map(VisitOutlet::getOutletCode)
                    .collect(Collectors.toSet());
            boolean removedCode = visit.getOutletCodes().removeIf(
                    code -> refs.contains(code) && !stillListed.contains(code));

            if (!removedEntry && !removedCode) {
                continue;
            }
            if (visit.getStatus() == VisitStatus.PLANNED
                    && visit.getOutletCodes().isEmpty() && visit.getOutletVisits().isEmpty()) {
                if (orderRepository.existsByVisitId(visit.getVisitId())) {
                    String reason = "Outlet was deleted";
                    visit.setStatus(VisitStatus.CANCELLED);
                    visit.setCancellationReason(reason);
                    visit.getStatusHistory().add(VisitStatusHistory.builder()
                            .fromStatus(VisitStatus.PLANNED)
                            .toStatus(VisitStatus.CANCELLED)
                            .updatedBy(by)
                            .remarks(reason)
                            .updatedAt(now)
                            .build());
                    visit.setUpdatedBy(by);
                    toSave.add(visit);
                } else {
                    toDelete.add(visit);
                }
            } else {
                visit.setUpdatedBy(by);
                toSave.add(visit);
            }
        }

        if (!toDelete.isEmpty()) {
            visitRepository.deleteAll(toDelete);
        }
        if (!toSave.isEmpty()) {
            visitRepository.saveAll(toSave);
        }
    }

    /** Removes the given outlet refs from every distributor that serves them (used when an outlet is deleted). */
    private void removeRefsFromDistributors(List<String> refs, User currentUser) {
        if (refs.isEmpty()) {
            return;
        }
        List<Distributor> distributors = distributorRepository.findByAssociatedOutletsIn(refs);
        if (distributors.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        for (Distributor distributor : distributors) {
            List<String> remaining = distributor.getAssociatedOutlets().stream()
                    .filter(ref -> !refs.contains(ref))
                    .toList();
            distributor.setAssociatedOutlets(new ArrayList<>(remaining));
            distributor.setUpdatedAt(now);
            distributor.setUpdatedBy(currentUser != null ? currentUser.getUsername() : "system");
        }
        distributorRepository.saveAll(distributors);
    }

    private List<String> cleanRefs(Collection<String> refs) {
        if (refs == null) {
            return List.of();
        }
        return refs.stream()
                .map(this::blankToNull)
                .filter(ref -> ref != null)
                .distinct()
                .toList();
    }

    // =====================================================================
    // Rules and permissions
    // =====================================================================

    /** Stops the same shop being entered twice: same name, very close to an existing outlet. */
    private void rejectIfDuplicateNearby(String name, GeoJsonPoint point) {
        String wanted = normalizeName(name);
        List<OutletStatus> considered = List.of(
                OutletStatus.PENDING_APPROVAL, OutletStatus.ACTIVE, OutletStatus.INACTIVE);

        for (OutletDistance near : outletRepository.findNearby(point, duplicateRadiusMeters, 20, considered)) {
            if (normalizeName(near.outlet().getName()).equals(wanted)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, String.format(
                        "An outlet with the same name already exists %.0f m away (%s). "
                                + "If this is a different shop, send ignoreDuplicateWarning=true.",
                        near.distanceMeters(), near.outlet().getOutletCode()));
            }
        }
    }

    private boolean touchesPrivilegedFields(UpdateOutletRequest r) {
        return r.getGrade() != null || r.getLocation() != null || r.getTerritoryId() != null
                || r.getBeatId() != null;
    }

    private boolean isCreator(Outlet outlet, User user) {
        return user.getId().equals(outlet.getCreatedBy());
    }

    /** A manager above the creator: in the creator's hierarchy path, or admin / national head. */
    private boolean isApprover(Outlet outlet, User user) {
        if (isCreator(outlet, user)) {
            return false;
        }
        if (SEE_ALL_ROLES.contains(user.getRole())) {
            return true;
        }
        return outlet.getUserPath() != null && outlet.getUserPath().contains(user.getId());
    }

    /** ACTIVE outlets are visible to everyone; other statuses only to the creator and managers. */
    private boolean canView(Outlet outlet, User user) {
        return outlet.getStatus() == OutletStatus.ACTIVE || isCreator(outlet, user) || isApprover(outlet, user);
    }

    /** Hidden outlets look like missing outlets (404), so their existence is not revealed. */
    private Outlet loadVisibleOutlet(String outletId, User user) {
        return outletRepository.findById(outletId)
                .filter(outlet -> canView(outlet, user))
                .orElseThrow(this::notFound);
    }

    /** An outlet can belong to only one beat: refuse to move it while it is still in another beat. */
    private void requireNotInAnotherBeat(String beatId, Outlet outlet) {
        Map<String, String> taken = findOutletsInOtherBeats(beatId, List.of(outlet.getId()));
        if (!taken.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An outlet can belong to only one beat. "
                    + outletLabel(outlet) + " is already in beat " + taken.values().iterator().next()
                    + ". Remove it from that beat first.");
        }
    }

    private String outletLabel(Outlet outlet) {
        return outlet.getOutletCode() != null ? outlet.getOutletCode() : outlet.getId();
    }

    private Outlet ownedOrConflict(Outlet outlet, User user) {
        if (!isCreator(outlet, user)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "clientOutletId is already used by another user");
        }
        return outlet;
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
        }
    }

    // =====================================================================
    // Mapping
    // =====================================================================

    private OutletResponse toResponse(Outlet o) {
        return OutletResponse.builder()
                .id(o.getId())
                .outletCode(o.getOutletCode())
                .externalCode(o.getExternalCode())
                .name(o.getName())
                .ownerName(o.getOwnerName())
                .phoneNumber(o.getPhoneNumber())
                .alternatePhoneNumber(o.getAlternatePhoneNumber())
                .email(o.getEmail())
                .outletImage(o.getOutletImage())
                .gstNumber(o.getGstNumber())
                .type(o.getType())
                .grade(o.getGrade())
                .address(toAddressDto(o.getAddress()))
                .location(toLocationDto(o.getLocation(), o.getLocationAccuracyMeters()))
                .territoryId(o.getTerritoryId())
                .beatId(o.getBeatId())
                .status(o.getStatus())
                .statusReason(o.getStatusReason())
                .statusHistory(o.getStatusHistory())
                .createdBy(o.getCreatedBy())
                .createdByName(o.getCreatedByName())
                .createdAt(o.getCreatedAt())
                .updatedAt(o.getUpdatedAt())
                .build();
    }

    private OutletSummaryResponse toSummary(Outlet o) {
        return OutletSummaryResponse.builder()
                .id(o.getId())
                .outletCode(o.getOutletCode())
                .name(o.getName())
                .ownerName(o.getOwnerName())
                .phoneNumber(o.getPhoneNumber())
                .type(o.getType())
                .grade(o.getGrade())
                .city(o.getAddress() != null ? o.getAddress().getCity() : null)
                .state(o.getAddress() != null ? o.getAddress().getState() : null)
                .territoryId(o.getTerritoryId())
                .pinCode(o.getAddress() != null ? o.getAddress().getPinCode() : null)
                .beatId(o.getBeatId())
                .status(o.getStatus())
                .location(toLocationDto(o.getLocation(), null))
                .build();
    }

    private NearByOutletResponse toNearby(OutletDistance d) {
        Outlet o = d.outlet();
        return NearByOutletResponse.builder()
                .id(o.getId())
                .outletCode(o.getOutletCode())
                .name(o.getName())
                .phoneNumber(o.getPhoneNumber())
                .type(o.getType())
                .addressLine(o.getAddress() != null ? o.getAddress().getAddress() : null)
                .location(toLocationDto(o.getLocation(), null))
                .distanceMeters(Math.round(d.distanceMeters() * 10.0) / 10.0)
                .build();
    }

    private OutletAddress toAddress(OutletAddressDto dto) {
        return OutletAddress.builder()
                .address(dto.getAddress())
                .area(dto.getArea())
                .city(dto.getCity())
                .state(dto.getState())
                .pinCode(dto.getPinCode())
                .landmark(dto.getLandmark())
                .coordinate(dto.getCoordinate())
                .build();
    }

    private OutletAddress toAddress(OutletAddress dto) {
        return OutletAddress.builder()
                .address(dto.getAddress())
                .area(dto.getArea())
                .city(dto.getCity())
                .state(dto.getState())
                .pinCode(dto.getPinCode())
                .landmark(dto.getLandmark())
                .coordinate(dto.getCoordinate())
                .build();
    }

    private OutletAddressDto toAddressDto(OutletAddress a) {
        if (a == null) {
            return null;
        }
        return OutletAddressDto.builder()
                .address(a.getAddress())
                .area(a.getArea())
                .city(a.getCity())
                .state(a.getState())
                .pinCode(a.getPinCode())
                .landmark(a.getLandmark())
                .build();
    }

    // GeoJSON stores longitude first (x), then latitude (y)
    private GeoJsonPoint toPoint(OutletLocationDto dto) {
        return new GeoJsonPoint(dto.getLongitude(), dto.getLatitude());
    }

    private OutletLocationDto toLocationDto(GeoJsonPoint point, Double accuracyMeters) {
        if (point == null) {
            return null;
        }
        return OutletLocationDto.builder()
                .latitude(point.getY())
                .longitude(point.getX())
                .accuracyMeters(accuracyMeters)
                .build();
    }

    // =====================================================================
    // Small helpers
    // =====================================================================

    private String normalizeName(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Outlet not found");
    }
}
