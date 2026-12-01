package com.bnagritech.tradesphere.territory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class TerritoryRequest {

    @NotBlank(message = "required fields")
    private String territoryId;

    @NotBlank(message = "required fields")
    private String territoryName;

    private List<String> beatId;

    // Each state with its districts, for example {"state": "Karnataka", "districts": ["Bengaluru Urban"]}
    @Valid
    private List<TerritoryStateDto> states;

    private List<String> city;

    private LocalDateTime createdAt;
    private Instant updatedAt;
}
