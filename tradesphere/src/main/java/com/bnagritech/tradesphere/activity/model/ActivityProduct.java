package com.bnagritech.tradesphere.activity.model;

import com.bnagritech.tradesphere.common.enums.ShelfPosition;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A product that was arranged or displayed. Name and code are copies taken at the time. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivityProduct {

    private String skuCode;
    private String productName;

    // Units placed on the shelf or display
    private Integer quantity;

    // Shelf facings (how many units face the customer). Sent instead of quantity, or with it.
    private Integer facings;

    private ShelfPosition shelfPosition;
}
