package com.bnagritech.tradesphere.warehouse.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.distributor.repository.DistributorRepository;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseResponse;
import com.bnagritech.tradesphere.warehouse.model.Warehouse;
import com.bnagritech.tradesphere.warehouse.repository.WarehouseRepository;
import com.bnagritech.tradesphere.warehouse.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class WarehouseServiceImpl implements WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final DistributorRepository distributorRepository;

    @Override
    public WarehouseResponse createWarehouse(WarehouseRequest request, User actor) {
        String warehouseId = requireCode(request.getWarehouseId());
        String warehouseName = requireName(request.getWarehouseName());

        if (warehouseRepository.existsByWarehouseId(warehouseId)) {
            throw conflict("Warehouse ID already exists: " + warehouseId);
        }
        if (warehouseRepository.existsByWarehouseNameIgnoreCase(warehouseName)) {
            throw conflict("Warehouse name already exists: " + warehouseName);
        }

        Instant now = Instant.now();
        Warehouse warehouse = Warehouse.builder()
                .warehouseId(warehouseId)
                .warehouseName(warehouseName)
                .address(clean(request.getAddress()))
                .city(request.getCity())
                .territoryId(request.getTerritoryId())
                .state(request.getState())
                .associatedDistributors(validateDistributors(request.getAssociatedDistributors()))
                .createdAt(now)
                .updatedAt(now)
                .createdBy(actor.getUsername())
                .updatedBy(actor.getUsername())
                .build();

        try {
            return toResponse(warehouseRepository.save(warehouse));
        } catch (DuplicateKeyException e) {
            // Two requests with the same warehouseId arrived at the same moment
            throw conflict("Warehouse ID already exists: " + warehouseId);
        }
    }

    @Override
    public List<WarehouseResponse> getWarehouses() {
        return warehouseRepository.findAll().stream()
                .sorted(Comparator.comparing(Warehouse::getWarehouseName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public WarehouseResponse getWarehouseById(String warehouseId) {
        return toResponse(load(warehouseId));
    }

    @Override
    public WarehouseResponse updateWarehouse(String warehouseId, WarehouseRequest request, User actor) {
        Warehouse warehouse = load(warehouseId);

        if (request.getWarehouseId() != null
                && !request.getWarehouseId().trim().toUpperCase(Locale.ROOT).equals(warehouse.getWarehouseId())) {
            throw badRequest("warehouseId cannot be changed");
        }

        String name = requireName(request.getWarehouseName());
        if (!name.equalsIgnoreCase(warehouse.getWarehouseName())
                && warehouseRepository.existsByWarehouseNameIgnoreCaseAndIdNot(name, warehouse.getId())) {
            throw conflict("Warehouse name already exists: " + name);
        }

        warehouse.setWarehouseName(name);
        if (request.getAddress() != null) {
            warehouse.setAddress(clean(request.getAddress()));
        }
        if (request.getAssociatedDistributors() != null) {
            warehouse.setAssociatedDistributors(validateDistributors(request.getAssociatedDistributors()));
        }
        warehouse.setUpdatedAt(Instant.now());
        warehouse.setUpdatedBy(actor.getUsername());

        return toResponse(warehouseRepository.save(warehouse));
    }

    @Override
    public void deleteWarehouse(String warehouseId) {
        warehouseRepository.delete(load(warehouseId));
    }

    private Warehouse load(String warehouseId) {
        return warehouseRepository.findByWarehouseId(warehouseId.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Warehouse not found: " + warehouseId));
    }

    /**
     * Every distributor ID must match an existing distributor. IDs are stored in capitals, so they are
     * matched in capitals. Duplicates are dropped and the order is kept.
     */
    private List<String> validateDistributors(List<String> distributorIds) {
        List<String> result = new ArrayList<>();
        if (distributorIds == null) {
            return result;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : distributorIds) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String id = raw.trim().toUpperCase(Locale.ROOT);
            if (!unique.add(id)) {
                continue;
            }
            if (distributorRepository.findByDistributorId(id).isEmpty()) {
                throw badRequest("Distributor not found: " + id);
            }
            result.add(id);
        }
        return result;
    }

    private static String requireCode(String warehouseId) {
        if (warehouseId == null || warehouseId.isBlank()) {
            throw badRequest("warehouseId is required");
        }
        return warehouseId.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireName(String warehouseName) {
        if (warehouseName == null || warehouseName.isBlank()) {
            throw badRequest("warehouseName is required");
        }
        return warehouseName.trim();
    }

    /** Trims the text; a blank value is stored as null. */
    private static String clean(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private WarehouseResponse toResponse(Warehouse warehouse) {
        return WarehouseResponse.builder()
                .id(warehouse.getId())
                .warehouseId(warehouse.getWarehouseId())
                .warehouseName(warehouse.getWarehouseName())
                .territoryId(warehouse.getTerritoryId())
                .address(warehouse.getAddress())
                .state(warehouse.getState())
                .city(warehouse.getCity())
                .associatedDistributors(warehouse.getAssociatedDistributors() != null
                        ? new ArrayList<>(warehouse.getAssociatedDistributors())
                        : new ArrayList<>())
                .createdAt(warehouse.getCreatedAt())
                .updatedAt(warehouse.getUpdatedAt())
                .createdBy(warehouse.getCreatedBy())
                .updatedBy(warehouse.getUpdatedBy())
                .build();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
