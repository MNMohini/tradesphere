package com.bnagritech.tradesphere.territory.controller;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.territory.dto.TerritoryMigrationResponse;
import com.bnagritech.tradesphere.territory.dto.TerritoryRequest;
import com.bnagritech.tradesphere.territory.dto.TerritoryResponse;
import com.bnagritech.tradesphere.territory.service.TerritoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/territory")
public class TerritoryController {
    private final TerritoryService territoryService;

    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TerritoryResponse> createTerritory(@Valid @RequestBody TerritoryRequest request) {
        TerritoryResponse territoryResponse = territoryService.createTerritory(request);
        return new ResponseEntity<>(territoryResponse, HttpStatus.CREATED);
    }
    @GetMapping("/all")
    public ResponseEntity<List<TerritoryResponse>> getAllTerritories() {
        return ResponseEntity.ok(territoryService.getAllTerritories());
    }
    @GetMapping("/id/{territoryId}")
    public ResponseEntity<TerritoryResponse> getTerritoryById(@PathVariable String territoryId) {
        return ResponseEntity.ok(territoryService.getTerritoryById(territoryId));
    }
    @PutMapping("/update/{territoryId}")
    public ResponseEntity<TerritoryResponse> updateTerritory(@PathVariable String territoryId, @Valid @RequestBody TerritoryRequest request) {
        return ResponseEntity.ok(territoryService.updateTerritory(territoryId, request));
    }
    // POST /api/territory/migrate-states   (run once after deploying the nested states; safe to repeat)
    @PostMapping("/migrate-states")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TerritoryMigrationResponse> migrateLegacyStates() {
        return ResponseEntity.ok(territoryService.migrateLegacyStates());
    }

    @DeleteMapping("/del/{territoryId}")
    public ResponseEntity<String> deleteTerritory(@PathVariable String territoryId){
        territoryService.deleteTerritory(territoryId);
        return ResponseEntity.ok("Territory deleted successfully");
    }
    
}
