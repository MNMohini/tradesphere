package com.bnagritech.tradesphere.activity.service.impl;

import com.bnagritech.tradesphere.activity.dto.ActivityProductRequest;
import com.bnagritech.tradesphere.activity.dto.ActivityResponse;
import com.bnagritech.tradesphere.activity.dto.ActivitySearchRequest;
import com.bnagritech.tradesphere.activity.dto.CompleteActivityRequest;
import com.bnagritech.tradesphere.activity.dto.PlanActivityRequest;
import com.bnagritech.tradesphere.activity.dto.StartActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateActivityRequest;
import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.activity.model.ActivityLead;
import com.bnagritech.tradesphere.activity.repository.ActivityFilter;
import com.bnagritech.tradesphere.activity.repository.ActivityLeadRepository;
import com.bnagritech.tradesphere.activity.repository.ActivityRepository;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.VenueType;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Who can see and change an activity, the start guard, search scope, facings and the outlet lookup. */
class ActivityServiceImplTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private ActivityRepository activityRepository;
    private ActivityLeadRepository leadRepository;
    private OutletRepository outletRepository;
    private ProductRepository productRepository;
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
        service = new ActivityServiceImpl(activityRepository, leadRepository, outletRepository, productRepository,
                mock(VisitRepository.class), mock(ImageKitService.class), mock(TerritoryRepository.class),
                mock(SequenceGenerator.class));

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

    // ---- helpers ----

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

    private ActivityFilter capturedSearch() {
        ArgumentCaptor<ActivityFilter> filter = ArgumentCaptor.forClass(ActivityFilter.class);
        verify(activityRepository).search(filter.capture());
        return filter.getValue();
    }
}
