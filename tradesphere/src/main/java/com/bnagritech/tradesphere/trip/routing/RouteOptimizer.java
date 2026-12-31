package com.bnagritech.tradesphere.trip.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds the order of the outlets that gives the shortest total distance. The route starts at point 0 and
 * may end at any outlet (there is no way back home). The same input always gives the same order.
 *
 * Up to EXACT_LIMIT outlets every order is considered, so the result is the shortest. Above that it is a very
 * good order (nearest outlet first, then improved), because checking every order would take too long.
 */
public final class RouteOptimizer {

    static final int EXACT_LIMIT = 12;

    // Stands for "no road between these two", so such a step is used only when there is no other way
    private static final double NO_ROAD = 1e9;
    private static final double MIN_GAIN = 1e-6;

    private RouteOptimizer() {
    }

    /**
     * distances[i][j] = meters from point i to point j. Point 0 is the start, 1..n are the outlets.
     * Returns the numbers 1..n in visiting order.
     */
    public static List<Integer> shortestOrder(double[][] distances) {
        int outlets = distances.length - 1;
        if (outlets < 1) {
            return List.of();
        }
        double[][] d = withoutGaps(distances);
        return outlets <= EXACT_LIMIT ? exact(d, outlets) : improved(d, outlets);
    }

    static double length(double[][] distances, List<Integer> order) {
        double total = 0;
        int from = 0;
        for (int to : order) {
            total += distances[from][to];
            from = to;
        }
        return total;
    }

    private static double[][] withoutGaps(double[][] distances) {
        double[][] result = new double[distances.length][distances.length];
        for (int i = 0; i < distances.length; i++) {
            for (int j = 0; j < distances.length; j++) {
                double value = distances[i][j];
                result[i][j] = Double.isFinite(value) ? value : NO_ROAD;
            }
        }
        return result;
    }

    /** Held-Karp: the best way to have visited each set of outlets, for every last outlet of the set. */
    private static List<Integer> exact(double[][] d, int outlets) {
        int sets = 1 << outlets;
        double[][] best = new double[sets][outlets];
        int[][] previous = new int[sets][outlets];
        for (int set = 1; set < sets; set++) {
            for (int last = 0; last < outlets; last++) {
                best[set][last] = Double.POSITIVE_INFINITY;
                previous[set][last] = -1;
                if ((set & (1 << last)) == 0) {
                    continue;
                }
                int before = set ^ (1 << last);
                if (before == 0) {
                    best[set][last] = d[0][last + 1];
                    continue;
                }
                for (int other = 0; other < outlets; other++) {
                    if ((before & (1 << other)) == 0) {
                        continue;
                    }
                    double total = best[before][other] + d[other + 1][last + 1];
                    if (total < best[set][last]) {
                        best[set][last] = total;
                        previous[set][last] = other;
                    }
                }
            }
        }

        int set = sets - 1;
        int last = 0;
        for (int i = 1; i < outlets; i++) {
            if (best[set][i] < best[set][last]) {
                last = i;
            }
        }
        List<Integer> order = new ArrayList<>();
        while (last >= 0) {
            order.add(last + 1);
            int before = previous[set][last];
            set ^= 1 << last;
            last = before;
        }
        Collections.reverse(order);
        return order;
    }

    /** Tries every outlet as the first one, continues with the nearest, improves each result and keeps the best. */
    private static List<Integer> improved(double[][] d, int outlets) {
        List<Integer> best = null;
        for (int first = 1; first <= outlets; first++) {
            List<Integer> order = improve(d, nearestNext(d, outlets, first));
            if (best == null || length(d, order) < length(d, best) - MIN_GAIN) {
                best = order;
            }
        }
        return best;
    }

    private static List<Integer> nearestNext(double[][] d, int outlets, int first) {
        List<Integer> left = new ArrayList<>();
        for (int i = 1; i <= outlets; i++) {
            left.add(i);
        }
        List<Integer> order = new ArrayList<>();
        Integer next = first;
        while (next != null) {
            order.add(next);
            left.remove(next);
            int from = next;
            next = left.stream().min((a, b) -> Double.compare(d[from][a], d[from][b])).orElse(null);
        }
        return order;
    }

    /** Turns parts of the route around and moves short parts elsewhere, for as long as that makes it shorter. */
    private static List<Integer> improve(double[][] d, List<Integer> start) {
        List<Integer> order = start;
        double length = length(d, order);
        boolean shorter = true;
        while (shorter) {
            shorter = false;
            for (List<Integer> candidate : neighbours(order)) {
                double candidateLength = length(d, candidate);
                if (candidateLength < length - MIN_GAIN) {
                    order = candidate;
                    length = candidateLength;
                    shorter = true;
                }
            }
        }
        return order;
    }

    private static List<List<Integer>> neighbours(List<Integer> order) {
        List<List<Integer>> result = new ArrayList<>();
        int size = order.size();
        for (int from = 0; from < size; from++) {
            for (int to = from + 2; to <= size; to++) {
                List<Integer> turned = new ArrayList<>(order);
                Collections.reverse(turned.subList(from, to));
                result.add(turned);
            }
            for (int count = 1; count <= 3 && from + count <= size; count++) {
                List<Integer> part = order.subList(from, from + count);
                List<Integer> rest = new ArrayList<>(order.subList(0, from));
                rest.addAll(order.subList(from + count, size));
                for (int at = 0; at <= rest.size(); at++) {
                    if (at != from) {
                        List<Integer> moved = new ArrayList<>(rest);
                        moved.addAll(at, part);
                        result.add(moved);
                    }
                }
            }
        }
        return result;
    }
}
