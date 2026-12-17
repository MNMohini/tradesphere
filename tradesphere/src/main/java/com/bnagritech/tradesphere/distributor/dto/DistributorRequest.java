package com.bnagritech.tradesphere.distributor.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Creates or updates a distributor. distributorId is required on create; on update it must match the URL
 * (it cannot be changed). On update, a missing address or associatedOutlets is kept as it is;
 * an empty associatedOutlets list clears the outlets.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DistributorRequest {

    @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]{1,29}$",
            message = "distributorId must be 2 to 30 characters: letters, digits, _ or -")
    private String distributorId;

    @Size(max = 100, message = "distributorName must be at most 100 characters")
    private String distributorName;

    @Size(max = 300, message = "address must be at most 300 characters")
    private String address;
    private String territoryId;
    private String state;
    private String city;
    // outletCode values of the outlets this distributor serves
    private List<String> associatedOutlets;
}
