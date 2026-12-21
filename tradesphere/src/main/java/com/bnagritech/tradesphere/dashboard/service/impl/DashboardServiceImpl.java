package com.bnagritech.tradesphere.dashboard.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.UserStatus;
import com.bnagritech.tradesphere.dashboard.dto.DashboardStatsResponse;
import com.bnagritech.tradesphere.dashboard.dto.DashboardStatsResponse.BrandStats;
import com.bnagritech.tradesphere.dashboard.dto.DashboardStatsResponse.StateStats;
import com.bnagritech.tradesphere.dashboard.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final MongoTemplate mongoTemplate;
    private final UserRepository userRepository;

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Override
    public DashboardStatsResponse getStats(User currentUser, LocalDate from, LocalDate to) {
        Set<String> teamUserIds = resolveTeamUserIds(currentUser);
        int[] teamCounts = countTeam(currentUser, teamUserIds);

        String fromDay = from.toString();
        String toDay = to.toString();
        Instant fromInstant = from.atStartOfDay(IST).toInstant();
        Instant toInstant = to.plusDays(1).atStartOfDay(IST).toInstant();

        // 1. Visit stats (TC/PC) — state wise via outlet lookup
        List<Document> visitStats = aggregateVisitsByState(teamUserIds, fromDay, toDay);

        // 2. Order stats — state wise
        List<Document> orderStateStats = aggregateOrdersByState(teamUserIds, fromInstant, toInstant);

        // 3. Brand wise order stats
        List<BrandStats> brandStats = aggregateOrdersByBrand(teamUserIds, fromInstant, toInstant);

        // 4. Outlet coverage — unique outlets visited vs total active outlets
        Map<String, Long> outletsPunchedByState = aggregateOutletsPunched(teamUserIds, fromDay, toDay);
        Map<String, Long> totalOutletsByState = countActiveOutletsByState(teamUserIds, currentUser);

        // Build state-wise combined stats
        Set<String> allStates = new LinkedHashSet<>();
        visitStats.forEach(d -> { String s = d.getString("_id"); if (s != null) allStates.add(s); });
        orderStateStats.forEach(d -> { String s = d.getString("_id"); if (s != null) allStates.add(s); });
        outletsPunchedByState.keySet().forEach(allStates::add);
        totalOutletsByState.keySet().forEach(allStates::add);

        Map<String, Document> visitMap = visitStats.stream()
                .filter(d -> d.getString("_id") != null)
                .collect(Collectors.toMap(d -> d.getString("_id"), d -> d, (a, b) -> a));
        Map<String, Document> orderMap = orderStateStats.stream()
                .filter(d -> d.getString("_id") != null)
                .collect(Collectors.toMap(d -> d.getString("_id"), d -> d, (a, b) -> a));

        long totalTC = 0, totalPC = 0, totalOrderCount = 0;
        BigDecimal totalOrderValue = BigDecimal.ZERO;
        long totalOutletsPunched = 0, totalOutletsAll = 0;

        List<StateStats> stateStatsList = new ArrayList<>();
        for (String state : allStates) {
            Document v = visitMap.getOrDefault(state, new Document());
            Document o = orderMap.getOrDefault(state, new Document());

            long tc = toLong(v, "tc");
            long pc = toLong(v, "pc");
            long oc = toLong(o, "count");
            int oqty = toInt(o, "qty");
            BigDecimal oval = toBigDecimal(o, "value");
            long punched = outletsPunchedByState.getOrDefault(state, 0L);
            long totalOl = totalOutletsByState.getOrDefault(state, 0L);

            totalTC += tc;
            totalPC += pc;
            totalOrderCount += oc;
            totalOrderValue = totalOrderValue.add(oval);
            totalOutletsPunched += punched;
            totalOutletsAll += totalOl;

            stateStatsList.add(StateStats.builder()
                    .state(state)
                    .totalCalls(tc)
                    .productiveCalls(pc)
                    .productivityPercent(tc > 0 ? round(pc * 100.0 / tc) : 0)
                    .orderCount(oc)
                    .orderQty(oqty)
                    .orderValue(oval)
                    .outletsPunched(punched)
                    .totalOutlets(totalOl)
                    .outletPunchedPercent(totalOl > 0 ? round(punched * 100.0 / totalOl) : 0)
                    .build());
        }

        stateStatsList.sort(Comparator.comparing(StateStats::getState));

        return DashboardStatsResponse.builder()
                .totalTeamMembers(teamCounts[0])
                .activeMembers(teamCounts[1])
                .totalCalls(totalTC)
                .productiveCalls(totalPC)
                .productivityPercent(totalTC > 0 ? round(totalPC * 100.0 / totalTC) : 0)
                .totalOrders(totalOrderCount)
                .totalOrderValue(totalOrderValue)
                .totalOutlets(totalOutletsAll)
                .outletsPunched(totalOutletsPunched)
                .outletPunchedPercent(totalOutletsAll > 0 ? round(totalOutletsPunched * 100.0 / totalOutletsAll) : 0)
                .stateWise(stateStatsList)
                .brandWise(brandStats)
                .build();
    }

    // ---- Team resolution ----

    private Set<String> resolveTeamUserIds(User user) {
        if (user.getRole() == UserRole.ADMIN) {
            return Set.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        ids.add(user.getId());
        if (!user.getRole().isFieldLevel()) {
            userRepository.findByPath(user.getId()).stream()
                    .map(User::getId)
                    .forEach(ids::add);
        }
        return ids;
    }

    private int[] countTeam(User user, Set<String> teamUserIds) {
        if (user.getRole() == UserRole.ADMIN) {
            long total = mongoTemplate.count(new Query(), "users");
            long active = mongoTemplate.count(new Query(Criteria.where("status").is("ACTIVE")), "users");
            return new int[]{(int) total, (int) active};
        }
        if (teamUserIds.isEmpty()) return new int[]{0, 0};
        long active = mongoTemplate.count(
                new Query(Criteria.where("_id").in(teamUserIds).and("status").is("ACTIVE")), "users");
        return new int[]{teamUserIds.size(), (int) active};
    }

    // ---- Visit aggregation: TC/PC by state ----
    // Visit has outletCodes[] -> lookup outlet -> get state from address.state
    // TC = COMPLETED visits, PC = visits with outcome ORDER_TAKEN

    private List<Document> aggregateVisitsByState(Set<String> teamUserIds, String fromDay, String toDay) {
        List<Document> pipeline = new ArrayList<>();

        // Match visits in date range for team
        Document matchDoc = new Document();
        matchDoc.put("visitDay", new Document("$gte", fromDay).append("$lte", toDay));
        matchDoc.put("status", new Document("$in", List.of("COMPLETED", "IN_PROGRESS")));
        if (!teamUserIds.isEmpty()) {
            matchDoc.put("userId", new Document("$in", new ArrayList<>(teamUserIds)));
        }
        pipeline.add(new Document("$match", matchDoc));

        // Lookup outlet to get state
        pipeline.add(new Document("$lookup", new Document()
                .append("from", "outlets")
                .append("localField", "outletCodes")
                .append("foreignField", "outletCode")
                .append("as", "_outlet")));
        pipeline.add(new Document("$unwind", new Document("path", "$_outlet").append("preserveNullAndEmptyArrays", true)));

        // Group by state
        pipeline.add(new Document("$group", new Document()
                .append("_id", "$_outlet.address.state")
                .append("tc", new Document("$sum", 1))
                .append("pc", new Document("$sum", new Document("$cond",
                        List.of(new Document("$eq", List.of("$outcome", "ORDER_TAKEN")), 1, 0))))));

        return mongoTemplate.getDb().getCollection("visits")
                .aggregate(pipeline).into(new ArrayList<>());
    }

    // ---- Order aggregation by state ----

    private List<Document> aggregateOrdersByState(Set<String> teamUserIds, Instant from, Instant to) {
        List<Document> pipeline = new ArrayList<>();

        Document matchDoc = new Document();
        matchDoc.put("orderDate", new Document("$gte", from).append("$lt", to));
        matchDoc.put("status", new Document("$nin", List.of("DRAFT", "CANCELLED")));
        if (!teamUserIds.isEmpty()) {
            matchDoc.put("createdBy", new Document("$in", new ArrayList<>(teamUserIds)));
        }
        pipeline.add(new Document("$match", matchDoc));

        // Lookup outlet to get state (pipeline-based to handle String→ObjectId conversion)
        pipeline.add(new Document("$lookup", new Document()
                .append("from", "outlets")
                .append("let", new Document("oc", "$outletCode"))
                .append("pipeline", List.of(
                        new Document("$match", new Document("$expr",
                                new Document("$eq", List.of(
                                        new Document("$toString", "$_id"),
                                        "$$oc"))))))
                .append("as", "_outlet")));
        pipeline.add(new Document("$unwind", new Document("path", "$_outlet").append("preserveNullAndEmptyArrays", true)));

        // Unwind items to sum quantities
        pipeline.add(new Document("$unwind", "$items"));

        pipeline.add(new Document("$group", new Document()
                .append("_id", "$_outlet.address.state")
                .append("count", new Document("$addToSet", "$_id"))
                .append("qty", new Document("$sum", "$items.quantity"))
                .append("value", new Document("$sum", new Document("$ifNull", List.of("$items.totalAmount", 0))))));

        // Replace count array with its size
        pipeline.add(new Document("$addFields", new Document("count", new Document("$size", "$count"))));

        return mongoTemplate.getDb().getCollection("orders")
                .aggregate(pipeline).into(new ArrayList<>());
    }

    // ---- Order aggregation by brand ----

    private List<BrandStats> aggregateOrdersByBrand(Set<String> teamUserIds, Instant from, Instant to) {
        List<Document> pipeline = new ArrayList<>();

        Document matchDoc = new Document();
        matchDoc.put("orderDate", new Document("$gte", from).append("$lt", to));
        matchDoc.put("status", new Document("$nin", List.of("DRAFT", "CANCELLED")));
        if (!teamUserIds.isEmpty()) {
            matchDoc.put("createdBy", new Document("$in", new ArrayList<>(teamUserIds)));
        }
        pipeline.add(new Document("$match", matchDoc));

        pipeline.add(new Document("$unwind", "$items"));

        // Lookup product by skuCode to get brand
        pipeline.add(new Document("$lookup", new Document()
                .append("from", "products")
                .append("localField", "items.skuCode")
                .append("foreignField", "skuCode")
                .append("as", "_product")));
        pipeline.add(new Document("$unwind", new Document("path", "$_product").append("preserveNullAndEmptyArrays", true)));

        pipeline.add(new Document("$group", new Document()
                .append("_id", new Document("$ifNull", List.of("$_product.brand", "Unknown")))
                .append("qty", new Document("$sum", "$items.quantity"))
                .append("value", new Document("$sum", new Document("$ifNull", List.of("$items.totalAmount", 0))))));

        pipeline.add(new Document("$sort", new Document("value", -1)));

        List<Document> results = mongoTemplate.getDb().getCollection("orders")
                .aggregate(pipeline).into(new ArrayList<>());

        return results.stream().map(d -> BrandStats.builder()
                .brand(d.getString("_id"))
                .orderQty(toInt(d, "qty"))
                .orderValue(toBigDecimal(d, "value"))
                .build()).collect(Collectors.toList());
    }

    // ---- Outlet coverage: unique outlets punched (visited) by state ----

    private Map<String, Long> aggregateOutletsPunched(Set<String> teamUserIds, String fromDay, String toDay) {
        List<Document> pipeline = new ArrayList<>();

        Document matchDoc = new Document();
        matchDoc.put("visitDay", new Document("$gte", fromDay).append("$lte", toDay));
        matchDoc.put("status", new Document("$in", List.of("COMPLETED", "IN_PROGRESS")));
        if (!teamUserIds.isEmpty()) {
            matchDoc.put("userId", new Document("$in", new ArrayList<>(teamUserIds)));
        }
        pipeline.add(new Document("$match", matchDoc));

        pipeline.add(new Document("$unwind", "$outletCodes"));

        // Unique outlets
        pipeline.add(new Document("$group", new Document()
                .append("_id", "$outletCodes")));

        // Lookup outlet for state
        pipeline.add(new Document("$lookup", new Document()
                .append("from", "outlets")
                .append("localField", "_id")
                .append("foreignField", "outletCode")
                .append("as", "_outlet")));
        pipeline.add(new Document("$unwind", new Document("path", "$_outlet").append("preserveNullAndEmptyArrays", true)));

        pipeline.add(new Document("$group", new Document()
                .append("_id", "$_outlet.address.state")
                .append("count", new Document("$sum", 1))));

        List<Document> results = mongoTemplate.getDb().getCollection("visits")
                .aggregate(pipeline).into(new ArrayList<>());

        Map<String, Long> map = new LinkedHashMap<>();
        for (Document d : results) {
            String state = d.getString("_id");
            if (state != null) map.put(state, toLong(d, "count"));
        }
        return map;
    }

    // ---- Total active outlets by state (scope = admin: all, manager: team's territories) ----

    private Map<String, Long> countActiveOutletsByState(Set<String> teamUserIds, User user) {
        List<Document> pipeline = new ArrayList<>();

        Document matchDoc = new Document("status", "ACTIVE");
        // For non-admin, limit to outlets accessible by the team
        if (user.getRole() != UserRole.ADMIN && !teamUserIds.isEmpty()) {
            matchDoc.put("$or", List.of(
                    new Document("userPath", new Document("$in", new ArrayList<>(teamUserIds))),
                    new Document("createdBy", new Document("$in", new ArrayList<>(teamUserIds)))
            ));
        }
        pipeline.add(new Document("$match", matchDoc));

        pipeline.add(new Document("$group", new Document()
                .append("_id", "$address.state")
                .append("count", new Document("$sum", 1))));

        List<Document> results = mongoTemplate.getDb().getCollection("outlets")
                .aggregate(pipeline).into(new ArrayList<>());

        Map<String, Long> map = new LinkedHashMap<>();
        for (Document d : results) {
            String state = d.getString("_id");
            if (state != null) map.put(state, toLong(d, "count"));
        }
        return map;
    }

    // ---- Helpers ----

    private static long toLong(Document d, String key) {
        Object v = d.get(key);
        if (v instanceof Number n) return n.longValue();
        return 0;
    }

    private static int toInt(Document d, String key) {
        Object v = d.get(key);
        if (v instanceof Number n) return n.intValue();
        return 0;
    }

    private static BigDecimal toBigDecimal(Document d, String key) {
        Object v = d.get(key);
        if (v instanceof Number n) return BigDecimal.valueOf(n.doubleValue()).setScale(2, RoundingMode.HALF_UP);
        if (v instanceof org.bson.types.Decimal128 dec) return dec.bigDecimalValue().setScale(2, RoundingMode.HALF_UP);
        return BigDecimal.ZERO;
    }

    private static double round(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
