package com.bnagritech.tradesphere.common.enums;

public enum

ActivityStatus {
    PLANNED,      // planned for a day and a place, approved, not started yet
    PENDING_APPROVAL, // planned by the person; a manager must approve it before it can be started
    IN_PROGRESS,  // started at the venue; orders and sales can be recorded
    SUBMITTED,    // finished with photos, waiting for a manager
    VERIFIED,     // a manager checked the photos and accepted the work
    REJECTED,     // a manager refused it; the person can fix it and send it again
    CANCELLED,    // called off before it was finished
    MISSED        // the planned day passed without a start
}
