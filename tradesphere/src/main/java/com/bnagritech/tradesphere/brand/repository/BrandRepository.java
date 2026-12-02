package com.bnagritech.tradesphere.brand.repository;

import com.bnagritech.tradesphere.brand.model.Brand;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface BrandRepository extends MongoRepository<Brand, String> {

    boolean existsByBrandId(String brandId);

    Optional<Brand> findByBrandId(String brandId);

    boolean existsByBrandNameIgnoreCase(String brandName);

    boolean existsByBrandNameIgnoreCaseAndIdNot(String brandName, String id);

    Optional<Brand> findByBrandNameIgnoreCase(String brandName);

    List<Brand> findByStatus(ActiveStatus status);
}
