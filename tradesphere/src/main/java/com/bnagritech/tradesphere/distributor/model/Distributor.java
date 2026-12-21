package com.bnagritech.tradesphere.distributor.model;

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
@Document(collection = "distributors")
public class Distributor {

    @Id
    private String id;

    // Business code entered by the admin, stored in capitals. Cannot be changed later.
    @Indexed(unique = true)
    private String distributorId;

    private String distributorName;

    private String address;
     private String state;
     private String city;
    private String territoryId;

    // outletCode values of the outlets this distributor serves.
    // An outlet can be in only one distributor's list (enforced by DistributorServiceImpl.requireOutletsAvailable).
    @Builder.Default
    private List<String> associatedOutlets = new ArrayList<>();

    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private String updatedBy;
}
