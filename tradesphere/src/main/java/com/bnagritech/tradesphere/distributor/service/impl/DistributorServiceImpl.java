package com.bnagritech.tradesphere.distributor.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.dto.DistributorResponse;
import com.bnagritech.tradesphere.distributor.model.Distributor;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.distributor.service.DistributorService;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DistributorServiceImpl implements DistributorService {

    private final DistributorRepository distributorRepository;
    private final OutletRepository outletRepository;

    @Override
    public DistributorResponse createDistributor(DistributorRequest request, User actor) {
        String distributorId = requireCode(request.getDistributorId());
        String distributorName = requireName(request.getDistributorName());

        if (distributorRepository.existsByDistributorId(distributorId)) {
            throw conflict("Distributor ID already exists: " + distributorId);
        }
        if (distributorRepository.existsByDistributorNameIgnoreCase(distributorName)) {
            throw conflict("Distributor name already exists: " + distributorName);
        }

        List<String> outlets = validateOutlets(request.getAssociatedOutlets());
        requireOutletsAvailable(distributorId, outlets);

        Instant now = Instant.now();
        Distributor distributor = Distributor.builder()
                .distributorId(distributorId)
                .distributorName(distributorName)
                .address(clean(request.getAddress()))
                .territoryId(clean(request.getTerritoryId()))
                .state(request.getState())
                .city(request.getCity())
                .associatedOutlets(outlets)
                .createdAt(now)
                .updatedAt(now)
                .createdBy(actor.getUsername())
                .updatedBy(actor.getUsername())
                .build();

        try {
            return toResponse(distributorRepository.save(distributor));
        } catch (DuplicateKeyException e) {
            // Two requests with the same distributorId arrived at the same moment
            throw conflict("Distributor ID already exists: " + distributorId);
        }
    }

    @Override
    public List<DistributorResponse> getDistributors() {
        return distributorRepository.findAll().stream()
                .sorted(Comparator.comparing(Distributor::getDistributorName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public DistributorResponse getDistributorById(String distributorId) {
        return toResponse(load(distributorId));
    }

    @Override
    public List<DistributorResponse> searchByCity(String city) {
        return List.of();
    }

    @Override
    public List<DistributorResponse> searchByState(String state) {
        return List.of();
    }


    @Override
    public DistributorResponse updateDistributor(String distributorId, DistributorRequest request, User actor) {
        Distributor distributor = load(distributorId);

        if (request.getDistributorId() != null
                && !request.getDistributorId().trim().toUpperCase(Locale.ROOT).equals(distributor.getDistributorId())) {
            throw badRequest("distributorId cannot be changed");
        }

        String name = requireName(request.getDistributorName());
        if (!name.equalsIgnoreCase(distributor.getDistributorName())
                && distributorRepository.existsByDistributorNameIgnoreCaseAndIdNot(name, distributor.getId())) {
            throw conflict("Distributor name already exists: " + name);
        }

        distributor.setDistributorName(name);
        if (request.getAddress() != null) {
            distributor.setAddress(clean(request.getAddress()));
        }
        if (request.getAssociatedOutlets() != null) {
            List<String> outlets = validateOutlets(request.getAssociatedOutlets());
            // Only outlets being added are checked; the ones this distributor already serves stay as they are
            Set<String> current = new HashSet<>(distributor.getAssociatedOutlets() != null
                    ? distributor.getAssociatedOutlets()
                    : List.of());
            requireOutletsAvailable(distributor.getDistributorId(),
                    outlets.stream().filter(code -> !current.contains(code)).toList());
            distributor.setAssociatedOutlets(outlets);
        }
        distributor.setUpdatedAt(Instant.now());
        distributor.setUpdatedBy(actor.getUsername());

        return toResponse(distributorRepository.save(distributor));
    }

    @Override
    public void deleteDistributor(String distributorId) {
        distributorRepository.delete(load(distributorId));
    }

    @Override
    public void requireOutletsAvailable(String distributorId, Collection<String> outletCodes) {
        List<String> wanted = outletCodes == null ? List.of() : outletCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (wanted.isEmpty()) {
            return;
        }

        Map<String, String> taken = new LinkedHashMap<>();
        for (Distributor other : distributorRepository.findByAssociatedOutletsIn(wanted)) {
            if (distributorId != null && distributorId.equals(other.getDistributorId())) {
                continue;
            }
            if (other.getAssociatedOutlets() == null) {
                continue;
            }
            for (String code : other.getAssociatedOutlets()) {
                if (wanted.contains(code)) {
                    taken.putIfAbsent(code, other.getDistributorId());
                }
            }
        }
        if (!taken.isEmpty()) {
            String details = taken.entrySet().stream()
                    .map(entry -> entry.getKey() + " (with distributor " + entry.getValue() + ")")
                    .collect(Collectors.joining(", "));
            throw conflict("An outlet can belong to only one distributor. Already with another distributor: "
                    + details + ". Remove it from that distributor first.");
        }
    }

    private Distributor load(String distributorId) {
        return distributorRepository.findByDistributorId(distributorId.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Distributor not found: " + distributorId));
    }

    /** Every outlet code must match an existing outlet. Duplicates are dropped and the order is kept. */
    private List<String> validateOutlets(List<String> outletCodes) {
        List<String> result = new ArrayList<>();
        if (outletCodes == null) {
            return result;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : outletCodes) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String code = raw.trim();
            if (!unique.add(code)) {
                continue;
            }
            if (outletRepository.findByOutletCode(code).isEmpty()) {
                throw badRequest("Outlet not found: " + code);
            }
            result.add(code);
        }
        return result;
    }

    private static String requireCode(String distributorId) {
        if (distributorId == null || distributorId.isBlank()) {
            throw badRequest("distributorId is required");
        }
        return distributorId.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireName(String distributorName) {
        if (distributorName == null || distributorName.isBlank()) {
            throw badRequest("distributorName is required");
        }
        return distributorName.trim();
    }

    /** Trims the text; a blank value is stored as null. */
    private static String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private DistributorResponse toResponse(Distributor distributor) {
        return DistributorResponse.builder()
                .id(distributor.getId())
                .distributorId(distributor.getDistributorId())
                .distributorName(distributor.getDistributorName())
                .address(distributor.getAddress())
                .territoryId(distributor.getTerritoryId())
                .state(distributor.getState())
                .city(distributor.getCity())
                .associatedOutlets(distributor.getAssociatedOutlets() != null
                        ? new ArrayList<>(distributor.getAssociatedOutlets())
                        : new ArrayList<>())
                .createdAt(distributor.getCreatedAt())
                .updatedAt(distributor.getUpdatedAt())
                .createdBy(distributor.getCreatedBy())
                .updatedBy(distributor.getUpdatedBy())
                .build();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
