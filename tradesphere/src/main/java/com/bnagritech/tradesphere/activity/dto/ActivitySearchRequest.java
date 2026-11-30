package com.bnagritech.tradesphere.activity.dto;

import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.VenueType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * Query parameters for GET /api/activities, for example:
 * /api/activities?mine=true&type=SHELF_ARRANGEMENT&fromDate=2026-11-01&toDate=2026-11-07
 * Results are always limited to the caller's own activities and those of the people below them.
 * With no dates, the last 7 days are returned.
 * There is no paging; "limit" (default 100, maximum 500) keeps one call from returning everything.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActivitySearchRequest {

    // true = only my own activities
    private Boolean mine;
    private String userName;
    private String outletCode;
    private ActivityType type;
    private ActivityStatus status;      // e.g. PLANNED for "my plan", SUBMITTED for "to review"
    private VenueType venueType;        // e.g. TRADE_FAIR

    // A region or area also finds the activities at outlets of the clusters below it
    private String territoryId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate fromDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate toDate;

    @Min(1)
    @Max(500)
    private Integer limit;
}
