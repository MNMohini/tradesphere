package com.bnagritech.tradesphere.product.dto;

import com.bnagritech.tradesphere.common.enums.ProductStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import com.bnagritech.tradesphere.common.enums.ProductUnit;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Changes product details. Only the fields that are sent (not null) are changed.
 * The SKU code cannot be changed. Prices and tax change through the price endpoint,
 * so every price change is recorded.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProductRequest {

    @Size(max = 150)
    private String name;

    @Size(max = 1000)
    private String description;

    @Size(max = 100)
    private String brand;

    @Size(max = 100)
    private String category;

    private ProductUnit unit;

    @Size(max = 50)
    private String packSize;

    @Pattern(regexp = "^[0-9]{4,8}$", message = "HSN_Code must be 4 to 8 digits")
    private String hsnCode;
    private String unitPerCase;
    @Size(max = 500)
    private String imageUrl;

    // GST rate in percent. Only changed when sent.
    @DecimalMin(value = "0.00", message = "gstPercent cannot be negative")
    @DecimalMax(value = "100.00", message = "gstPercent cannot be above 100")
    private BigDecimal gstPercent;

    // Packaging type from the Packaging master. Only changed when sent; an empty value removes it.
    @Size(max = 100)
    private String packaging;

    @NotNull(message = "status is required")
    private ProductStatus status;


}
