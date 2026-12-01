package com.bnagritech.tradesphere.territory.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Document(collection = "territories")
public class Territory {

    @Id
    private String id;
    private String territoryId;
    private String territoryName;
    private List<String> beatId;

    // Each state with its own districts. Replaces the old flat "state" and "district" lists.
    @Builder.Default
    private List<TerritoryState> states = new ArrayList<>();
    private List<String> city;
    private LocalDateTime createdAt;
    private Instant updatedAt;
    private String updatedBy;
}
