package com.bnagritech.tradesphere.territory.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** A state and its districts, as sent to and returned from the territory API. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TerritoryStateDto {

    @NotBlank(message = "state is required")
    private String state;

    @Builder.Default
    private List<String> districts = new ArrayList<>();
}
