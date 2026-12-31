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

    /**
     * Road distances in meters between all points: result[i][j] is from point i to point j, and infinity when
     * there is no road. Point 0 is the start. Nobody drives back to it, so the values of column 0 are not used.
     *
     * @throws RoutingException when the provider cannot answer
     */
    double[][] distances(List<LatLng> points);
}
