package com.bnagritech.tradesphere.activity.service.impl;

import com.bnagritech.tradesphere.activity.dto.ActivityMaterialRequest;
import com.bnagritech.tradesphere.activity.dto.ActivityProductRequest;
import com.bnagritech.tradesphere.activity.dto.ActivityResponse;
import com.bnagritech.tradesphere.activity.dto.ActivitySearchRequest;
import com.bnagritech.tradesphere.activity.dto.ActivitySummaryResponse;
import com.bnagritech.tradesphere.activity.dto.AddLeadsRequest;
import com.bnagritech.tradesphere.activity.dto.CancelActivityRequest;
import com.bnagritech.tradesphere.activity.dto.CompleteActivityRequest;
import com.bnagritech.tradesphere.activity.dto.CreateActivityRequest;
import com.bnagritech.tradesphere.activity.dto.LeadItemRequest;
import com.bnagritech.tradesphere.activity.dto.LeadRequest;
import com.bnagritech.tradesphere.activity.dto.LeadResponse;
import com.bnagritech.tradesphere.activity.dto.PlanActivityRequest;
import com.bnagritech.tradesphere.activity.dto.ReviewActivityRequest;
import com.bnagritech.tradesphere.activity.dto.StartActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateActivityRequest;
import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.activity.model.ActivityLead;
import com.bnagritech.tradesphere.activity.model.ActivityMaterial;
import com.bnagritech.tradesphere.activity.model.ActivityProduct;
import com.bnagritech.tradesphere.activity.model.ActivitySaleItem;
import com.bnagritech.tradesphere.activity.repository.ActivityFilter;
import com.bnagritech.tradesphere.activity.repository.ActivityLeadRepository;
import com.bnagritech.tradesphere.activity.repository.ActivityRepository;
import com.bnagritech.tradesphere.activity.service.ActivityService;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import com.bnagritech.tradesphere.common.enums.ActivityType;
import com.bnagritech.tradesphere.common.enums.DisplayType;
import com.bnagritech.tradesphere.common.enums.OrderOutcome;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.common.enums.ProductStatus;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.common.enums.VenueType;
import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.common.util.GeoUtils;
import com.bnagritech.tradesphere.common.util.SequenceGenerator;
import com.bnagritech.tradesphere.imagekit.dto.MediaFolder;
import com.bnagritech.tradesphere.imagekit.dto.MediaRef;
import com.bnagritech.tradesphere.imagekit.service.ImageKitService;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.repository.OutletRepository;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import com.bnagritech.tradesphere.territory.model.Territory;
import com.bnagritech.tradesphere.territory.repository.TerritoryRepository;
import com.bnagritech.tradesphere.visit.model.Visit;
import com.bnagritech.tradesphere.visit.repository.VisitRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActivityServiceImpl implements ActivityService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(10);
    private static final Duration MAX_OFFLINE_AGE = Duration.ofDays(3);
    private static final Duration EDIT_WINDOW = Duration.ofHours(24);
    private static final int DEFAULT_SEARCH_DAYS = 7;
    private static final int DEFAULT_SEARCH_LIMIT = 100;
    private static final int MAX_PLAN_DAYS_AHEAD = 60;

    // The only roles that record activities
    private static final Set<UserRole> RECORDER_ROLES = EnumSet.of(UserRole.PROMOTER, UserRole.SALES_REPRESENTATIVE);

    // Roles that see every activity
    private static final Set<UserRole> SEE_ALL_ROLES = EnumSet.of(UserRole.ADMIN, UserRole.NATIONAL_HEAD);

    // Outcomes that need products (and give an amount)
    private static final Set<OrderOutcome> WITH_ITEMS = EnumSet.of(OrderOutcome.SOLD, OrderOutcome.ORDER_PLACED);

    private final ActivityRepository activityRepository;
    private final ActivityLeadRepository leadRepository;
    private final OutletRepository outletRepository;
    private final ProductRepository productRepository;
    private final VisitRepository visitRepository;
    private final ImageKitService imageKitService;
    private final TerritoryRepository territoryRepository;
    private final SequenceGenerator sequenceGenerator;

    // application.properties:  app.activity.radius-meters=150
    @Value("${app.activity.radius-meters:150}")
    private double radiusMeters = 150.0;

    // false = an activity recorded far from the outlet / venue is saved but flagged (withinRange = false)
    // true  = it is refused
    @Value("${app.activity.enforce-geofence:false}")
    private boolean enforceGeofence = false;

    // true = every OUTLET activity must name the visit during which it was done
    @Value("${app.activity.require-visit:false}")
    private boolean requireVisit = false;

    // =====================================================================
    // Direct record (no plan)
    // =====================================================================

    @Override
    public ActivityResponse createActivity(CreateActivityRequest r, User actor) {
        requireRecorder(actor);

        // A retried upload carries the same clientActivityId: return the activity already saved
        String clientActivityId = blankToNull(r.getClientActivityId());
        if (clientActivityId != null) {
            Activity existing = activityRepository.findByClientActivityId(clientActivityId).orElse(null);
            if (existing != null) {
                return toResponse(ownedOrConflict(existing, actor));
            }
        }

        Instant now = Instant.now();
        Instant performedAt = resolveDeviceTime(r.getPerformedAt(), now);

        VenueType venueType = r.getVenueType() != null ? r.getVenueType() : VenueType.OUTLET;
        Venue venue = resolveVenue(venueType, r.getOutletId(), r.getVenueName(), r.getVenueAddress(), null, null);
        Visit visit = resolveVisit(r.getVisitId(), venue.outlet(), actor);

        List<ActivityProduct> products = buildProducts(r.getProducts());
        List<ActivityMaterial> materials = buildMaterials(r.getMaterials());
        String promotionName = blankToNull(r.getPromotionName());
        String campaignName = blankToNull(r.getCampaignName());
        requireTypeRules(r.getType(), r.getDisplayType(), promotionName, campaignName, products);

        List<MediaRef> beforePhotos = loadPhotos(r.getBeforePhotoFileIds(), Set.of(), actor, now);
        List<MediaRef> afterPhotos = loadPhotos(r.getAfterPhotoFileIds(), Set.of(), actor, now);
        if (afterPhotos.isEmpty()) {
            throw badRequest("At least one after photo is required");
        }
        requireNoSharedPhoto(beforePhotos, afterPhotos);

        // Was the person at the place? (outlets: the outlet location; other venues: no saved spot, so not checked)
        Range range = checkRange(venue.location(), r.getLatitude(), r.getLongitude());
        GeoJsonPoint where = new GeoJsonPoint(r.getLongitude(), r.getLatitude());

        Activity activity = newActivity(actor, r.getType(), venue, clientActivityId, false, ActivityStatus.SUBMITTED,
                performedAt.atZone(IST).toLocalDate().toString());
        activity.setVenueLocation(venue.location() != null ? venue.location() : where);
        activity.setBeatId(visit != null && visit.getBeatId() != null ? visit.getBeatId()
                : venue.outlet() != null ? venue.outlet().getBeatId() : null);
        activity.setVisitId(visit != null ? visit.getVisitId() : null);
        activity.setStartedAt(performedAt);
        activity.setPerformedAt(performedAt);
        activity.setLocation(where);
        activity.setAccuracyMeters(r.getAccuracyMeters());
        activity.setDistanceFromOutletMeters(range.distance());
        activity.setWithinRange(range.within());
        activity.setDisplayType(r.getDisplayType());
        activity.setPromotionName(promotionName);
        activity.setCampaignName(campaignName);
        activity.setDescription(blankToNull(r.getDescription()));
        activity.setProducts(products);
        activity.setMaterials(materials);
        activity.setBeforePhotos(beforePhotos);
        activity.setAfterPhotos(afterPhotos);

        return toResponse(saveNew(activity, clientActivityId, actor));
    }

    // =====================================================================
    // Plan -> start -> complete -> (review)
    // =====================================================================

    @Override
    public ActivityResponse planActivity(PlanActivityRequest r, User actor) {
        requireRecorder(actor);

        String clientActivityId = blankToNull(r.getClientActivityId());
        if (clientActivityId != null) {
            Activity existing = activityRepository.findByClientActivityId(clientActivityId).orElse(null);
            if (existing != null) {
                return toResponse(ownedOrConflict(existing, actor));
            }
        }

        LocalDate today = LocalDate.now(IST);
        if (r.getPlannedDate().isBefore(today)) {
            throw badRequest("plannedDate cannot be in the past");
        }
        if (r.getPlannedDate().isAfter(today.plusDays(MAX_PLAN_DAYS_AHEAD))) {
            throw badRequest("You can plan at most " + MAX_PLAN_DAYS_AHEAD + " days ahead");
        }
        if ((r.getVenueLatitude() == null) != (r.getVenueLongitude() == null)) {
            throw badRequest("Send both venueLatitude and venueLongitude, or neither");
        }

        Venue venue = resolveVenue(r.getVenueType(), r.getOutletId(), r.getVenueName(), r.getVenueAddress(),
                r.getVenueLatitude(), r.getVenueLongitude());

        Activity activity = newActivity(actor, r.getType(), venue, clientActivityId, true, ActivityStatus.PLANNED,
                r.getPlannedDate().toString());
        activity.setVenueLocation(venue.location());
        activity.setBeatId(venue.outlet() != null ? venue.outlet().getBeatId() : null);
        activity.setDisplayType(r.getDisplayType());
        activity.setPromotionName(blankToNull(r.getPromotionName()));
        activity.setCampaignName(blankToNull(r.getCampaignName()));
        activity.setDescription(blankToNull(r.getDescription()));

        return toResponse(saveNew(activity, clientActivityId, actor));
    }

    @Override
    public ActivityResponse startActivity(String activityId, StartActivityRequest r, User actor) {
        Activity activity = loadOwned(activityId, actor);
        if (activity.getStatus() == ActivityStatus.IN_PROGRESS) {
            return toResponse(activity);   // already started: this is a retry
        }
        if (activity.getStatus() != ActivityStatus.PLANNED) {
            throw badRequest("Only a PLANNED activity can be started. Current status: " + activity.getStatus());
        }

        Instant now = Instant.now();
        Instant startedAt = resolveDeviceTime(r.getStartedAt(), now);
        LocalDate startDay = startedAt.atZone(IST).toLocalDate();
        if (LocalDate.parse(activity.getActivityDay()).isAfter(startDay)) {
            throw badRequest("This activity is planned for " + activity.getActivityDay());
        }

        // Only one activity in progress at a time
        ActivityFilter running = new ActivityFilter(null, actor.getId(), null, null,
                ActivityStatus.IN_PROGRESS, null, null, null, null, null, 1);
        List<Activity> inProgress = activityRepository.search(running);
        if (!inProgress.isEmpty()) {
            throw conflict("Activity " + inProgress.get(0).getActivityNumber()
                    + " is still in progress. Complete or cancel it first.");
        }

        Outlet outlet = activity.getOutletId() == null ? null
                : outletRepository.findById(activity.getOutletId()).orElse(null);
        Visit visit = resolveVisit(r.getVisitId(), outlet, actor);

        Range range = checkRange(activity.getVenueLocation(), r.getLatitude(), r.getLongitude());
        GeoJsonPoint where = new GeoJsonPoint(r.getLongitude(), r.getLatitude());
        if (activity.getVenueLocation() == null) {
            activity.setVenueLocation(where);   // no saved spot: remember where it was started
        }

        activity.setStatus(ActivityStatus.IN_PROGRESS);
        activity.setActivityDay(startDay.toString());
        activity.setStartedAt(startedAt);
        activity.setLocation(where);
        activity.setAccuracyMeters(r.getAccuracyMeters());
        activity.setDistanceFromOutletMeters(range.distance());
        activity.setWithinRange(range.within());
        if (visit != null) {
            activity.setVisitId(visit.getVisitId());
            if (visit.getBeatId() != null) {
                activity.setBeatId(visit.getBeatId());
            }
        }
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity));
    }

    @Override
    public ActivityResponse completeActivity(String activityId, CompleteActivityRequest r, User actor) {
        Activity activity = loadOwned(activityId, actor);
        if (activity.getStatus() != ActivityStatus.IN_PROGRESS) {
            throw badRequest("Only an IN_PROGRESS activity can be completed. Current status: " + activity.getStatus());
        }

        Instant performedAt = resolveDeviceTime(r.getPerformedAt(), Instant.now());
        if (activity.getStartedAt() != null && performedAt.isBefore(activity.getStartedAt())) {
            throw badRequest("performedAt is before the start of the activity");
        }

        if (r.getDisplayType() != null) activity.setDisplayType(r.getDisplayType());
        if (r.getPromotionName() != null) activity.setPromotionName(blankToNull(r.getPromotionName()));
        if (r.getCampaignName() != null) activity.setCampaignName(blankToNull(r.getCampaignName()));
        if (r.getDescription() != null) activity.setDescription(blankToNull(r.getDescription()));
        if (r.getProducts() != null) activity.setProducts(buildProducts(r.getProducts()));
        if (r.getMaterials() != null) activity.setMaterials(buildMaterials(r.getMaterials()));

        Set<String> own = ownPhotoIds(activity);
        List<MediaRef> before = loadPhotos(r.getBeforePhotoFileIds(), own, actor, Instant.now());
        List<MediaRef> after = loadPhotos(r.getAfterPhotoFileIds(), own, actor, Instant.now());
        if (after.isEmpty()) {
            throw badRequest("At least one after photo is required");
        }
        requireNoSharedPhoto(before, after);
        activity.setBeforePhotos(before);
        activity.setAfterPhotos(after);

        requireTypeRules(activity.getType(), activity.getDisplayType(), activity.getPromotionName(),
                activity.getCampaignName(), activity.getProducts());

        activity.setPerformedAt(performedAt);
        activity.setStatus(ActivityStatus.SUBMITTED);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity));
    }

    @Override
    public ActivityResponse cancelActivity(String activityId, CancelActivityRequest r, User actor) {
        Activity activity = loadVisible(activityId, actor);
        if (!isOwner(activity, actor) && !isManagerOf(actor, activity)) {
            throw forbidden("You are not allowed to cancel this activity");
        }
        if (activity.getStatus() != ActivityStatus.PLANNED && activity.getStatus() != ActivityStatus.IN_PROGRESS) {
            throw badRequest("Only a PLANNED or IN_PROGRESS activity can be cancelled. Current status: " + activity.getStatus());
        }
        if (activity.getSoldCount() > 0 || activity.getOrderCount() > 0) {
            throw badRequest("Sales or orders are recorded in this activity, so it cannot be cancelled. Complete it instead.");
        }
        activity.setStatus(ActivityStatus.CANCELLED);
        activity.setCancellationReason(r.getReason().trim());
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity));
    }

    // =====================================================================
    // Customers, orders and sales during the activity
    // =====================================================================

    @Override
    public List<LeadResponse> addLeads(String activityId, AddLeadsRequest r, User actor) {
        Activity activity = loadOwned(activityId, actor);
        boolean open = activity.getStatus() == ActivityStatus.IN_PROGRESS
                || ((activity.getStatus() == ActivityStatus.SUBMITTED || activity.getStatus() == ActivityStatus.REJECTED)
                    && activity.getCreatedAt() != null
                    && activity.getCreatedAt().plus(EDIT_WINDOW).isAfter(Instant.now()));
        if (!open) {
            throw badRequest("Customers can be added while the activity is IN_PROGRESS, or within 24 hours of "
                    + "recording it before it is verified. Current status: " + activity.getStatus());
        }

        // The same customer (mobile) only once per activity: in this request and against what is saved
        List<String> mobiles = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (LeadRequest lead : r.getLeads()) {
            String mobile = normalizeMobile(lead.getMobileNumber());
            if (!seen.add(mobile)) {
                throw badRequest("Mobile number " + mask(mobile) + " is sent twice");
            }
            mobiles.add(mobile);
        }
        List<ActivityLead> already = leadRepository.findByActivityIdAndMobileNumberIn(activity.getId(), mobiles);
        if (!already.isEmpty()) {
            throw badRequest("Customer " + mask(already.get(0).getMobileNumber()) + " is already recorded in this activity");
        }

        Instant now = Instant.now();
        List<ActivityLead> leads = new ArrayList<>();
        for (int i = 0; i < r.getLeads().size(); i++) {
            leads.add(buildLead(r.getLeads().get(i), mobiles.get(i), activity, actor, now));
        }

        List<ActivityLead> saved;
        try {
            saved = leadRepository.saveAll(leads);
        } catch (DuplicateKeyException e) {
            throw conflict("One of these customers was just recorded in this activity. Refresh and try again.");
        }

        // Keep the totals on the activity up to date
        for (ActivityLead lead : saved) {
            activity.setLeadCount(activity.getLeadCount() + 1);
            if (lead.getOutcome() == OrderOutcome.SOLD) {
                activity.setSoldCount(activity.getSoldCount() + 1);
                activity.setSalesAmount(add(activity.getSalesAmount(), lead.getTotalAmount()));
            } else if (lead.getOutcome() == OrderOutcome.ORDER_PLACED) {
                activity.setOrderCount(activity.getOrderCount() + 1);
                activity.setOrderAmount(add(activity.getOrderAmount(), lead.getTotalAmount()));
            }
        }
        activity.setUpdatedBy(actor.getId());
        activityRepository.save(activity);

        return saved.stream().map(l -> toLeadResponse(l, actor)).toList();
    }

    @Override
    public List<LeadResponse> getLeads(String activityId, User actor) {
        Activity activity = loadVisible(activityId, actor);
        return leadRepository.findByActivityIdOrderByRecordedAtAsc(activity.getId()).stream()
                .map(l -> toLeadResponse(l, actor))
                .toList();
    }

    private ActivityLead buildLead(LeadRequest r, String mobile, Activity activity, User actor, Instant now) {
        if (!r.isConsentGiven()) {
            throw badRequest("consentGiven must be true to save " + r.getCustomerName() + "'s number");
        }

        List<ActivitySaleItem> items = buildSaleItems(r.getItems());
        if (WITH_ITEMS.contains(r.getOutcome()) && items.isEmpty()) {
            throw badRequest("items are required when the outcome is " + r.getOutcome() + " (" + r.getCustomerName() + ")");
        }
        if (!WITH_ITEMS.contains(r.getOutcome()) && !items.isEmpty()) {
            throw badRequest("items are allowed only for SOLD or ORDER_PLACED (" + r.getCustomerName() + ")");
        }
        if (r.getPaymentMode() != null && r.getOutcome() != OrderOutcome.SOLD) {
            throw badRequest("paymentMode is only for SOLD (" + r.getCustomerName() + ")");
        }
        if (r.getFollowUpDate() != null && r.getFollowUpDate().isBefore(LocalDate.now(IST))) {
            throw badRequest("followUpDate cannot be in the past (" + r.getCustomerName() + ")");
        }

        BigDecimal total = null;
        for (ActivitySaleItem item : items) {
            total = add(total, item.getAmount());
        }

        Instant recordedAt = resolveDeviceTime(r.getRecordedAt(), now);
        return ActivityLead.builder()
                .leadNumber(nextNumber("LD", "LEAD", now))
                .activityId(activity.getId())
                .activityNumber(activity.getActivityNumber())
                .customerName(r.getCustomerName().trim())
                .mobileNumber(mobile)
                .consentGiven(true)
                .outcome(r.getOutcome())
                .items(items)
                .totalAmount(total)
                .paymentMode(r.getPaymentMode())
                .remarks(blankToNull(r.getRemarks()))
                .followUpDate(r.getFollowUpDate())
                .userId(actor.getId())
                .userName(actor.getUsername())
                .userPath(activity.getUserPath())
                .recordedAt(recordedAt)
                .leadDay(recordedAt.atZone(IST).toLocalDate().toString())
                .build();
    }

    /** Products must exist and be active; the price is the product's selling price unless one is given. */
    private List<ActivitySaleItem> buildSaleItems(List<LeadItemRequest> requested) {
        List<ActivitySaleItem> items = new ArrayList<>();
        if (requested == null || requested.isEmpty()) {
            return items;
        }
        Map<String, Product> found = new HashMap<>();
        productRepository.findAllById(requested.stream().map(i -> i.getProductId().trim()).toList())
                .forEach(p -> found.put(p.getId(), p));

        Set<String> seen = new HashSet<>();
        for (LeadItemRequest item : requested) {
            String productId = item.getProductId().trim();
            if (!seen.add(productId)) {
                throw badRequest("The product " + productId + " is listed twice");
            }
            Product product = found.get(productId);
            if (product == null || product.getStatus() != ProductStatus.ACTIVE) {
                throw badRequest("Product not found or not active: " + productId);
            }
            BigDecimal price = item.getUnitPrice() != null ? item.getUnitPrice() : product.getSellingPrice();
            if (price == null) {
                throw badRequest("No price for " + product.getName() + ". Send unitPrice.");
            }
            BigDecimal unitPrice = price.setScale(2, RoundingMode.HALF_UP);
            items.add(ActivitySaleItem.builder()
                    .productId(product.getId())
                    .skuCode(product.getSkuCode())
                    .productName(product.getName())
                    .quantity(item.getQuantity())
                    .unitPrice(unitPrice)
                    .amount(unitPrice.multiply(BigDecimal.valueOf(item.getQuantity())).setScale(2, RoundingMode.HALF_UP))
                    .build());
        }
        return items;
    }

    // =====================================================================
    // Update / review (unchanged rules)
    // =====================================================================

    @Override
    public ActivityResponse updateActivity(String activityId, UpdateActivityRequest r, User actor) {
        Activity activity = loadOwned(activityId, actor);

        if (activity.getStatus() != ActivityStatus.SUBMITTED && activity.getStatus() != ActivityStatus.REJECTED) {
            throw badRequest("Only a SUBMITTED or REJECTED activity can be changed. Current status: " + activity.getStatus());
        }
        if (activity.getCreatedAt() != null
                && activity.getCreatedAt().plus(EDIT_WINDOW).isBefore(Instant.now())) {
            throw badRequest("An activity can be changed only within 24 hours of recording it");
        }

        if (r.getDisplayType() != null) activity.setDisplayType(r.getDisplayType());
        if (r.getPromotionName() != null) activity.setPromotionName(blankToNull(r.getPromotionName()));
        if (r.getCampaignName() != null) activity.setCampaignName(blankToNull(r.getCampaignName()));
        if (r.getDescription() != null) activity.setDescription(blankToNull(r.getDescription()));
        if (r.getProducts() != null) activity.setProducts(buildProducts(r.getProducts()));
        if (r.getMaterials() != null) activity.setMaterials(buildMaterials(r.getMaterials()));

        Set<String> own = ownPhotoIds(activity);
        if (r.getBeforePhotoFileIds() != null) {
            activity.setBeforePhotos(loadPhotos(r.getBeforePhotoFileIds(), own, actor, Instant.now()));
        }
        if (r.getAfterPhotoFileIds() != null) {
            List<MediaRef> after = loadPhotos(r.getAfterPhotoFileIds(), own, actor, Instant.now());
            if (after.isEmpty()) {
                throw badRequest("At least one after photo is required");
            }
            activity.setAfterPhotos(after);
        }
        requireNoSharedPhoto(activity.getBeforePhotos(), activity.getAfterPhotos());

        // The rules of the type must still hold after the change
        requireTypeRules(activity.getType(), activity.getDisplayType(), activity.getPromotionName(),
                activity.getCampaignName(), activity.getProducts());

        // It goes back to the manager
        activity.setStatus(ActivityStatus.SUBMITTED);
        activity.setReviewedBy(null);
        activity.setReviewedByName(null);
        activity.setReviewedAt(null);
        activity.setReviewRemarks(null);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity));
    }

    @Override
    public ActivityResponse reviewActivity(String activityId, ReviewActivityRequest r, User actor) {
        Activity activity = loadVisible(activityId, actor);

        if (!isManagerOf(actor, activity)) {
            throw forbidden("Only a manager above the person who recorded it can verify or reject it");
        }
        if (activity.getStatus() != ActivityStatus.SUBMITTED) {
            throw badRequest("Only a SUBMITTED activity can be reviewed. Current status: " + activity.getStatus());
        }

        ActivityStatus to = r.getStatus();
        if (to != ActivityStatus.VERIFIED && to != ActivityStatus.REJECTED) {
            throw badRequest("status must be VERIFIED or REJECTED");
        }
        String remarks = blankToNull(r.getRemarks());
        if (to == ActivityStatus.REJECTED && remarks == null) {
            throw badRequest("remarks (the reason) are required when an activity is rejected");
        }

        activity.setStatus(to);
        activity.setReviewedBy(actor.getId());
        activity.setReviewedByName(actor.getUsername());
        activity.setReviewedAt(Instant.now());
        activity.setReviewRemarks(remarks);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity));
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Override
    public ActivityResponse getActivityById(String activityId, User actor) {
        return toResponse(loadVisible(activityId, actor));
    }

    @Override
    public List<ActivitySummaryResponse> searchActivities(ActivitySearchRequest r, User actor) {
        LocalDate from = r.getFromDate();
        LocalDate to = r.getToDate();
        if (from == null && to == null) {   // no dates given: the last 7 days
            to = LocalDate.now(IST);
            from = to.minusDays(DEFAULT_SEARCH_DAYS);
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw badRequest("toDate cannot be before fromDate");
        }

        // The territory may be sent as its Mongo id or its territoryId code; its beats are included too
        List<String> territoryIds = null;
        List<String> territoryBeatIds = null;
        if (r.getTerritoryId() != null && !r.getTerritoryId().isBlank()) {
            String key = r.getTerritoryId().trim();
            List<String> ids = new ArrayList<>();
            List<String> beats = new ArrayList<>();
            ids.add(key);
            territoryRepository.findByTerritoryId(key)
                    .or(() -> territoryRepository.findById(key))
                    .ifPresent(t -> {
                        if (!ids.contains(t.getId())) ids.add(t.getId());
                        if (t.getTerritoryId() != null && !ids.contains(t.getTerritoryId())) ids.add(t.getTerritoryId());
                        if (t.getBeatId() != null) beats.addAll(t.getBeatId());
                    });
            territoryIds = ids;
            territoryBeatIds = beats;
        }
        String userId = Boolean.TRUE.equals(r.getMine()) ? actor.getId() : blankToNull(r.getUserId());
        int limit = r.getLimit() != null ? r.getLimit() : DEFAULT_SEARCH_LIMIT;

        ActivityFilter filter = new ActivityFilter(
                SEE_ALL_ROLES.contains(actor.getRole()) ? null : actor.getId(),
                userId,
                blankToNull(r.getOutletId()),
                r.getType(),
                r.getStatus(),
                r.getVenueType(),
                territoryIds,
                territoryBeatIds,
                from != null ? from.toString() : null,
                to != null ? to.toString() : null,
                limit);

        return activityRepository.search(filter).stream().map(this::toSummary).toList();
    }

    @Override
    public List<ActivitySummaryResponse> getActivitiesByVisit(String visitId, User actor) {
        // Accept the visit number (VI000000001) or the Mongo id; activities store the number
        String visitNumber = visitRepository.findByVisitId(visitId)
                .or(() -> visitRepository.findById(visitId))
                .map(Visit::getVisitId)
                .orElse(visitId);
        return activityRepository.findByVisitIdOrderByPerformedAtAsc(visitNumber).stream()
                .filter(a -> canView(a, actor))
                .map(this::toSummary)
                .toList();
    }

    // =====================================================================
    // Nightly job
    // =====================================================================

    @Override
    public int markMissedActivities() {
        String today = LocalDate.now(IST).toString();
        List<Activity> overdue = activityRepository.findByStatusAndActivityDayLessThan(ActivityStatus.PLANNED, today);
        for (Activity activity : overdue) {
            activity.setStatus(ActivityStatus.MISSED);
            activity.setUpdatedBy("system");
        }
        if (!overdue.isEmpty()) {
            activityRepository.saveAll(overdue);
        }
        return overdue.size();
    }

    // =====================================================================
    // Rules
    // =====================================================================

    /** What the activity needs to know about the place. outlet is null when the venue is not an outlet. */
    private record Venue(VenueType type, Outlet outlet, String name, String address, GeoJsonPoint location) {
    }

    /**
     * OUTLET: the outlet must exist and be active; name and location come from the outlet master.
     * Any other venue: a name is required and an outlet is not allowed.
     */
    private Venue resolveVenue(VenueType type, String outletId, String venueName, String venueAddress,
                               Double latitude, Double longitude) {
        String id = blankToNull(outletId);
        String name = blankToNull(venueName);
        if (type == VenueType.OUTLET) {
            if (id == null) {
                throw badRequest("outletId is required when venueType is OUTLET");
            }
            Outlet outlet = outletRepository.findById(id)
                    .filter(o -> o.getStatus() == OutletStatus.ACTIVE)
                    .orElseThrow(() -> badRequest("Outlet not found or not active: " + id));
            return new Venue(type, outlet, outlet.getName(), blankToNull(venueAddress), outlet.getLocation());
        }
        if (id != null) {
            throw badRequest("outletId is only for venueType OUTLET");
        }
        if (name == null) {
            throw badRequest("venueName is required for " + type + " (e.g. the mall, park or fair name)");
        }
        GeoJsonPoint location = latitude != null && longitude != null ? new GeoJsonPoint(longitude, latitude) : null;
        return new Venue(type, null, name, blankToNull(venueAddress), location);
    }

    /** A new activity with the who / where fields filled in. */
    private Activity newActivity(User actor, ActivityType type, Venue venue, String clientActivityId,
                                 boolean planned, ActivityStatus status, String activityDay) {
        // Copy of the person's ancestors; their managers can then see and verify the activity
        List<String> userPath = new ArrayList<>();
        if (actor.getPath() != null) {
            userPath.addAll(actor.getPath());
        }
        Outlet outlet = venue.outlet();
        return Activity.builder()
                .activityNumber(nextNumber("ACT", "ACTIVITY", Instant.now()))
                .clientActivityId(clientActivityId)
                .type(type)
                .status(status)
                .planned(planned)
                .venueType(venue.type())
                .venueName(venue.name())
                .venueAddress(venue.address())
                .outletId(outlet != null ? outlet.getId() : null)
                .outletCode(outlet != null ? outlet.getOutletCode() : null)
                .outletName(outlet != null ? outlet.getName() : null)
                .territoryId(outlet != null ? outlet.getTerritoryId() : null)
                .userId(actor.getId())
                .userName(actor.getUsername())
                .userRole(actor.getRole())
                .userPath(userPath)
                .activityDay(activityDay)
                .createdBy(actor.getId())
                .updatedBy(actor.getId())
                .build();
    }

    private Activity saveNew(Activity activity, String clientActivityId, User actor) {
        try {
            return activityRepository.save(activity);
        } catch (DuplicateKeyException e) {
            // Two uploads with the same clientActivityId arrived at the same moment
            if (clientActivityId != null) {
                Activity winner = activityRepository.findByClientActivityId(clientActivityId).orElse(null);
                if (winner != null) {
                    return ownedOrConflict(winner, actor);
                }
            }
            throw conflict("An activity with the same number or client id already exists");
        }
    }

    private record Range(Double distance, Boolean within) {
    }

    /** Distance from the place; null when the place has no saved location. Refused only if the geofence is on. */
    private Range checkRange(GeoJsonPoint place, double latitude, double longitude) {
        if (place == null) {
            return new Range(null, null);
        }
        double meters = GeoUtils.distanceMeters(latitude, longitude, place.getY(), place.getX());
        boolean within = meters <= radiusMeters;
        if (enforceGeofence && !within) {
            throw badRequest(String.format("You are %.0f m from the venue. Record the activity within %.0f m.",
                    meters, radiusMeters));
        }
        return new Range(Math.round(meters * 10.0) / 10.0, within);
    }

    /** The extra things each kind of activity must have. */
    private void requireTypeRules(ActivityType type, DisplayType displayType, String promotionName,
                                  String campaignName, List<ActivityProduct> products) {
        switch (type) {
            case PRODUCT_DISPLAY_SETUP -> {
                if (displayType == null) {
                    throw badRequest("displayType is required for a product display setup");
                }
                if (products == null || products.isEmpty()) {
                    throw badRequest("At least one product is required for a product display setup");
                }
            }
            case PROMOTIONAL_SETUP -> {
                if (promotionName == null) {
                    throw badRequest("promotionName is required for a promotional setup");
                }
            }
            case FESTIVAL_CAMPAIGN -> {
                if (campaignName == null) {
                    throw badRequest("campaignName is required for a festival campaign");
                }
            }
            case SHELF_ARRANGEMENT -> {
                // nothing extra
            }
        }
    }

    /**
     * visitId is optional (unless app.activity.require-visit=true for outlet activities). When given, the venue
     * must be an outlet of that visit, the visit must belong to the caller and be IN_PROGRESS or COMPLETED.
     * Accepts the visit number (VI000000001) or the Mongo id.
     */
    private Visit resolveVisit(String visitId, Outlet outlet, User actor) {
        if (visitId == null || visitId.isBlank()) {
            if (requireVisit && outlet != null) {
                throw badRequest("visitId is required: record the outlet activity during a visit");
            }
            return null;
        }
        if (outlet == null) {
            throw badRequest("A visit can be linked only to an activity at an outlet");
        }
        String key = visitId.trim();
        Visit visit = visitRepository.findByVisitId(key)
                .or(() -> visitRepository.findById(key))
                .orElseThrow(() -> badRequest("Visit not found: " + key));
        if (!actor.getId().equals(visit.getUserId())) {
            throw forbidden("This visit belongs to another user");
        }
        // A visit holds several outlets, stored by outlet id or outlet code
        List<String> outlets = visit.getOutletCodes();
        if (outlets == null || !(outlets.contains(outlet.getId()) || outlets.contains(outlet.getOutletCode()))) {
            throw badRequest("Outlet " + outlet.getName() + " is not part of visit " + visit.getVisitId());
        }
        if (visit.getStatus() != VisitStatus.IN_PROGRESS && visit.getStatus() != VisitStatus.COMPLETED) {
            throw badRequest("Activities can be recorded only in a visit that is IN_PROGRESS or COMPLETED");
        }
        return visit;
    }

    /**
     * Checks each ImageKit photo: it must exist and be in the VisitImages folder (ImageKitService),
     * be recent, not be sent twice, and not be used by another activity already.
     * keep = fileIds already on this activity (allowed again when editing it).
     */
    private List<MediaRef> loadPhotos(List<String> fileIds, Set<String> keep, User actor, Instant now) {
        List<MediaRef> photos = new ArrayList<>();
        for (String fileId : cleanIds(fileIds)) {
            MediaRef photo = imageKitService.verifyUploadedFile(fileId, MediaFolder.VISIT_IMAGES, actor.getId());
            if (keep.contains(fileId)) {
                photos.add(photo);
                continue;
            }
            if (photo.getUploadedAt() != null && photo.getUploadedAt().isBefore(now.minus(MAX_OFFLINE_AGE))) {
                throw badRequest("Photo " + fileId + " is older than " + MAX_OFFLINE_AGE.toDays() + " days. Take a new photo.");
            }
            if (activityRepository.existsByBeforePhotosFileIdOrAfterPhotosFileId(fileId, fileId)) {
                throw badRequest("Photo " + fileId + " is already used in another activity. Take a new photo.");
            }
            photos.add(photo);
        }
        return photos;
    }

    /** The same photo cannot be both a before and an after photo. */
    private void requireNoSharedPhoto(List<MediaRef> before, List<MediaRef> after) {
        Set<String> beforeIds = new HashSet<>();
        before.forEach(p -> beforeIds.add(p.getFileId()));
        for (MediaRef p : after) {
            if (beforeIds.contains(p.getFileId())) {
                throw badRequest("Photo " + p.getFileId() + " is sent as both a before and an after photo");
            }
        }
    }

    private Set<String> ownPhotoIds(Activity activity) {
        Set<String> ids = new HashSet<>();
        activity.getBeforePhotos().forEach(p -> ids.add(p.getFileId()));
        activity.getAfterPhotos().forEach(p -> ids.add(p.getFileId()));
        return ids;
    }

    private List<ActivityProduct> buildProducts(List<ActivityProductRequest> requested) {
        List<ActivityProduct> products = new ArrayList<>();
        if (requested == null) {
            return products;
        }
        Set<String> seen = new LinkedHashSet<>();
        Map<String, Product> found = new HashMap<>();
        productRepository.findAllById(requested.stream().map(ActivityProductRequest::getProductId).toList())
                .forEach(p -> found.put(p.getId(), p));

        for (ActivityProductRequest item : requested) {
            if (!seen.add(item.getProductId())) {
                throw badRequest("The product " + item.getProductId() + " is listed twice");
            }
            Product product = found.get(item.getProductId());
            if (product == null) {
                throw badRequest("Product not found: " + item.getProductId());
            }
            if (item.getQuantity() == null && item.getFacings() == null) {
                throw badRequest("Send the quantity or the facings for " + product.getName());
            }
            products.add(ActivityProduct.builder()
                    .productId(product.getId())
                    .skuCode(product.getSkuCode())
                    .productName(product.getName())
                    .quantity(item.getQuantity())
                    .facings(item.getFacings())
                    .shelfPosition(item.getShelfPosition())
                    .build());
        }
        return products;
    }

    private List<ActivityMaterial> buildMaterials(List<ActivityMaterialRequest> requested) {
        List<ActivityMaterial> materials = new ArrayList<>();
        if (requested == null) {
            return materials;
        }
        for (ActivityMaterialRequest item : requested) {
            materials.add(ActivityMaterial.builder()
                    .materialName(item.getMaterialName().trim().replaceAll("\\s+", " "))
                    .quantity(item.getQuantity())
                    .build());
        }
        return materials;
    }

    /** Accepts the phone's time (offline work) but rejects times in the future or too far in the past. */
    private Instant resolveDeviceTime(Instant deviceTime, Instant now) {
        if (deviceTime == null) {
            return now;
        }
        if (deviceTime.isAfter(now.plus(MAX_CLOCK_SKEW))) {
            throw badRequest("The time sent is in the future. Check the device clock.");
        }
        if (deviceTime.isBefore(now.minus(MAX_OFFLINE_AGE))) {
            throw badRequest("The time sent is older than " + MAX_OFFLINE_AGE.toDays() + " days");
        }
        return deviceTime;
    }

    /** Indian financial year (April to March), e.g. ACT-2627-000123 or LD-2627-000123. The counter is atomic. */
    private String nextNumber(String prefix, String counter, Instant when) {
        LocalDate date = when.atZone(IST).toLocalDate();
        int startYear = date.getMonthValue() >= 4 ? date.getYear() : date.getYear() - 1;
        String fy = String.format("%02d%02d", startYear % 100, (startYear + 1) % 100);
        return String.format("%s-%s-%06d", prefix, fy, sequenceGenerator.next(counter + "-" + fy));
    }

    // =====================================================================
    // Permissions
    // =====================================================================

    private void requireRecorder(User actor) {
        if (actor == null || !RECORDER_ROLES.contains(actor.getRole())) {
            throw forbidden("Only a promoter or a sales representative can record activities");
        }
    }

    private boolean isOwner(Activity activity, User user) {
        return activity.getUserId().equals(user.getId());
    }

    /** A manager above the owner: in the owner's hierarchy path, or admin / national head. */
    private boolean isManagerOf(User user, Activity activity) {
        if (isOwner(activity, user)) {
            return false;
        }
        if (SEE_ALL_ROLES.contains(user.getRole())) {
            return true;
        }
        return activity.getUserPath() != null && activity.getUserPath().contains(user.getId());
    }

    private boolean canView(Activity activity, User user) {
        return isOwner(activity, user) || isManagerOf(user, activity);
    }

    /** By Mongo id or by number (ACT-2627-000123). */
    private Optional<Activity> findActivity(String key) {
        String k = key == null ? "" : key.trim();
        return activityRepository.findById(k).or(() -> activityRepository.findByActivityNumber(k));
    }

    /** Hidden activities look like missing activities (404), so their existence is not revealed. */
    private Activity loadVisible(String activityId, User user) {
        return findActivity(activityId)
                .filter(a -> canView(a, user))
                .orElseThrow(() -> notFound("Activity not found"));
    }

    /** Only the person who recorded the activity may change it. */
    private Activity loadOwned(String activityId, User user) {
        return findActivity(activityId)
                .filter(a -> isOwner(a, user))
                .orElseThrow(() -> notFound("Activity not found"));
    }

    private Activity ownedOrConflict(Activity activity, User user) {
        if (!isOwner(activity, user)) {
            throw conflict("clientActivityId is already used by another user");
        }
        return activity;
    }

    // =====================================================================
    // Mapping and helpers
    // =====================================================================

    private ActivityResponse toResponse(Activity a) {
        return ActivityResponse.builder()
                .id(a.getId())
                .activityNumber(a.getActivityNumber())
                .clientActivityId(a.getClientActivityId())
                .type(a.getType())
                .status(a.getStatus())
                .venueType(a.getVenueType())
                .venueName(a.getVenueName())
                .venueAddress(a.getVenueAddress())
                .venueLatitude(a.getVenueLocation() != null ? a.getVenueLocation().getY() : null)
                .venueLongitude(a.getVenueLocation() != null ? a.getVenueLocation().getX() : null)
                .outletId(a.getOutletId())
                .outletCode(a.getOutletCode())
                .outletName(a.getOutletName())
                .territoryId(a.getTerritoryId())
                .beatId(a.getBeatId())
                .visitId(a.getVisitId())
                .userId(a.getUserId())
                .userName(a.getUserName())
                .userRole(a.getUserRole())
                .activityDay(LocalDate.parse(a.getActivityDay()))
                .planned(a.isPlanned())
                .startedAt(a.getStartedAt())
                .performedAt(a.getPerformedAt())
                // GeoJSON stores longitude first (x), then latitude (y)
                .latitude(a.getLocation() != null ? a.getLocation().getY() : null)
                .longitude(a.getLocation() != null ? a.getLocation().getX() : null)
                .distanceFromOutletMeters(a.getDistanceFromOutletMeters())
                .withinRange(a.getWithinRange())
                .displayType(a.getDisplayType())
                .promotionName(a.getPromotionName())
                .campaignName(a.getCampaignName())
                .description(a.getDescription())
                .products(a.getProducts())
                .materials(a.getMaterials())
                .beforePhotos(a.getBeforePhotos())
                .afterPhotos(a.getAfterPhotos())
                .leadCount(a.getLeadCount())
                .soldCount(a.getSoldCount())
                .orderCount(a.getOrderCount())
                .salesAmount(a.getSalesAmount())
                .orderAmount(a.getOrderAmount())
                .cancellationReason(a.getCancellationReason())
                .reviewedBy(a.getReviewedBy())
                .reviewedByName(a.getReviewedByName())
                .reviewedAt(a.getReviewedAt())
                .reviewRemarks(a.getReviewRemarks())
                .createdAt(a.getCreatedAt())
                .updatedAt(a.getUpdatedAt())
                .build();
    }

    private ActivitySummaryResponse toSummary(Activity a) {
        return ActivitySummaryResponse.builder()
                .id(a.getId())
                .activityNumber(a.getActivityNumber())
                .type(a.getType())
                .status(a.getStatus())
                .venueType(a.getVenueType())
                .venueName(a.getVenueName())
                .outletId(a.getOutletId())
                .outletName(a.getOutletName())
                .userId(a.getUserId())
                .userName(a.getUserName())
                .activityDay(LocalDate.parse(a.getActivityDay()))
                .performedAt(a.getPerformedAt())
                .productCount(a.getProducts().size())
                .photoCount(a.getBeforePhotos().size() + a.getAfterPhotos().size())
                .withinRange(a.getWithinRange())
                .planned(a.isPlanned())
                .leadCount(a.getLeadCount())
                .salesAmount(a.getSalesAmount())
                .orderAmount(a.getOrderAmount())
                .build();
    }

    /** The person who recorded the customer sees the full number; managers see it masked. */
    private LeadResponse toLeadResponse(ActivityLead l, User viewer) {
        boolean recorder = viewer.getId().equals(l.getUserId());
        return LeadResponse.builder()
                .id(l.getId())
                .leadNumber(l.getLeadNumber())
                .activityId(l.getActivityId())
                .activityNumber(l.getActivityNumber())
                .customerName(l.getCustomerName())
                .mobileNumber(recorder ? l.getMobileNumber() : mask(l.getMobileNumber()))
                .outcome(l.getOutcome())
                .items(l.getItems())
                .totalAmount(l.getTotalAmount())
                .paymentMode(l.getPaymentMode())
                .remarks(l.getRemarks())
                .followUpDate(l.getFollowUpDate())
                .userId(l.getUserId())
                .userName(l.getUserName())
                .recordedAt(l.getRecordedAt())
                .build();
    }

    /** "+91 98765 43210", "09876543210", "919876543210" -> "9876543210" */
    private String normalizeMobile(String raw) {
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        } else if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (!digits.matches("[6-9]\\d{9}")) {
            throw badRequest("Invalid mobile number");
        }
        return digits;
    }

    /** 9876543210 -> 98XXXXX210 */
    private String mask(String mobile) {
        if (mobile == null || mobile.length() < 10) {
            return mobile;
        }
        return mobile.substring(0, 2) + "XXXXX" + mobile.substring(mobile.length() - 3);
    }

    private BigDecimal add(BigDecimal total, BigDecimal value) {
        if (value == null) {
            return total;
        }
        return total == null ? value : total.add(value);
    }

    /** Removes empty entries and repeats, keeping the order. */
    private List<String> cleanIds(List<String> ids) {
        if (ids == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(new LinkedHashSet<>(ids.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::trim)
                .toList()));
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
