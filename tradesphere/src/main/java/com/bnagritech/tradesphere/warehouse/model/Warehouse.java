package com.bnagritech.tradesphere.warehouse.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "warehouses")
public class Warehouse {

    @Id
    private String id;

    // Business code entered by the admin, stored in capitals. Cannot be changed later.
    @Indexed(unique = true)
    private String warehouseId;

    private String warehouseName;
    private String territoryId;
    private String address;
    private String city;
    private String state;
    // distributorId values of the distributors this warehouse supplies
    @Builder.Default
    private List<String> associatedDistributors = new ArrayList<>();

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
