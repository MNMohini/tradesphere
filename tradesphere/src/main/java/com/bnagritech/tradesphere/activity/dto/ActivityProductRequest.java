package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.ShelfPosition;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A product that was arranged or displayed. Send at least quantity or facings. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivityProductRequest {

    @NotBlank(message = "productId is required")
    private String productId;

    @Min(value = 1, message = "quantity must be at least 1")
    @Max(value = 100000, message = "quantity is too large")
    private Integer quantity;

    @Min(value = 1, message = "facings must be at least 1")
    @Max(value = 1000, message = "facings is too large")
    private Integer facings;

    private ShelfPosition shelfPosition;
}
