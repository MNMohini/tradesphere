package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.DisplayType;
import com.bnagritech.tradesphere.common.enums.VenueType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Records one piece of shelf or promotional work that was NOT planned (done straight away).
 * Photos are uploaded to ImageKit first (GET /api/media/upload-auth?folder=VISIT_IMAGES) and their fileIds are sent here.
 *
 * Where:
 *   venueType OUTLET (or empty):  outletCode required (the outlet's Mongo id or its outlet code)
 *   MALL, PARK, TRADE_FAIR ...:   venueName required, no outletCode
 *
 * Extra rules by type:
 *   SHELF_ARRANGEMENT       nothing extra (products are optional)
 *   PRODUCT_DISPLAY_SETUP   displayType and at least one product
 *   PROMOTIONAL_SETUP       promotionName
 *   FESTIVAL_CAMPAIGN       nothing extra
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateActivityRequest {

    // UUID created by the app so a retried upload never creates a second activity
    @Size(max = 64)
    private String clientActivityId;

    @NotNull(message = "type is required")
    private ActivityType type;

    // OUTLET when empty
    private VenueType venueType;

    // Required for venueType OUTLET
    private String outletCode;

    // Required when the venue is not an outlet
    @Size(max = 150)
    private String venueName;

    @Size(max = 300)
    private String venueAddress;

    // When it was done, on the phone's clock. If missing, the server time is used.
    private Instant performedAt;

    // Where the person was, to prove they were at the outlet
    @NotNull(message = "latitude is required")
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double latitude;

    @NotNull(message = "longitude is required")
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double longitude;

    @DecimalMin("0.0")
    private Double accuracyMeters;

    private DisplayType displayType;

    @Size(max = 150)
    private String promotionName;

    @Size(max = 1000)
    private String description;

    @Valid
    @Size(max = 50, message = "At most 50 products")
    private List<ActivityProductRequest> products;

    // The proof of the work: at least one photo taken after the work
    @NotEmpty(message = "At least one photo is required")
    @Size(max = 10, message = "At most 10 photos")
    private List<@NotBlank String> photoFileIds;
}
