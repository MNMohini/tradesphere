package com.bnagritech.tradesphere.outlet.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.dto.BeatsResponse;
import com.bnagritech.tradesphere.outlet.dto.*;
import com.bnagritech.tradesphere.outlet.model.OutletAddress;
import com.bnagritech.tradesphere.outlet.service.OutletService;
import jakarta.mail.Address;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/outlets")
@RequiredArgsConstructor
public class OutletController {

    private final OutletService outletService;

    // POST /api/outlets
    @PostMapping("/create")
    public ResponseEntity<OutletResponse> createOutlet(
            @Valid @RequestBody CreateOutletRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(outletService.createOutlet(request, currentUser));
    }

    // GET /api/outlets?keyword=Sharma&city=Delhi&status=ACTIVE&limit=50
    @GetMapping("/search")
    public ResponseEntity<List<OutletSummaryResponse>> searchOutlets(
            @Valid @ModelAttribute OutletSearchRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.searchOutlets(request, currentUser));
    }

    // GET /api/outlets/nearby?latitude=28.6139&longitude=77.2090&radiusMeters=500
    @GetMapping("/nearby")
    public ResponseEntity<List<NearByOutletResponse>> findNearbyOutlets(
            @Valid @ModelAttribute NearByOutletRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.findNearbyOutlets(request, currentUser));
    }

    // GET /api/outlets/beat/{beatId}
    @GetMapping("/beat/{beatId}")
    public ResponseEntity<List<OutletSummaryResponse>> getOutletsByBeat(
            @PathVariable String beatId,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.getOutletsByBeat(beatId, currentUser));
    }

    // GET /api/outlets/code/{outletCode}
    @GetMapping("/code/{outletCode}")
    public ResponseEntity<OutletResponse> getOutletByCode(
            @PathVariable String outletCode,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.getOutletByCode(outletCode, currentUser));
    }

    // GET /api/outlets/{outletId}
    @GetMapping("/id/{outletId}")
    public ResponseEntity<OutletResponse> getOutletById(
            @PathVariable String outletId,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.getOutletById(outletId, currentUser));
    }

    // PUT /api/outlets/{outletId}
    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/update/{outletId}")
    public ResponseEntity<OutletResponse> updateOutlet(
            @PathVariable String outletId,
            @Valid @RequestBody UpdateOutletRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.updateOutlet(outletId, request, currentUser));
    }

    // PATCH /api/outlets/{outletId}/status
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{outletId}/status")
    public ResponseEntity<OutletResponse> updateOutletStatus(
            @PathVariable String outletId,
            @Valid @RequestBody UpdateOutletStatusRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(outletService.updateOutletStatus(outletId, request, currentUser));
    }
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{outletCode}")
    public ResponseEntity<String> deleteOutletByCode(
            @PathVariable String outletCode,
            @AuthenticationPrincipal User currentUser) {
        outletService.deleteOutlet(outletCode, currentUser);
        return ResponseEntity.ok("Deleted successfully");
    }
    @GetMapping("/city/{city}")
    public ResponseEntity<List<OutletAddress>>getAllOutletsByCity(
            @PathVariable String city) {
        return ResponseEntity.ok(outletService.searchByCity(city));
    }

    @GetMapping("/state/{state}")
    public ResponseEntity<List<OutletAddress>>getAllOutletsByState(
            @PathVariable String state){
        return ResponseEntity.ok(outletService.searchByState(state));
    }

   @GetMapping("/getAll")
    public ResponseEntity<List<OutletSummaryResponse>> getAllOutlets() {
        return ResponseEntity.ok(outletService.getAllOutlets());
   }
}
