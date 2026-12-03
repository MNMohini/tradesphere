package com.bnagritech.tradesphere.warehouse.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseRequest;
import com.bnagritech.tradesphere.warehouse.dto.WarehouseResponse;

import java.util.List;

public interface WarehouseService {

    /** Creates a warehouse. warehouseId and warehouseName must be unique. */
    WarehouseResponse createWarehouse(WarehouseRequest request, User actor);

    /** All warehouses, sorted by name. */
    List<WarehouseResponse> getWarehouses();

    WarehouseResponse getWarehouseById(String warehouseId);

    /** Changes the name, address and/or distributors. The warehouseId cannot change. */
    WarehouseResponse updateWarehouse(String warehouseId, WarehouseRequest request, User actor);

    void deleteWarehouse(String warehouseId);
}
