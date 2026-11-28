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

    private String productId;
    private String skuCode;
    private String productName;

    // Units placed on the shelf or display
    private Integer quantity;

    // How many units face the customer in one row
    private Integer facings;

    private ShelfPosition shelfPosition;
}
