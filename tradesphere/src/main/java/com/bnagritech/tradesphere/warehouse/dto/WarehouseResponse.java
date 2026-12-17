package com.bnagritech.tradesphere.warehouse.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WarehouseResponse {

    private String id;
    private String warehouseId;
    private String warehouseName;
    private String address;
    private String city;
    private String state;
    private String territoryId;
    private List<String> associatedDistributors;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
