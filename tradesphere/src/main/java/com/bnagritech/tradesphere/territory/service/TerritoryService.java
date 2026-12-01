package com.bnagritech.tradesphere.territory.service;

import com.bnagritech.tradesphere.territory.dto.TerritoryMigrationResponse;
import com.bnagritech.tradesphere.territory.dto.TerritoryRequest;
import com.bnagritech.tradesphere.territory.dto.TerritoryResponse;

import java.util.List;

public interface TerritoryService {

    TerritoryResponse createTerritory(TerritoryRequest request);

    List<TerritoryResponse>getAllTerritories();

    TerritoryResponse getTerritoryById(String territoryId);

    TerritoryResponse updateTerritory(String territoryId,TerritoryRequest request);

    void deleteTerritory(String territoryId);

    /**
     * Converts territories saved with the old flat state and district lists into the nested states.
     * Safe to run again: territories that are already nested are skipped.
     */
    TerritoryMigrationResponse migrateLegacyStates();
}
