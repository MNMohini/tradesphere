package com.bnagritech.tradesphere.category.dto;

import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Creates or updates a category. categoryId is required on create; on update it must match the URL
 * (it cannot be changed). status defaults to ACTIVE on create and is kept on update when not sent.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CategoryRequest {

    @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_-]{1,29}$",
            message = "categoryId must be 2 to 30 characters: letters, digits, _ or -")
    private String categoryId;

    @Size(max = 100, message = "name must be at most 100 characters")
    private String name;

    private ActiveStatus status;
}
