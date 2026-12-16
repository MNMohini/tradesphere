package com.bnagritech.tradesphere.distributor.repository;

import com.bnagritech.tradesphere.distributor.model.Distributor;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DistributorRepository extends MongoRepository<Distributor, String> {

    /** Distributors that serve the outlet with this outlet code (used when an order is created). */
    List<Distributor> findByAssociatedOutletsContaining(String outletCode);

    /** Distributors that serve any of these outlet refs (used when an outlet is deleted). */
    List<Distributor> findByAssociatedOutletsIn(Collection<String> outletRefs);

    boolean existsByDistributorId(String distributorId);

    Optional<Distributor> findByDistributorId(String distributorId);

    boolean existsByDistributorNameIgnoreCase(String distributorName);

    boolean existsByDistributorNameIgnoreCaseAndIdNot(String distributorName, String id);
}
