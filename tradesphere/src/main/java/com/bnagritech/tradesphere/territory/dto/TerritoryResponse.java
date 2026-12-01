package com.bnagritech.tradesphere.territory.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class TerritoryResponse {

    private String territoryId;
    private String territoryName;
    private List<String> beatId;
    private List<TerritoryStateDto> states;
    private List<String> city;
}
