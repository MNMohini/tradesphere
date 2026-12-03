package com.bnagritech.tradesphere.warehouse.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseResponse;
import com.bnagritech.tradesphere.warehouse.service.WarehouseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Warehouse master data. Anyone logged in can read; only ADMIN and NATIONAL_HEAD can change it. */
@RestController
@RequestMapping("/api/warehouses")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouseService;

    // POST /api/warehouses
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<WarehouseResponse> createWarehouse(
            @Valid @RequestBody WarehouseRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(warehouseService.createWarehouse(request, currentUser));
    }

    // GET /api/warehouses
    @GetMapping
    public ResponseEntity<List<WarehouseResponse>> getWarehouses() {
        return ResponseEntity.ok(warehouseService.getWarehouses());
    }

    // GET /api/warehouses/{warehouseId}
    @GetMapping("/{warehouseId}")
    public ResponseEntity<WarehouseResponse> getWarehouseById(@PathVariable String warehouseId) {
        return ResponseEntity.ok(warehouseService.getWarehouseById(warehouseId));
    }

    // PUT /api/warehouses/{warehouseId}
    @PutMapping("/{warehouseId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<WarehouseResponse> updateWarehouse(
            @PathVariable String warehouseId,
            @Valid @RequestBody WarehouseRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(warehouseService.updateWarehouse(warehouseId, request, currentUser));
    }

    // DELETE /api/warehouses/{warehouseId}
    @DeleteMapping("/{warehouseId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<Void> deleteWarehouse(@PathVariable String warehouseId) {
        warehouseService.deleteWarehouse(warehouseId);
        return ResponseEntity.noContent().build();
    }
}
