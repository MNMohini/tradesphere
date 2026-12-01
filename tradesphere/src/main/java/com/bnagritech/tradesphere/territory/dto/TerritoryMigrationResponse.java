package com.bnagritech.tradesphere.territory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Result of moving old flat state and district lists into the nested states. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TerritoryMigrationResponse {

    // Territories that were converted
    private int migrated;

    // Territories whose old districts could not be matched to a state and must be entered again
    private List<String> needsReview;
}
