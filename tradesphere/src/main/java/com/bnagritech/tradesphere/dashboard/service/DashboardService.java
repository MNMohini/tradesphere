package com.bnagritech.tradesphere.dashboard.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.dashboard.dto.DashboardStatsResponse;

import java.time.LocalDate;

public interface DashboardService {

    DashboardStatsResponse getStats(User currentUser, LocalDate from, LocalDate to);
}
