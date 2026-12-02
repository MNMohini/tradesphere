package com.bnagritech.tradesphere.packaging.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.packaging.dto.PackagingRequest;
import com.bnagritech.tradesphere.packaging.dto.PackagingResponse;
import com.bnagritech.tradesphere.packaging.service.PackagingService;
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

/** Packaging master data. Anyone logged in can read; only ADMIN and NATIONAL_HEAD can change it. */
@RestController
@RequestMapping("/api/packagings")
@RequiredArgsConstructor
public class PackagingController {

    private final PackagingService packagingService;

    // POST /api/packagings
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<PackagingResponse> createPackaging(
            @Valid @RequestBody PackagingRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(packagingService.createPackaging(request, currentUser));
    }

    // GET /api/packagings
    @GetMapping
    public ResponseEntity<List<PackagingResponse>> getPackagings() {
        return ResponseEntity.ok(packagingService.getPackagings());
    }

    // GET /api/packagings/{id}
    @GetMapping("/{id}")
    public ResponseEntity<PackagingResponse> getPackagingById(@PathVariable String id) {
        return ResponseEntity.ok(packagingService.getPackagingById(id));
    }

    // PUT /api/packagings/{id}
    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<PackagingResponse> updatePackaging(
            @PathVariable String id,
            @Valid @RequestBody PackagingRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(packagingService.updatePackaging(id, request, currentUser));
    }

    // DELETE /api/packagings/{id}
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<Void> deletePackaging(@PathVariable String id) {
        packagingService.deletePackaging(id);
        return ResponseEntity.noContent().build();
    }
}
