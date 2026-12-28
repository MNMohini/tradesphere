package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The recorder changes the outcome of one product sold or ordered to a customer, e.g. ORDER_PLACED -> DELIVERED.
 * The product is found by the customer's number and the product's code (a customer cannot have the same code twice).
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProductOutcomeRequest {

    @NotBlank(message = "leadNumber is required (the customer's number, e.g. LD-2627-000123)")
    private String leadNumber;

    @NotBlank(message = "skuCode is required")
    private String skuCode;

    @NotNull(message = "outcome is required")
    private OrderOutcome outcome;
}
