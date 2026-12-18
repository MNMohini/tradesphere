package com.bnagritech.tradesphere.dashboard.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DashboardStatsResponse {

    // Team overview
    private int totalTeamMembers;
    private int activeMembers;

    // Visit summary (TC = Total Calls, PC = Productive Calls)
    private long totalCalls;
    private long productiveCalls;
    private double productivityPercent;

    // Order summary
    private long totalOrders;
    private BigDecimal totalOrderValue;

    // Outlet coverage
    private long totalOutlets;
    private long outletsPunched;
    private double outletPunchedPercent;

    // Breakdowns
    private List<StateStats> stateWise;
    private List<BrandStats> brandWise;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class StateStats {
        private String state;
        private long totalCalls;
        private long productiveCalls;
        private double productivityPercent;
        private long orderCount;
        private int orderQty;
        private BigDecimal orderValue;
        private long outletsPunched;
        private long totalOutlets;
        private double outletPunchedPercent;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class BrandStats {
        private String brand;
        private int orderQty;
        private BigDecimal orderValue;
    }
}
