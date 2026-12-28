package com.bnagritech.tradesphere.common.enums;

/** What came out of talking to one customer during an activity. */
public enum OrderOutcome {
    SOLD,             // sold on the spot (items + amount; payment mode recommended)
    ORDER_PLACED,     // order taken, to be supplied later (items required)
    INTERESTED,       // interested, no order yet
    FOLLOW_UP,        // contact again (followUpDate recommended)
    NOT_INTERESTED,
    DELIVERED,        // an ORDER_PLACED order was supplied to the customer (the recorder marks it later)
}
