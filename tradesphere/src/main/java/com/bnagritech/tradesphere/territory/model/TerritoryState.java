package com.bnagritech.tradesphere.territory.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** One state of a territory, with the districts that belong to it. Embedded inside Territory. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TerritoryState {

    private String state;

    @Builder.Default
    private List<String> districts = new ArrayList<>();
}
