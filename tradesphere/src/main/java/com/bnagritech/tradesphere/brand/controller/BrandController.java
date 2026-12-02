package com.bnagritech.tradesphere.brand.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.brand.dto.BrandRequest;
import com.bnagritech.tradesphere.brand.dto.BrandResponse;
import com.bnagritech.tradesphere.brand.service.BrandService;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Brand master data. Anyone logged in can read; only ADMIN and NATIONAL_HEAD can change it. */
@RestController
@RequestMapping("/api/brands")
@RequiredArgsConstructor
public class BrandController {

    private final BrandService brandService;

    // POST /api/brands
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<BrandResponse> createBrand(
            @Valid @RequestBody BrandRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(brandService.createBrand(request, currentUser));
    }

    // GET /api/brands?status=ACTIVE
    @GetMapping
    public ResponseEntity<List<BrandResponse>> getBrands(
            @RequestParam(required = false) ActiveStatus status) {
        return ResponseEntity.ok(brandService.getBrands(status));
    }

    // GET /api/brands/{brandId}
    @GetMapping("/{brandId}")
    public ResponseEntity<BrandResponse> getBrandById(@PathVariable String brandId) {
        return ResponseEntity.ok(brandService.getBrandById(brandId));
    }

    // PUT /api/brands/{brandId}
    @PutMapping("/{brandId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<BrandResponse> updateBrand(
            @PathVariable String brandId,
            @Valid @RequestBody BrandRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(brandService.updateBrand(brandId, request, currentUser));
    }

    // DELETE /api/brands/{brandId}
    @DeleteMapping("/{brandId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<Void> deleteBrand(@PathVariable String brandId) {
        brandService.deleteBrand(brandId);
        return ResponseEntity.noContent().build();
    }
}
