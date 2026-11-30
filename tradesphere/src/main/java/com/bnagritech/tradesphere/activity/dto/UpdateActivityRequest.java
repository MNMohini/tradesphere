package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.DisplayType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Changes an activity that is still SUBMITTED or was REJECTED, within 24 hours of recording it.
 * Only the fields that are sent (not null) are changed; a list that is sent REPLACES the old list.
 * The type, the outlet and the location cannot be changed. After a change the activity goes back to SUBMITTED.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateActivityRequest {

    private DisplayType displayType;

    @Size(max = 150)
    private String promotionName;

    @Size(max = 1000)
    private String description;

    @Valid
    @Size(max = 100, message = "At most 100 products")
    private List<ActivityProductRequest> products;

    // If sent, it must contain at least one photo
    @Size(max = 10, message = "At most 10 photos")
    private List<@NotBlank String> photoFileIds;
}
