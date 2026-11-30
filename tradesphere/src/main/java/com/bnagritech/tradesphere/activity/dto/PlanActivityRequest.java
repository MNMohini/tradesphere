package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.DisplayType;
import com.bnagritech.tradesphere.common.enums.VenueType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;


@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PlanActivityRequest {

    @Size(max = 64)
    private String clientActivityId;

    @NotNull(message = "type is required")
    private ActivityType type;

    @NotNull(message = "venueType is required")
    private VenueType venueType;

    private String outletCode;

    @Size(max = 150)
    private String venueName;

    @Size(max = 300)
    private String venueAddress;

    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private Double venueLatitude;

    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private Double venueLongitude;

    @NotNull(message = "plannedDate is required")
    private LocalDate plannedDate;

    private DisplayType displayType;

    @Size(max = 150)
    private String promotionName;

    @Size(max = 150)
    private String campaignName;

    @Size(max = 1000)
    private String description;
}
