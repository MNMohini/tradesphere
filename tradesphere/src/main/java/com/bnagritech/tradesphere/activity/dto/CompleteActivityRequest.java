package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.DisplayType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Finishes an IN_PROGRESS activity and sends it to the manager (SUBMITTED).
 * Fields sent here replace what was planned; the type rules must hold after this.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CompleteActivityRequest {

    private DisplayType displayType;

    @Size(max = 150)
    private String promotionName;

    @Size(max = 150)
    private String campaignName;

    @Size(max = 1000)
    private String description;

    @Valid
    @Size(max = 50, message = "At most 50 products")
    private List<ActivityProductRequest> products;

    @Valid
    @Size(max = 20, message = "At most 20 materials")
    private List<ActivityMaterialRequest> materials;

    // ImageKit fileIds (folder VISIT_IMAGES)
    @Size(max = 10, message = "At most 10 before photos")
    private List<@NotBlank String> beforePhotoFileIds;

    @NotEmpty(message = "At least one after photo is required")
    @Size(max = 10, message = "At most 10 after photos")
    private List<@NotBlank String> afterPhotoFileIds;

    private Instant performedAt;    // phone time; server time if missing
}
