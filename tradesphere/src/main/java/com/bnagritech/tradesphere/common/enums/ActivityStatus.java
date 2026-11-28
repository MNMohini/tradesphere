package com.bnagritech.tradesphere.common.enums;

/**
 * PLANNED -> IN_PROGRESS -> SUBMITTED -> VERIFIED | REJECTED     REJECTED -> (edited) -> SUBMITTED
 * PLANNED -> CANCELLED | MISSED (nightly job, day passed without a start)
 * IN_PROGRESS -> CANCELLED
 * An activity recorded directly (without a plan) starts at SUBMITTED.
 */
public enum ActivityStatus {
    PLANNED,      // planned for a day and a place, not started yet
    IN_PROGRESS,  // started at the venue; orders and sales can be recorded
    SUBMITTED,    // finished with photos, waiting for a manager
    VERIFIED,     // a manager checked the photos and accepted the work
    REJECTED,     // a manager refused it; the person can fix it and send it again
    CANCELLED,    // called off before it was finished
    MISSED        // the planned day passed without a start
}
