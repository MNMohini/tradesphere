package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.VenueType;

import java.util.List;

/**
 * Parameters for searching activities. Every field except limit is optional.
 *
 * viewerUserName, viewerId: the user who is asking. Results are limited to their own activities (stored by
 *               login name) and those of everyone below them (userPath holds Mongo ids). Pass both as null
 *               ONLY for ADMIN and NATIONAL_HEAD.
 * recordedBy:   login name of the person who recorded the activity ("mine", or a manager filtering by a person).
 * territoryIds: activities at outlets of these clusters (a territory together with everything below it).
 * fromDay / toDay: inclusive, ISO text such as "2026-11-02".
 */
public record ActivityFilter(
        String viewerUserName,
        String viewerId,
        String recordedBy,
        String outletCode,
        ActivityType type,
        ActivityStatus status,
        VenueType venueType,
        List<String> territoryIds,
        List<String> territoryBeatIds,   // the beats of that territory
        String fromDay,
        String toDay,
        int limit
) {
}
