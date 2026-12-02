package com.bnagritech.tradesphere.packaging.repository;

import com.bnagritech.tradesphere.packaging.model.Packaging;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface PackagingRepository extends MongoRepository<Packaging, String> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, String id);

    Optional<Packaging> findByNameIgnoreCase(String name);
}
