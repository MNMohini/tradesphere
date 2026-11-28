package com.bnagritech.tradesphere.activity.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class LeadItemRequest {

    @NotBlank(message = "productId is required")
    private String productId;

    @NotNull(message = "quantity is required")
    @Min(value = 1, message = "quantity must be at least 1")
    @Max(value = 100000, message = "quantity is too large")
    private Integer quantity;

    // Optional: the price given at the activity (e.g. a fair offer). If missing, the product's selling price is used.
    @DecimalMin(value = "0.0", message = "unitPrice cannot be negative")
    private BigDecimal unitPrice;
}
