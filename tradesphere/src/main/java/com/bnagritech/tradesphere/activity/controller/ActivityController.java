package com.bnagritech.tradesphere.activity.controller;

import com.bnagritech.tradesphere.activity.dto.ActivityResponse;
import com.bnagritech.tradesphere.activity.dto.ActivitySearchRequest;
import com.bnagritech.tradesphere.activity.dto.ActivitySummaryResponse;
import com.bnagritech.tradesphere.activity.dto.AddLeadsRequest;
import com.bnagritech.tradesphere.activity.dto.CancelActivityRequest;
import com.bnagritech.tradesphere.activity.dto.CompleteActivityRequest;
import com.bnagritech.tradesphere.activity.dto.CreateActivityRequest;
import com.bnagritech.tradesphere.activity.dto.LeadResponse;
import com.bnagritech.tradesphere.activity.dto.PlanActivityRequest;
import com.bnagritech.tradesphere.activity.dto.ReviewActivityRequest;
import com.bnagritech.tradesphere.activity.dto.ReviewPlanRequest;
import com.bnagritech.tradesphere.activity.dto.StartActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateLeadOutcomeRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateProductOutcomeRequest;
import com.bnagritech.tradesphere.activity.service.ActivityService;
import com.bnagritech.tradesphere.auth.model.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/activities")
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    // POST /api/activities                 record a finished activity straight away (no plan)
    @PostMapping
    public ResponseEntity<ActivityResponse> createActivity(
            @Valid @RequestBody CreateActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.createActivity(request, currentUser));
    }

    // POST /api/activities/plan-> plan an activity at an outlet, mall, park, trade fair ...
    @PostMapping("/plan")
    public ResponseEntity<ActivityResponse> planActivity(
            @Valid @RequestBody PlanActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.planActivity(request, currentUser));
    }

    // POST /api/activities/{activityId}/start
    @PostMapping("/{activityId}/start")
    public ResponseEntity<ActivityResponse> startActivity(
            @PathVariable String activityId,
            @Valid @RequestBody StartActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.startActivity(activityId, request, currentUser));
    }

    // POST /api/activities/{activityId}/leads      customers met, with orders and sales
    @PostMapping("/{activityId}/leads")
    public ResponseEntity<List<LeadResponse>> addLeads(
            @PathVariable String activityId,
            @Valid @RequestBody AddLeadsRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.addLeads(activityId, request, currentUser));
    }

    // GET /api/activities/{activityId}/leads
    @GetMapping("/{activityId}/leads")
    public ResponseEntity<List<LeadResponse>> getLeads(
            @PathVariable String activityId,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.getLeads(activityId, currentUser));
    }

    // PATCH /api/activities/{activityId}/leads/{leadId}/outcome   recorder marks an order as DELIVERED
    @PatchMapping("/{activityId}/leads/{leadId}/outcome")
    public ResponseEntity<LeadResponse> updateLeadOutcome(
            @PathVariable String activityId,
            @PathVariable String leadId,
            @Valid @RequestBody UpdateLeadOutcomeRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.updateLeadOutcome(activityId, leadId, request, currentUser));
    }

    // PATCH /api/activities/{activityId}/products/outcome   recorder marks one product of a sale or order, e.g. ORDER_PLACED -> DELIVERED
    @PatchMapping("/{activityId}/products/outcome")
    public ResponseEntity<ActivityResponse> updateProductOutcome(
            @PathVariable String activityId,
            @Valid @RequestBody UpdateProductOutcomeRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.updateProductOutcome(activityId, request, currentUser));
    }

    // POST /api/activities/{activityId}/complete   photos + products -> SUBMITTED to the manager
    @PostMapping("/{activityId}/complete")
    public ResponseEntity<ActivityResponse> completeActivity(
            @PathVariable String activityId,
            @Valid @RequestBody CompleteActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.completeActivity(activityId, request, currentUser));
    }

    // POST /api/activities/{activityId}/cancel
    @PostMapping("/{activityId}/cancel")
    public ResponseEntity<ActivityResponse> cancelActivity(
            @PathVariable String activityId,
            @Valid @RequestBody CancelActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.cancelActivity(activityId, request, currentUser));
    }

    // GET /api/activities?mine=true&status=PLANNED&venueType=TRADE_FAIR&fromDate=2026-11-01&toDate=2026-11-07
    @GetMapping
    public ResponseEntity<List<ActivitySummaryResponse>> searchActivities(
            @Valid @ModelAttribute ActivitySearchRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.searchActivities(request, currentUser));
    }

    // GET /api/activities/{activityId}
    @GetMapping("/{activityId}")
    public ResponseEntity<ActivityResponse> getActivityById(
            @PathVariable String activityId,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.getActivityById(activityId, currentUser));
    }

    // PUT /api/activities/{activityId}
    @PutMapping("/{activityId}")
    public ResponseEntity<ActivityResponse> updateActivity(
            @PathVariable String activityId,
            @Valid @RequestBody UpdateActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.updateActivity(activityId, request, currentUser));
    }

    // GET /api/activities/plan-approvals   plans waiting for the caller's approval (managers)
    @GetMapping("/plan-approvals")
    public ResponseEntity<List<ActivitySummaryResponse>> planApprovals(@AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.listPlanApprovals(currentUser));
    }

    // PATCH /api/activities/{activityId}/approve-plan
    @PatchMapping("/{activityId}/approve-plan")
    public ResponseEntity<ActivityResponse> approvePlan(
            @PathVariable String activityId,
            @Valid @RequestBody ReviewPlanRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.approvePlan(activityId, request, currentUser));
    }

    // PATCH /api/activities/{activityId}/review
    @PatchMapping("/{activityId}/review")
    public ResponseEntity<ActivityResponse> reviewActivity(
            @PathVariable String activityId,
            @Valid @RequestBody ReviewActivityRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(activityService.reviewActivity(activityId, request, currentUser));
    }
}
