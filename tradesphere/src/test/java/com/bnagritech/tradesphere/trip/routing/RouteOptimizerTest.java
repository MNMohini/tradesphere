package com.bnagritech.tradesphere.trip.routing;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteOptimizerTest {

    @Test
    void outletsOnALineAreVisitedFromNearToFar() {
        assertEquals(List.of(2, 3, 1), RouteOptimizer.shortestOrder(onALine(0, 30, 10, 20)));
    }

    @Test
    void theShortestTotalWinsOverTheNearestOutletFirst() {
        // Nearest first: 0 -> 10 -> 30 -> 70 -> -11 = 151. Shortest: 0 -> -11 -> 10 -> 30 -> 70 = 92.
        assertEquals(List.of(4, 1, 2, 3), RouteOptimizer.shortestOrder(onALine(0, 10, 30, 70, -11)));
    }

    @Test
    void theWayBackHomeDoesNotCount() {
        double[][] distances = onALine(0, 10, 20);
        distances[1][0] = Double.POSITIVE_INFINITY;
        distances[2][0] = Double.POSITIVE_INFINITY;
        assertEquals(List.of(1, 2), RouteOptimizer.shortestOrder(distances));
    }

    @Test
    void oneWayRoadsAndMissingRoadsAreRespected() {
        double none = Double.POSITIVE_INFINITY;
        double[][] distances = {
                {0, 1, 5},
                {none, 0, none},   // no road from outlet 1 to outlet 2
                {none, 1, 0}};
        assertEquals(List.of(2, 1), RouteOptimizer.shortestOrder(distances));
    }

    @Test
    void smallTripsAreExactlyTheShortest() {
        Random random = new Random(7);
        for (int round = 0; round < 30; round++) {
            double[][] distances = random(random, 6);
            double shortest = permutations(List.of(1, 2, 3, 4, 5, 6)).stream()
                    .mapToDouble(order -> RouteOptimizer.length(distances, order)).min().orElseThrow();
            assertEquals(shortest, RouteOptimizer.length(distances, RouteOptimizer.shortestOrder(distances)), 1e-6);
        }
    }

    @Test
    void theBiggestTripVisitsEveryOutletOnceAndFindsTheLine() {
        // 25 outlets on a line in mixed order: the shortest route is the line itself
        List<Integer> places = new ArrayList<>(IntStream.rangeClosed(1, 25).boxed().toList());
        Collections.shuffle(places, new Random(3));
        double[] positions = new double[26];
        for (int i = 0; i < 25; i++) {
            positions[i + 1] = places.get(i) * 100.0;
        }
        double[][] distances = onALine(positions);

        List<Integer> order = RouteOptimizer.shortestOrder(distances);

        assertEquals(IntStream.rangeClosed(1, 25).boxed().toList(), order.stream().sorted().toList());
        assertEquals(2500, RouteOptimizer.length(distances, order), 1e-6);
        assertEquals(order, RouteOptimizer.shortestOrder(distances));
    }

    @Test
    void aBigTripIsCloseToTheExactAnswer() {
        // 13 outlets, the first size without the exact search. Outlet 13 lies on outlet 12, so 12 outlets give the answer.
        Random random = new Random(11);
        double[][] big = random(random, 13);
        for (int i = 0; i < 14; i++) {
            big[i][13] = big[i][12];
            big[13][i] = big[12][i];
        }
        big[12][13] = 0;
        big[13][12] = 0;
        double[][] small = new double[13][13];
        for (int i = 0; i < 13; i++) {
            System.arraycopy(big[i], 0, small[i], 0, 13);
        }
        double exact = RouteOptimizer.length(small, RouteOptimizer.shortestOrder(small));
        double found = RouteOptimizer.length(big, RouteOptimizer.shortestOrder(big));
        assertTrue(found <= exact * 1.05, found + " is much longer than " + exact);
    }

    private static double[][] onALine(double... positions) {
        double[][] distances = new double[positions.length][positions.length];
        for (int i = 0; i < positions.length; i++) {
            for (int j = 0; j < positions.length; j++) {
                distances[i][j] = Math.abs(positions[i] - positions[j]);
            }
        }
        return distances;
    }

    private static double[][] random(Random random, int outlets) {
        double[][] places = new double[outlets + 1][2];
        for (double[] place : places) {
            place[0] = random.nextDouble() * 10_000;
            place[1] = random.nextDouble() * 10_000;
        }
        double[][] distances = new double[outlets + 1][outlets + 1];
        for (int i = 0; i <= outlets; i++) {
            for (int j = 0; j <= outlets; j++) {
                distances[i][j] = Math.hypot(places[i][0] - places[j][0], places[i][1] - places[j][1]);
            }
        }
        return distances;
    }

    private static List<List<Integer>> permutations(List<Integer> items) {
        if (items.isEmpty()) {
            return List.of(List.of());
        }
        List<List<Integer>> result = new ArrayList<>();
        for (Integer first : items) {
            List<Integer> rest = new ArrayList<>(items);
            rest.remove(first);
            for (List<Integer> tail : permutations(rest)) {
                List<Integer> order = new ArrayList<>(List.of(first));
                order.addAll(tail);
                result.add(order);
            }
        }
        return result;
    }
}
