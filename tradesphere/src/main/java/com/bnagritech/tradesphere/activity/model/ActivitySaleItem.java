package com.bnagritech.tradesphere.activity.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** One product sold or ordered during an activity. Name, code and price are copies taken at the time. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivitySaleItem {

    private String productId;
    private String skuCode;
    private String productName;
    private Integer quantity;
    private BigDecimal unitPrice;     // the product's selling price, or the price given at the activity
    private BigDecimal amount;        // quantity x unitPrice
}
