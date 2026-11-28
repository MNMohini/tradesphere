package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.VenueType;

import java.util.List;

/**
 * Parameters for searching activities. Every field except limit is optional.
 *
 * viewerUserId: the user who is asking; results are limited to their own activities and those of everyone
 *               below them. Pass null ONLY for ADMIN and NATIONAL_HEAD.
 * territoryIds: activities at outlets of any of these clusters (a territory together with everything below it).
 * fromDay / toDay: inclusive, ISO text such as "2026-11-02".
 */
public record ActivityFilter(
        String viewerUserId,
        String userId,
        String outletCode,
        ActivityType type,
        ActivityStatus status,
        VenueType venueType,
        List<String> territoryIds,
        List<String> territoryBeatIds,   // NEW: the beats of that territory
        String fromDay,
        String toDay,
        int limit
) {
}
