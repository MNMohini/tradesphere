package com.bnagritech.tradesphere.trip.routing;

import java.util.List;

/**
 * Road routing. Two implementations: OSRM (self-hosted, no per-call cost) and Google Routes API.
 * Chosen with app.routing.provider. The rest of the trip code does not know which one is used.
 */
public interface RoutingProvider {

    /** The name stored with each route, e.g. OSRM or GOOGLE. */
    String name();

    /**
     * One route through the waypoints in the given order.
     * The first waypoint is the start (the agent's position or home), the rest are the outlets in visiting order.
     *
     * @throws RoutingException when the provider cannot route (unreachable, no road, bad key, bad response)
     */
    RouteResult route(List<LatLng> waypoints);
}
