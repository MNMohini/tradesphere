package com.bnagritech.tradesphere.trip.model;

public enum TripStatus {
    /** Started by the agent; GPS points are accepted. */
    ACTIVE,
    /** Ended by the agent. */
    ENDED,
    /** Closed by the nightly job because the agent never ended it. */
    AUTO_CLOSED
}
