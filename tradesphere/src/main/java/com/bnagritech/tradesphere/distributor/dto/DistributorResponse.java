package com.bnagritech.tradesphere.distributor.dto;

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
public class DistributorResponse {

    private String id;
    private String distributorId;
    private String distributorName;
    private String address;
    private String state;
    private String territoryId;
    private String city;
    private List<String> associatedOutlets;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
