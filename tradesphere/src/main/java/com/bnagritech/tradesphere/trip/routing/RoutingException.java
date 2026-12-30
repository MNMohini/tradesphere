package com.bnagritech.tradesphere.trip.routing;

/** The routing provider could not give a route. The message is for the server log, not for the app. */
public class RoutingException extends RuntimeException {

    public RoutingException(String message) {
        super(message);
    }

    public RoutingException(String message, Throwable cause) {
        super(message, cause);
    }
}
