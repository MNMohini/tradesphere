package com.bnagritech.tradesphere.warehouse.repository;

import com.bnagritech.tradesphere.warehouse.model.Warehouse;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface WarehouseRepository extends MongoRepository<Warehouse, String> {

    boolean existsByWarehouseId(String warehouseId);

    Optional<Warehouse> findByWarehouseId(String warehouseId);

    boolean existsByWarehouseNameIgnoreCase(String warehouseName);

    boolean existsByWarehouseNameIgnoreCaseAndIdNot(String warehouseName, String id);
}
