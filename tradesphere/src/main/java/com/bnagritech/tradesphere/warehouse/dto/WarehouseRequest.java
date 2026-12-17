package com.bnagritech.tradesphere.warehouse.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Creates or updates a warehouse. warehouseId is required on create; on update it must match the URL
 * (it cannot be changed). On update, a missing address or associatedDistributors is kept as it is;
 * an empty associatedDistributors list clears the distributors.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WarehouseRequest {

    @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]{1,29}$",
            message = "warehouseId must be 2 to 30 characters: letters, digits, _ or -")
    private String warehouseId;

    @Size(max = 100, message = "warehouseName must be at most 100 characters")
    private String warehouseName;

    @Size(max = 300, message = "address must be at most 300 characters")
    private String address;
    private String territoryId;
    private String city;
    private String state;
    // distributorId values of the distributors this warehouse supplies
    private List<String> associatedDistributors;
}
