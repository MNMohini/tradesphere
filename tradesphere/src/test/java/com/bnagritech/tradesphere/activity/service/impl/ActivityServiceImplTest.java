package com.bnagritech.tradesphere.activity.service.impl;

import com.bnagritech.tradesphere.activity.dto.ActivityProductRequest;
import com.bnagritech.tradesphere.activity.dto.ActivityResponse;
import com.bnagritech.tradesphere.activity.dto.ActivitySearchRequest;
import com.bnagritech.tradesphere.activity.dto.ActivitySummaryResponse;
import com.bnagritech.tradesphere.activity.dto.AddLeadsRequest;
import com.bnagritech.tradesphere.activity.dto.LeadItemRequest;
import com.bnagritech.tradesphere.activity.dto.LeadRequest;
import com.bnagritech.tradesphere.activity.dto.LeadResponse;
import com.bnagritech.tradesphere.activity.dto.UpdateLeadOutcomeRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateProductOutcomeRequest;
import com.bnagritech.tradesphere.activity.model.ActivityProduct;
import com.bnagritech.tradesphere.activity.dto.CompleteActivityRequest;
import com.bnagritech.tradesphere.activity.dto.CreateActivityRequest;
import com.bnagritech.tradesphere.activity.dto.PlanActivityRequest;
import com.bnagritech.tradesphere.activity.dto.CancelActivityRequest;
import com.bnagritech.tradesphere.activity.dto.ReviewActivityRequest;
import com.bnagritech.tradesphere.activity.dto.ReviewPlanRequest;
import com.bnagritech.tradesphere.activity.dto.StartActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateActivityRequest;
import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.activity.model.ActivityLead;
import com.bnagritech.tradesphere.activity.repository.ActivityFilter;
import com.bnagritech.tradesphere.activity.repository.ActivityLeadRepository;
import com.bnagritech.tradesphere.activity.repository.ActivityRepository;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.DisplayType;
import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import com.bnagritech.tradesphere.common.enums.ProductStatus;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.VenueType;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.imagekit.dto.MediaFolder;
import com.bnagritech.tradesphere.imagekit.dto.MediaRef;
import com.bnagritech.tradesphere.imagekit.service.ImageKitService;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Who can see and change an activity, the start guard, search scope, facings and the outlet lookup. */
class ActivityServiceImplTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private ActivityRepository activityRepository;
    private ActivityLeadRepository leadRepository;
    private OutletRepository outletRepository;
    private ProductRepository productRepository;
    private ImageKitService imageKitService;
    private UserRepository userRepository;
    private ActivityServiceImpl service;

    // Stored activities carry the login name; userPath carries Mongo ids
    private User promoter;        // login "ravi", id "u1", reports to manager "m1"
    private User otherPromoter;   // login "meena", id "u2", also reports to "m1"
    private User areaManager;     // login "asha", id "m1"
    private User admin;

    @BeforeEach
    void setUp() {
        activityRepository = mock(ActivityRepository.class);
        leadRepository = mock(ActivityLeadRepository.class);
        outletRepository = mock(OutletRepository.class);
        productRepository = mock(ProductRepository.class);
        imageKitService = mock(ImageKitService.class);
        userRepository = mock(UserRepository.class);
        service = new ActivityServiceImpl(activityRepository, leadRepository, outletRepository, productRepository,
                mock(VisitRepository.class), imageKitService, mock(TerritoryRepository.class),
                mock(SequenceGenerator.class), userRepository);

        promoter = user("u1", "ravi", UserRole.PROMOTER);
        otherPromoter = user("u2", "meena", UserRole.PROMOTER);
        areaManager = user("m1", "asha", UserRole.AREA_MANAGER);
        admin = user("a1", "admin", UserRole.ADMIN);

        when(activityRepository.save(any(Activity.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ---- Ownership and visibility ----

    @Test
    void promoterCanStartTheirOwnPlannedActivity() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.PLANNED, "ravi", List.of("m1"))));

        ActivityResponse started = service.startActivity("a1", startAt(), promoter);

        assertEquals(ActivityStatus.IN_PROGRESS, started.getStatus());
    }

    @Test
    void anotherPromoterCannotStartSomeonesActivity() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.PLANNED, "ravi", List.of("m1"))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.startActivity("a1", startAt(), otherPromoter));
        assertEquals(404, e.getStatusCode().value());
    }

    @Test
    void managerCanViewActivityOfThePersonBelowThemButNotOutsiders() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"))));

        assertEquals("a1", service.getActivityById("a1", areaManager).getId());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.getActivityById("a1", otherPromoter));
        assertEquals(404, e.getStatusCode().value());
    }

    @Test
    void customerMobileIsFullOnlyForTheRecorderAndMaskedForTheManager() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"))));
        ActivityLead lead = ActivityLead.builder()
                .id("l1").mobileNumber("9876543210").userName("ravi").build();
        when(leadRepository.findByActivityIdOrderByRecordedAtAsc("a1")).thenReturn(List.of(lead));

        assertEquals("9876543210", service.getLeads("a1", promoter).get(0).getMobileNumber());
        assertEquals("98XXXXX210", service.getLeads("a1", areaManager).get(0).getMobileNumber());
    }

    // ---- Start guard ----

    @Test
    void secondActivityCannotStartWhileOneIsInProgressAndTheGuardSearchesByLoginName() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.PLANNED, "ravi", List.of("m1"))));
        when(activityRepository.search(any(ActivityFilter.class)))
                .thenReturn(List.of(activity("a0", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"))));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.startActivity("a1", startAt(), promoter));
        assertEquals(409, e.getStatusCode().value());

        ArgumentCaptor<ActivityFilter> filter = ArgumentCaptor.forClass(ActivityFilter.class);
        verify(activityRepository).search(filter.capture());
        assertEquals("ravi", filter.getValue().recordedBy());
        assertEquals(ActivityStatus.IN_PROGRESS, filter.getValue().status());
    }

    // ---- Search scope ----

    @Test
    void promoterSearchIsScopedToOwnAndBelowByLoginNameAndId() {
        service.searchActivities(new ActivitySearchRequest(), promoter);

        ActivityFilter filter = capturedSearch();
        assertEquals("ravi", filter.viewerUserName());
        assertEquals("u1", filter.viewerId());
        assertNull(filter.recordedBy());
    }

    @Test
    void mineFilterUsesTheLoginName() {
        service.searchActivities(ActivitySearchRequest.builder().mine(true).build(), promoter);

        ActivityFilter filter = capturedSearch();
        assertEquals("ravi", filter.recordedBy());
        assertEquals("ravi", filter.viewerUserName());
    }

    @Test
    void managerFilterByPersonIgnoresCaseBecauseLoginNamesAreLowerCase() {
        service.searchActivities(ActivitySearchRequest.builder().userName("Ravi").build(), areaManager);

        assertEquals("ravi", capturedSearch().recordedBy());
    }

    @Test
    void adminSearchHasNoViewerScope() {
        service.searchActivities(new ActivitySearchRequest(), admin);

        ActivityFilter filter = capturedSearch();
        assertNull(filter.viewerUserName());
        assertNull(filter.viewerId());
    }

    // ---- Facings ----

    @Test
    void facingsSentWithoutQuantityAreSavedOnTheActivity() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        inProgress.setStartedAt(Instant.now().minusSeconds(600));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = product("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));

        CompleteActivityRequest request = CompleteActivityRequest.builder()
                .products(List.of(ActivityProductRequest.builder().skuCode("SKU1").facings(4).build()))
                .build();
        ActivityResponse done = service.completeActivity("a1", request, promoter);

        assertEquals(ActivityStatus.SUBMITTED, done.getStatus());
        assertEquals(4, done.getProducts().get(0).getFacings().intValue());
        assertNull(done.getProducts().get(0).getQuantity());
    }

    // ---- Outlet lookup ----

    @Test
    void outletCanBeSentByItsMongoIdOrByItsOutletCode() {
        String mongoId = "65f0c0ffee0000000000abcd";
        Outlet outlet = outlet(mongoId, "OUT1");
        when(outletRepository.findById(mongoId)).thenReturn(Optional.of(outlet));
        when(outletRepository.findByOutletCode("OUT1")).thenReturn(Optional.of(outlet));

        ActivityResponse byId = service.planActivity(outletPlan(mongoId), promoter);
        ActivityResponse byCode = service.planActivity(outletPlan("OUT1"), promoter);

        // The activity always keeps the outlet's business code, whichever way it was sent
        assertEquals("OUT1", byId.getOutletCode());
        assertEquals("OUT1", byCode.getOutletCode());
        assertEquals("Sharma General Store", byCode.getOutletName());
    }

    @Test
    void unknownOutletIsRefused() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.planActivity(outletPlan("NOPE"), promoter));
        assertEquals(400, e.getStatusCode().value());
        assertTrue(e.getReason().contains("Outlet not found"), e.getReason());
    }

    // ---- Edit window ----

    @Test
    void editWindowMessageStatesTheWindowTheCodeActuallyUses() {
        Activity submitted = activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"));
        submitted.setCreatedAt(Instant.now().minus(Duration.ofDays(3)));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(submitted));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateActivity("a1", UpdateActivityRequest.builder().build(), promoter));
        assertTrue(e.getReason().contains("within 48 hours"), e.getReason());
    }

    // ---- Approval after a move, and the team ----

    @Test
    void managerAboveTheOwnerTodayCanVerifyAnActivityRecordedBeforeTheMove() {
        // Recorded while ravi reported to "old" (the snapshot); ravi now reports to asha (m1)
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("old"))));
        User ravi = userWithPath("u1", "ravi", List.of("m1"));
        when(userRepository.findByUserName("ravi")).thenReturn(Optional.of(ravi));

        ActivityResponse reviewed = service.reviewActivity("a1",
                ReviewActivityRequest.builder().status(ActivityStatus.VERIFIED).build(), areaManager);

        assertEquals(ActivityStatus.VERIFIED, reviewed.getStatus());
        assertEquals("asha", reviewed.getReviewedByName());
    }

    @Test
    void managerNotAboveTheOwnerCannotSeeOrVerifyTheActivity() {
        User outsider = user("x9", "bilal", UserRole.AREA_MANAGER);
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"))));
        User ravi = userWithPath("u1", "ravi", List.of("m1"));
        when(userRepository.findByUserName("ravi")).thenReturn(Optional.of(ravi));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.reviewActivity("a1",
                        ReviewActivityRequest.builder().status(ActivityStatus.VERIFIED).build(), outsider));
        assertEquals(404, e.getStatusCode().value());
    }

    @Test
    void reviewerSearchIncludesThePeopleBelowThemToday() {
        User ravi = userWithPath("u1", "ravi", List.of("m1"));
        when(userRepository.findByPath("m1")).thenReturn(List.of(ravi));

        service.searchActivities(new ActivitySearchRequest(), areaManager);

        ActivityFilter filter = capturedSearch();
        assertEquals("asha", filter.viewerUserName());
        assertEquals("m1", filter.viewerId());
        assertEquals(List.of("ravi"), filter.teamUserNames());
    }

    // ---- Correction after a rejection ----

    @Test
    void rejectedActivityCanBeCorrectedForTheWindowAfterItWasSentBack() {
        Activity rejected = activity("a1", ActivityStatus.REJECTED, "ravi", List.of("m1"));
        rejected.setCreatedAt(Instant.now().minus(Duration.ofDays(5)));    // recorded five days ago
        rejected.setReviewedAt(Instant.now().minus(Duration.ofHours(2)));  // sent back two hours ago
        when(activityRepository.findById("a1")).thenReturn(Optional.of(rejected));

        ActivityResponse updated = service.updateActivity("a1",
                UpdateActivityRequest.builder().description("Photo retaken").build(), promoter);

        assertEquals(ActivityStatus.SUBMITTED, updated.getStatus());
    }

    @Test
    void rejectedActivityCannotBeCorrectedLongAfterItWasSentBack() {
        Activity rejected = activity("a1", ActivityStatus.REJECTED, "ravi", List.of("m1"));
        rejected.setCreatedAt(Instant.now().minus(Duration.ofDays(30)));
        rejected.setReviewedAt(Instant.now().minus(Duration.ofDays(3)));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(rejected));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateActivity("a1", UpdateActivityRequest.builder().build(), promoter));
        assertEquals(400, e.getStatusCode().value());
    }

    // ---- Photos ----

    @Test
    void photosSentWhenRecordingAreSavedOnTheActivity() {
        stubPhoto("f1");
        CreateActivityRequest r = CreateActivityRequest.builder()
                .type(ActivityType.SHELF_ARRANGEMENT)
                .venueType(VenueType.MALL)
                .venueName("Phoenix Mall")
                .photoFileIds(List.of("f1"))
                .build();

        ActivityResponse recorded = service.createActivity(r, promoter);

        assertEquals(1, recorded.getPhotos().size());
        assertEquals("f1", recorded.getPhotos().get(0).getFileId());
    }

    @Test
    void photosSentWhenCompletingAPlannedActivityAreSaved() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        inProgress.setStartedAt(Instant.now().minusSeconds(600));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        stubPhoto("f2");

        ActivityResponse done = service.completeActivity("a1",
                CompleteActivityRequest.builder().photoFileIds(List.of("f2")).build(), promoter);

        assertEquals(ActivityStatus.SUBMITTED, done.getStatus());
        assertEquals(1, done.getPhotos().size());
        assertEquals("f2", done.getPhotos().get(0).getFileId());
    }

    // ---- Plan approval ----

    @Test
    void aNewPlanIsSentForApprovalInsteadOfBeingReadyToStart() {
        ActivityResponse planned = service.planActivity(mallPlan(), promoter);

        assertEquals(ActivityStatus.PENDING_APPROVAL, planned.getStatus());
    }

    @Test
    void aPlanWaitingForApprovalCannotBeStarted() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(pendingPlan("a1", "ravi", List.of("m1"), today())));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.startActivity("a1", startAt(), promoter));
        assertEquals(400, e.getStatusCode().value());
        assertTrue(e.getReason().contains("waiting for manager approval"), e.getReason());
    }

    @Test
    void approvedPlanCanBeStartedByThePromoter() {
        Activity plan = pendingPlan("a1", "ravi", List.of("m1"), today());
        when(activityRepository.findById("a1")).thenReturn(Optional.of(plan));

        ActivityResponse approved = service.approvePlan("a1", planReview(true, null), areaManager);
        assertEquals(ActivityStatus.PLANNED, approved.getStatus());
        assertEquals("asha", approved.getReviewedByName());

        ActivityResponse started = service.startActivity("a1", startAt(), promoter);
        assertEquals(ActivityStatus.IN_PROGRESS, started.getStatus());
    }

    @Test
    void managerSendsAPlanBackWithAReason() {
        Activity plan = pendingPlan("a1", "ravi", List.of("m1"), today());
        when(activityRepository.findById("a1")).thenReturn(Optional.of(plan));

        ActivityResponse back = service.approvePlan("a1", planReview(false, "Wrong outlet, use OUT2"), areaManager);

        assertEquals(ActivityStatus.REJECTED, back.getStatus());
        assertEquals("Wrong outlet, use OUT2", plan.getReviewRemarks());
    }

    @Test
    void sendingAPlanBackNeedsAReason() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(pendingPlan("a1", "ravi", List.of("m1"), today())));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.approvePlan("a1", planReview(false, "  "), areaManager));
        assertEquals(400, e.getStatusCode().value());
    }

    @Test
    void promoterCannotApproveTheirOwnPlan() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(pendingPlan("a1", "ravi", List.of("m1"), today())));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.approvePlan("a1", planReview(true, null), promoter));
        assertEquals(403, e.getStatusCode().value());
    }

    @Test
    void onlyAPlanWaitingForApprovalCanBeApproved() {
        Activity alreadyApproved = pendingPlan("a1", "ravi", List.of("m1"), today());
        alreadyApproved.setStatus(ActivityStatus.PLANNED);
        when(activityRepository.findById("a1")).thenReturn(Optional.of(alreadyApproved));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.approvePlan("a1", planReview(true, null), areaManager));
        assertEquals(400, e.getStatusCode().value());
    }

    @Test
    void aPlanForAPastDayCannotBeApproved() {
        when(activityRepository.findById("a1")).thenReturn(Optional.of(
                pendingPlan("a1", "ravi", List.of("m1"), LocalDate.now(IST).minusDays(1).toString())));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.approvePlan("a1", planReview(true, null), areaManager));
        assertEquals(400, e.getStatusCode().value());
    }

    @Test
    void aPlanSentBackIsCorrectedAndGoesBackForApproval() {
        Activity plan = pendingPlan("a1", "ravi", List.of("m1"), LocalDate.now(IST).plusDays(2).toString());
        plan.setStatus(ActivityStatus.REJECTED);
        plan.setReviewedBy("m1");
        plan.setReviewRemarks("Wrong outlet");
        plan.setCreatedAt(Instant.now().minus(Duration.ofDays(10)));  // far past the 48-hour window
        plan.setReviewedAt(Instant.now().minus(Duration.ofDays(3)));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(plan));

        ActivityResponse updated = service.updateActivity("a1",
                UpdateActivityRequest.builder().description("Now at OUT2").build(), promoter);

        assertEquals(ActivityStatus.PENDING_APPROVAL, updated.getStatus());
        assertNull(plan.getReviewRemarks());
    }

    @Test
    void aPlanWaitingForApprovalCanBeCancelledByThePromoter() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(pendingPlan("a1", "ravi", List.of("m1"), today())));

        ActivityResponse cancelled = service.cancelActivity("a1",
                CancelActivityRequest.builder().reason("Not needed").build(), promoter);

        assertEquals(ActivityStatus.CANCELLED, cancelled.getStatus());
    }

    @Test
    void theNightlyJobMarksPlansNeverApprovedOrStartedAsMissed() {
        String yesterday = LocalDate.now(IST).minusDays(1).toString();
        Activity pending = pendingPlan("a1", "ravi", List.of("m1"), yesterday);
        when(activityRepository.findByStatusAndActivityDayLessThan(ActivityStatus.PENDING_APPROVAL, today()))
                .thenReturn(List.of(pending));

        assertEquals(1, service.markMissedActivities());
        assertEquals(ActivityStatus.MISSED, pending.getStatus());
    }

    // ---- The manager's queue of plans to approve ----

    @Test
    void managerQueueShowsPlansWaitingForApprovalForTheNextDays() {
        Activity plan = pendingPlan("a1", "ravi", List.of("m1"), LocalDate.now(IST).plusDays(2).toString());
        when(activityRepository.search(any(ActivityFilter.class))).thenReturn(List.of(plan));

        List<ActivitySummaryResponse> queue = service.listPlanApprovals(areaManager);

        assertEquals(1, queue.size());
        assertEquals(ActivityStatus.PENDING_APPROVAL, queue.get(0).getStatus());
        assertEquals("ravi", queue.get(0).getUserName());
        ActivityFilter filter = capturedSearch();
        assertEquals(ActivityStatus.PENDING_APPROVAL, filter.status());
        assertEquals(today(), filter.fromDay());
        assertEquals(LocalDate.now(IST).plusDays(60).toString(), filter.toDay());
    }

    @Test
    void promoterHasNoApprovalQueue() {
        assertTrue(service.listPlanApprovals(promoter).isEmpty());
        verify(activityRepository, never()).search(any(ActivityFilter.class));
    }

    @Test
    void managerDoesNotSeeTheirOwnPlanInTheQueue() {
        Activity own = pendingPlan("a2", "asha", List.of("m1"), LocalDate.now(IST).plusDays(1).toString());
        when(activityRepository.search(any(ActivityFilter.class))).thenReturn(List.of(own));

        assertTrue(service.listPlanApprovals(areaManager).isEmpty());
    }

    // ---- Customer's order outcome once the order is received ----

    @Test
    void recorderMarksAPlacedOrderAsDelivered() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"))));
        when(leadRepository.findById("l1")).thenReturn(Optional.of(lead("l1", "ravi", OrderOutcome.ORDER_PLACED)));
        when(leadRepository.save(any(ActivityLead.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LeadResponse delivered = service.updateLeadOutcome("a1", "l1",
                UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), promoter);

        assertEquals(OrderOutcome.DELIVERED, delivered.getOutcome());
    }

    @Test
    void anotherPromoterCannotChangeSomeoneElsesCustomer() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"))));
        when(leadRepository.findById("l1")).thenReturn(Optional.of(lead("l1", "ravi", OrderOutcome.ORDER_PLACED)));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateLeadOutcome("a1", "l1",
                        UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), otherPromoter));
        assertEquals(404, e.getStatusCode().value());
        verify(leadRepository, never()).save(any(ActivityLead.class));
    }

    @Test
    void managerCannotChangeACustomerOutcome() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateLeadOutcome("a1", "l1",
                        UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), areaManager));
        assertEquals(403, e.getStatusCode().value());
    }

    @Test
    void onlyAnOrderPlacedCustomerCanBeMarkedDelivered() {
        when(activityRepository.findById("a1"))
                .thenReturn(Optional.of(activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"))));
        when(leadRepository.findById("l1")).thenReturn(Optional.of(lead("l1", "ravi", OrderOutcome.SOLD)));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateLeadOutcome("a1", "l1",
                        UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), promoter));
        assertEquals(400, e.getStatusCode().value());
        verify(leadRepository, never()).save(any(ActivityLead.class));
    }

    // ---- Customers: leads, or sales and orders in the products ----

    @Test
    void interestedCustomerIsSavedAsALeadAndNotInTheProducts() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        when(leadRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        List<LeadResponse> recorded = service.addLeads("a1",
                recordCustomers(customerRequest("9876543210", OrderOutcome.INTERESTED)), promoter);

        verify(leadRepository).saveAll(anyList());
        assertEquals(OrderOutcome.INTERESTED, recorded.get(0).getOutcome());
        assertTrue(inProgress.getProducts().isEmpty());
        assertEquals(1, inProgress.getLeadCount());
    }

    @Test
    void soldCustomerIsSavedInTheActivityProductsAndNotAsALead() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));

        service.addLeads("a1", recordCustomers(saleRequest("9876543210", OrderOutcome.SOLD, "SKU1", 2)), promoter);

        verify(leadRepository, never()).saveAll(anyList());
        assertEquals(1, inProgress.getProducts().size());
        ActivityProduct line = inProgress.getProducts().get(0);
        assertEquals(OrderOutcome.SOLD, line.getOutcome());
        assertEquals("SKU1", line.getSkuCode());
        assertEquals(2, line.getQuantity().intValue());
        assertEquals(new BigDecimal("200.00"), line.getAmount());
        assertTrue(line.getLeadNumber().startsWith("LD-"));
        assertEquals("9876543210", line.getMobileNumber());
        assertEquals("Will call on Friday", line.getRemarks());
        assertEquals(1, inProgress.getSoldCount());
        assertEquals(new BigDecimal("200.00"), inProgress.getSalesAmount());
    }

    @Test
    void aCustomerWithASaleCannotBeRecordedAgainInTheSameActivity() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));
        service.addLeads("a1", recordCustomers(saleRequest("9876543210", OrderOutcome.SOLD, "SKU1", 1)), promoter);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.addLeads("a1",
                        recordCustomers(customerRequest("9876543210", OrderOutcome.INTERESTED)), promoter));
        assertEquals(400, e.getStatusCode().value());
        assertTrue(e.getReason().contains("already recorded"), e.getReason());
    }

    @Test
    void completingTheActivityKeepsTheSalesAlreadyRecorded() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        inProgress.setStartedAt(Instant.now().minusSeconds(600));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));
        service.addLeads("a1", recordCustomers(saleRequest("9876543210", OrderOutcome.SOLD, "SKU1", 1)), promoter);

        service.completeActivity("a1", CompleteActivityRequest.builder()
                .products(List.of(ActivityProductRequest.builder().skuCode("SKU1").facings(4).build()))
                .build(), promoter);

        assertEquals(2, inProgress.getProducts().size());
        assertNull(inProgress.getProducts().get(0).getOutcome());                        // the display line
        assertEquals(4, inProgress.getProducts().get(0).getFacings().intValue());
        assertEquals(OrderOutcome.SOLD, inProgress.getProducts().get(1).getOutcome());   // the sale is kept
    }

    @Test
    void aDisplaySetupStillNeedsADisplayedProductEvenWhenItHasSales() {
        Activity setup = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        setup.setType(ActivityType.PRODUCT_DISPLAY_SETUP);
        setup.setDisplayType(DisplayType.END_CAP);
        setup.setStartedAt(Instant.now().minusSeconds(600));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(setup));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));
        service.addLeads("a1", recordCustomers(saleRequest("9876543210", OrderOutcome.SOLD, "SKU1", 1)), promoter);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.completeActivity("a1", CompleteActivityRequest.builder().build(), promoter));
        assertEquals(400, e.getStatusCode().value());
        assertTrue(e.getReason().contains("At least one product"), e.getReason());
    }

    @Test
    void recorderMarksAnOrderTakenAsDeliveredInTheProducts() {
        Activity inProgress = activityWithAnOrder();
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        LeadResponse delivered = service.updateLeadOutcome("a1", leadNumber,
                UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), promoter);

        assertEquals(OrderOutcome.DELIVERED, delivered.getOutcome());
        assertEquals(OrderOutcome.DELIVERED, inProgress.getProducts().get(0).getOutcome());
    }

    @Test
    void wholeOrderDeliveredMovesItsAmountFromOrdersToSales() {
        Activity inProgress = activityWithAnOrder();
        assertEquals(new BigDecimal("300.00"), inProgress.getOrderAmount());
        assertEquals(1, inProgress.getOrderCount());
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        service.updateLeadOutcome("a1", leadNumber,
                UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), promoter);

        assertEquals(new BigDecimal("300.00"), inProgress.getSalesAmount());
        assertEquals(1, inProgress.getSoldCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(inProgress.getOrderAmount()));
        assertEquals(0, inProgress.getOrderCount());
    }

    @Test
    void anotherPromoterCannotChangeAnOrderInTheProducts() {
        Activity inProgress = activityWithAnOrder();
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateLeadOutcome("a1", leadNumber,
                        UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), otherPromoter));
        assertEquals(404, e.getStatusCode().value());
        assertEquals(OrderOutcome.ORDER_PLACED, inProgress.getProducts().get(0).getOutcome());
    }

    @Test
    void mobileNumberOfASaleIsFullForTheRecorderAndMaskedForTheManager() {
        Activity inProgress = activityWithAnOrder();

        assertEquals("98XXXXX210", service.getActivityById("a1", areaManager).getProducts().get(0).getMobileNumber());
        assertEquals("9876543210", service.getActivityById("a1", promoter).getProducts().get(0).getMobileNumber());
        // masking only changes the response: the number is kept in full on the activity
        assertEquals("9876543210", inProgress.getProducts().get(0).getMobileNumber());
    }

    // ---- One product's outcome, updated on its own ----

    @Test
    void recorderMarksOneProductOfACustomerAsDeliveredAndTheOtherStaysAsItIs() {
        Activity inProgress = activityWithTwoOrderedProducts();
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        ActivityResponse updated = service.updateProductOutcome("a1",
                productOutcome(leadNumber, "SKU1", OrderOutcome.DELIVERED), promoter);

        assertEquals(OrderOutcome.DELIVERED, updated.getProducts().get(0).getOutcome());
        assertEquals(OrderOutcome.ORDER_PLACED, updated.getProducts().get(1).getOutcome());
    }

    @Test
    void anotherPromoterCannotUpdateAProduct() {
        Activity inProgress = activityWithAnOrder();
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateProductOutcome("a1", productOutcome(leadNumber, "SKU1", OrderOutcome.DELIVERED),
                        otherPromoter));
        assertEquals(404, e.getStatusCode().value());
        assertEquals(OrderOutcome.ORDER_PLACED, inProgress.getProducts().get(0).getOutcome());
    }

    @Test
    void aSoldProductCannotBeChangedToDelivered() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));
        service.addLeads("a1", recordCustomers(saleRequest("9876543210", OrderOutcome.SOLD, "SKU1", 1)), promoter);
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateProductOutcome("a1", productOutcome(leadNumber, "SKU1", OrderOutcome.DELIVERED),
                        promoter));
        assertEquals(400, e.getStatusCode().value());
        assertEquals(OrderOutcome.SOLD, inProgress.getProducts().get(0).getOutcome());
    }

    @Test
    void customerWideChangeIsRefusedWhenTheirProductsAreAtDifferentOutcomes() {
        Activity inProgress = activityWithTwoOrderedProducts();
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();
        service.updateProductOutcome("a1", productOutcome(leadNumber, "SKU1", OrderOutcome.DELIVERED), promoter);

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.updateLeadOutcome("a1", leadNumber,
                        UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), promoter));
        assertEquals(400, e.getStatusCode().value());
        assertEquals(OrderOutcome.ORDER_PLACED, inProgress.getProducts().get(1).getOutcome());
    }

    // ---- Totals follow the outcome ----

    @Test
    void deliveringAProductMovesItsAmountFromOrdersToSales() {
        Activity inProgress = activityWithAnOrder();   // SKU1: 3 x 100.00 = 300.00 on order
        assertEquals(new BigDecimal("300.00"), inProgress.getOrderAmount());
        assertEquals(1, inProgress.getOrderCount());
        assertEquals(0, inProgress.getSoldCount());

        ActivityResponse delivered = service.updateProductOutcome("a1",
                productOutcome(inProgress.getProducts().get(0).getLeadNumber(), "SKU1", OrderOutcome.DELIVERED), promoter);

        assertEquals(new BigDecimal("300.00"), inProgress.getSalesAmount());
        assertEquals(1, inProgress.getSoldCount());
        assertEquals(0, inProgress.getOrderCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(inProgress.getOrderAmount()));
        // the response carries the same totals
        assertEquals(new BigDecimal("300.00"), delivered.getSalesAmount());
        assertEquals(0, BigDecimal.ZERO.compareTo(delivered.getOrderAmount()));
    }

    @Test
    void deliveringOneProductOfACustomerSplitsTheTotalsBetweenSalesAndOrders() {
        Activity inProgress = activityWithTwoOrderedProducts();   // SKU1 100.00 + SKU2 100.00 on order
        String leadNumber = inProgress.getProducts().get(0).getLeadNumber();

        service.updateProductOutcome("a1", productOutcome(leadNumber, "SKU1", OrderOutcome.DELIVERED), promoter);

        assertEquals(new BigDecimal("100.00"), inProgress.getSalesAmount());
        assertEquals(new BigDecimal("100.00"), inProgress.getOrderAmount());
        assertEquals(1, inProgress.getSoldCount());
        assertEquals(1, inProgress.getOrderCount());
    }

    @Test
    void deliveringAnOrderTakenBeforeSalesMovedToTheProductsUpdatesTheSales() {
        Activity submitted = activity("a1", ActivityStatus.SUBMITTED, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(submitted));
        ActivityLead order = lead("l1", "ravi", OrderOutcome.ORDER_PLACED);
        order.setTotalAmount(new BigDecimal("500.00"));
        when(leadRepository.findById("l1")).thenReturn(Optional.of(order));
        when(leadRepository.findByActivityIdOrderByRecordedAtAsc("a1")).thenReturn(List.of(order));
        when(leadRepository.save(any(ActivityLead.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.updateLeadOutcome("a1", "l1",
                UpdateLeadOutcomeRequest.builder().outcome(OrderOutcome.DELIVERED).build(), promoter);

        assertEquals(new BigDecimal("500.00"), submitted.getSalesAmount());
        assertEquals(1, submitted.getSoldCount());
        assertEquals(0, submitted.getOrderCount());
        assertEquals(0, BigDecimal.ZERO.compareTo(submitted.getOrderAmount()));
    }

    /** An IN_PROGRESS activity in which ravi took one customer's order of SKU1 and SKU2 (both ORDER_PLACED). */
    private Activity activityWithTwoOrderedProducts() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        Product dove = activeProduct("SKU2", "Dove 100g");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk, dove));
        service.addLeads("a1", recordCustomers(orderOfTwoProducts("9876543210")), promoter);
        return inProgress;
    }

    /** An IN_PROGRESS activity in which ravi took one order of SKU1 (ORDER_PLACED). */
    private Activity activityWithAnOrder() {
        Activity inProgress = activity("a1", ActivityStatus.IN_PROGRESS, "ravi", List.of("m1"));
        when(activityRepository.findById("a1")).thenReturn(Optional.of(inProgress));
        Product sunsilk = activeProduct("SKU1", "Sunsilk 180ml");
        when(productRepository.findAllById(any())).thenReturn(List.of(sunsilk));
        service.addLeads("a1", recordCustomers(saleRequest("9876543210", OrderOutcome.ORDER_PLACED, "SKU1", 3)), promoter);
        return inProgress;
    }

    // ---- helpers ----

    private static AddLeadsRequest recordCustomers(LeadRequest... customers) {
        return AddLeadsRequest.builder().leads(List.of(customers)).build();
    }

    private static LeadRequest customerRequest(String mobile, OrderOutcome outcome) {
        return LeadRequest.builder().customerName("Sharma Ji").mobileNumber(mobile)
                .consentGiven(true).outcome(outcome).build();
    }

    private static LeadRequest saleRequest(String mobile, OrderOutcome outcome, String skuCode, int quantity) {
        return LeadRequest.builder().customerName("Sharma Ji").mobileNumber(mobile).consentGiven(true).outcome(outcome)
                .remarks("Will call on Friday")
                .items(List.of(LeadItemRequest.builder().skuCode(skuCode).quantity(quantity)
                        .unitPrice(new BigDecimal("100")).build()))
                .build();
    }

    private static LeadRequest orderOfTwoProducts(String mobile) {
        return LeadRequest.builder().customerName("Sharma Ji").mobileNumber(mobile).consentGiven(true)
                .outcome(OrderOutcome.ORDER_PLACED).remarks("Two products")
                .items(List.of(
                        LeadItemRequest.builder().skuCode("SKU1").quantity(1).unitPrice(new BigDecimal("100")).build(),
                        LeadItemRequest.builder().skuCode("SKU2").quantity(2).unitPrice(new BigDecimal("50")).build()))
                .build();
    }

    private static UpdateProductOutcomeRequest productOutcome(String leadNumber, String skuCode, OrderOutcome outcome) {
        return UpdateProductOutcomeRequest.builder().leadNumber(leadNumber).skuCode(skuCode).outcome(outcome).build();
    }

    private static Product activeProduct(String skuCode, String name) {
        Product product = product(skuCode, name);
        when(product.getStatus()).thenReturn(ProductStatus.ACTIVE);
        return product;
    }

    private static ActivityLead lead(String id, String recorderLogin, OrderOutcome outcome) {
        return ActivityLead.builder()
                .id(id)
                .leadNumber("LD-2627-000001")
                .activityId("a1")
                .customerName("Sharma Ji")
                .mobileNumber("9876543210")
                .consentGiven(true)
                .outcome(outcome)
                .userName(recorderLogin)
                .build();
    }

    private static User user(String id, String username, UserRole role) {
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.getUsername()).thenReturn(username);
        when(user.getRole()).thenReturn(role);
        when(user.getPath()).thenReturn(List.of());
        return user;
    }

    private static Activity activity(String id, ActivityStatus status, String ownerLogin, List<String> userPath) {
        return Activity.builder()
                .id(id)
                .activityNumber("ACT-2627-000001")
                .type(ActivityType.SHELF_ARRANGEMENT)
                .status(status)
                .planned(status == ActivityStatus.PLANNED)
                .venueType(VenueType.MALL)
                .venueName("Phoenix Mall")
                .userName(ownerLogin)
                .userPath(userPath)
                .activityDay(LocalDate.now(IST).toString())
                .build();
    }

    private static StartActivityRequest startAt() {
        return StartActivityRequest.builder().latitude(28.61).longitude(77.21).accuracyMeters(5.0).build();
    }

    private static PlanActivityRequest outletPlan(String outletCode) {
        return PlanActivityRequest.builder()
                .type(ActivityType.SHELF_ARRANGEMENT)
                .venueType(VenueType.OUTLET)
                .outletCode(outletCode)
                .plannedDate(LocalDate.now(IST).plusDays(2))
                .build();
    }

    private static Outlet outlet(String id, String outletCode) {
        Outlet outlet = mock(Outlet.class);
        when(outlet.getId()).thenReturn(id);
        when(outlet.getOutletCode()).thenReturn(outletCode);
        when(outlet.getName()).thenReturn("Sharma General Store");
        when(outlet.getStatus()).thenReturn(OutletStatus.ACTIVE);
        when(outlet.getLocation()).thenReturn(new GeoJsonPoint(77.2, 28.6));
        return outlet;
    }

    private static Product product(String skuCode, String name) {
        Product product = mock(Product.class);
        when(product.getId()).thenReturn(skuCode);
        when(product.getSkuCode()).thenReturn(skuCode);
        when(product.getName()).thenReturn(name);
        return product;
    }

    private static String today() {
        return LocalDate.now(IST).toString();
    }

    private static Activity pendingPlan(String id, String ownerLogin, List<String> userPath, String activityDay) {
        Activity plan = activity(id, ActivityStatus.PENDING_APPROVAL, ownerLogin, userPath);
        plan.setPlanned(true);
        plan.setActivityDay(activityDay);
        return plan;
    }

    private static PlanActivityRequest mallPlan() {
        return PlanActivityRequest.builder()
                .type(ActivityType.SHELF_ARRANGEMENT)
                .venueType(VenueType.MALL)
                .venueName("Phoenix Mall")
                .plannedDate(LocalDate.now(IST).plusDays(2))
                .build();
    }

    private static ReviewPlanRequest planReview(boolean approved, String remarks) {
        return ReviewPlanRequest.builder().approved(approved).remarks(remarks).build();
    }

    private static User userWithPath(String id, String username, List<String> path) {
        User user = user(id, username, UserRole.PROMOTER);
        when(user.getPath()).thenReturn(path);
        return user;
    }

    private void stubPhoto(String fileId) {
        MediaRef photo = MediaRef.builder().fileId(fileId).url("https://ik.example/" + fileId + ".jpg").build();
        when(imageKitService.verifyUploadedFile(eq(fileId), eq(MediaFolder.VISIT_IMAGES), anyString()))
                .thenReturn(photo);
    }

    private ActivityFilter capturedSearch() {
        ArgumentCaptor<ActivityFilter> filter = ArgumentCaptor.forClass(ActivityFilter.class);
        verify(activityRepository).search(filter.capture());
        return filter.getValue();
    }
}
