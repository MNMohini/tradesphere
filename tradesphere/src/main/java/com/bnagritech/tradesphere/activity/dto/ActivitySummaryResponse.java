package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.VenueType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** One row in an activity list. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivitySummaryResponse {

    private String id;
    private String activityNumber;
    private ActivityType type;
    private ActivityStatus status;
    private VenueType venueType;
    private String venueName;
    private String outletCode;
    private String outletName;
    private String userId;
    private String userName;
    private LocalDate activityDay;
    private Instant performedAt;
    private int productCount;
    private int photoCount;
    private Boolean withinRange;
    private boolean planned;
    private int leadCount;
    private BigDecimal salesAmount;
    private BigDecimal orderAmount;
}
