package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.activity.model.ActivityProduct;
import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.DisplayType;
import com.bnagritech.tradesphere.common.enums.VenueType;
import com.bnagritech.tradesphere.imagekit.dto.MediaRef;
import com.bnagritech.tradesphere.common.enums.UserRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Full details of one activity. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivityResponse {

    private String id;
    private String activityNumber;
    private String clientActivityId;

    private ActivityType type;
    private ActivityStatus status;

    private VenueType venueType;
    private String venueName;
    private String venueAddress;
    private Double venueLatitude;
    private Double venueLongitude;
    private String outletCode;
    private String outletName;
    private String territoryId;
    private String beatId;
    private String userName;
    private UserRole userRole;

    private LocalDate activityDay;
    private boolean planned;
    private Instant startedAt;
    private Instant performedAt;
    private Double latitude;
    private Double longitude;
    private Double distanceFromOutletMeters;
    private Boolean withinRange;

    private DisplayType displayType;
    private String promotionName;
    private String campaignName;
    private String description;

    private List<ActivityProduct> products;

    // ImageKit photos: url and thumbnailUrl open directly

    private List<MediaRef> photos;

    // Orders and sales during the activity (details: GET /api/activities/{id}/leads)
    private int leadCount;
    private int soldCount;
    private int orderCount;
    private BigDecimal salesAmount;
    private BigDecimal orderAmount;

    private String cancellationReason;

    private String reviewedBy;
    private String reviewedByName;
    private Instant reviewedAt;
    private String reviewRemarks;

    private Instant createdAt;
    private Instant updatedAt;
}
