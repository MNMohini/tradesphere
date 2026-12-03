package com.bnagritech.tradesphere.distributor.repository;

import com.bnagritech.tradesphere.distributor.model.Distributor;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface DistributorRepository extends MongoRepository<Distributor, String> {

    boolean existsByDistributorId(String distributorId);

    Optional<Distributor> findByDistributorId(String distributorId);

    boolean existsByDistributorNameIgnoreCase(String distributorName);

    boolean existsByDistributorNameIgnoreCaseAndIdNot(String distributorName, String id);
}
