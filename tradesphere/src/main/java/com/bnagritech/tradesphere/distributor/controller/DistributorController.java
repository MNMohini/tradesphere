package com.bnagritech.tradesphere.distributor.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.dto.DistributorResponse;
import com.bnagritech.tradesphere.distributor.service.DistributorService;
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

/** Distributor master data. Anyone logged in can read; only ADMIN and NATIONAL_HEAD can change it. */
@RestController
@RequestMapping("/api/distributors")
@RequiredArgsConstructor
public class DistributorController {

    private final DistributorService distributorService;

    // POST /api/distributors
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<DistributorResponse> createDistributor(
            @Valid @RequestBody DistributorRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(distributorService.createDistributor(request, currentUser));
    }

    // GET /api/distributors
    @GetMapping
    public ResponseEntity<List<DistributorResponse>> getDistributors() {
        return ResponseEntity.ok(distributorService.getDistributors());
    }

    // GET /api/distributors/{distributorId}
    @GetMapping("/{distributorId}")
    public ResponseEntity<DistributorResponse> getDistributorById(@PathVariable String distributorId) {
        return ResponseEntity.ok(distributorService.getDistributorById(distributorId));
    }

    // PUT /api/distributors/{distributorId}
    @PutMapping("/{distributorId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<DistributorResponse> updateDistributor(
            @PathVariable String distributorId,
            @Valid @RequestBody DistributorRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(distributorService.updateDistributor(distributorId, request, currentUser));
    }

    // DELETE /api/distributors/{distributorId}
    @DeleteMapping("/{distributorId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<Void> deleteDistributor(@PathVariable String distributorId) {
        distributorService.deleteDistributor(distributorId);
        return ResponseEntity.noContent().build();
    }
}
