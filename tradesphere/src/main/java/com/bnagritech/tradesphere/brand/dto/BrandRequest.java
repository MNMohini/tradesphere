package com.bnagritech.tradesphere.brand.dto;

import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Creates or updates a brand. brandId is required on create; on update it must match the URL
 * (it cannot be changed). status defaults to ACTIVE on create and is kept on update when not sent.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class BrandRequest {

    @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]{1,29}$",
            message = "brandId must be 2 to 30 characters: letters, digits, _ or -")
    private String brandId;

    @Size(max = 100, message = "brandName must be at most 100 characters")
    private String brandName;

    private ActiveStatus status;
}
