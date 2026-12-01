package com.bnagritech.tradesphere.territory.repository;

import com.bnagritech.tradesphere.territory.model.Territory;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface TerritoryRepository extends MongoRepository<Territory,String> {

    boolean existsTerritoryByTerritoryId(String territoryId);

    boolean existsTerritoryByTerritoryName(String territoryName);

    Optional<Territory> findByTerritoryId(String territoryId);

    Optional<Territory> findByTerritoryNameIgnoreCase(String territoryName);

    boolean existsByBeatIdContaining(String beatId);

    // A state can belong to only one territory. States are nested, so the check goes through states.state.
    boolean existsByStatesStateIgnoreCase(String state);

    // Same check on update, ignoring the territory being edited
    boolean existsByStatesStateIgnoreCaseAndIdNot(String state, String id);

    boolean existsByCityIn(String cities);
}
