package com.bnagritech.tradesphere.activity.service.impl;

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
import com.bnagritech.tradesphere.activity.dto.ReviewPlanRequest;
import com.bnagritech.tradesphere.activity.dto.StartActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateLeadOutcomeRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateProductOutcomeRequest;
import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.activity.model.ActivityLead;
import com.bnagritech.tradesphere.activity.model.ActivityProduct;
import com.bnagritech.tradesphere.activity.model.ActivitySaleItem;
import com.bnagritech.tradesphere.activity.repository.ActivityFilter;
import com.bnagritech.tradesphere.activity.repository.ActivityLeadRepository;
import com.bnagritech.tradesphere.activity.repository.ActivityRepository;
import com.bnagritech.tradesphere.activity.service.ActivityService;
import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.auth.repository.UserRepository;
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
import java.util.Locale;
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
    private static final Duration EDIT_WINDOW = Duration.ofHours(48);
    private static final int DEFAULT_SEARCH_DAYS = 7;
    private static final int DEFAULT_SEARCH_LIMIT = 100;
    private static final int MAX_PLAN_DAYS_AHEAD = 60;

    // The only roles that record activities
    private static final Set<UserRole> RECORDER_ROLES = EnumSet.of(UserRole.PROMOTER, UserRole.SALES_REPRESENTATIVE);

    // Roles that see every activity
    private static final Set<UserRole> SEE_ALL_ROLES = EnumSet.of(UserRole.ADMIN, UserRole.NATIONAL_HEAD);

    // Sales and orders: their products are saved in the activity's products (not as leads), and they need items
    private static final Set<OrderOutcome> SALE_OUTCOMES = EnumSet.of(OrderOutcome.SOLD, OrderOutcome.ORDER_PLACED, OrderOutcome.DELIVERED);

    private static final String CUSTOMER_NOT_FOUND = "Customer not found in this activity";
    private static final String PRODUCT_NOT_FOUND = "Product not found in this activity";

    // Outcome changes allowed after a customer was recorded: from -> the outcomes it may move to
    private static final Map<OrderOutcome, Set<OrderOutcome>> LEAD_OUTCOME_CHANGES =
            Map.of(OrderOutcome.ORDER_PLACED, EnumSet.of(OrderOutcome.DELIVERED));

    private final ActivityRepository activityRepository;
    private final ActivityLeadRepository leadRepository;
    private final OutletRepository outletRepository;
    private final ProductRepository productRepository;
    private final VisitRepository visitRepository;
    private final ImageKitService imageKitService;
    private final TerritoryRepository territoryRepository;
    private final SequenceGenerator sequenceGenerator;
    private final UserRepository userRepository;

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
                return toResponse(ownedOrConflict(existing, actor), actor);
            }
        }

        Instant now = Instant.now();
        Instant performedAt = resolveDeviceTime(r.getPerformedAt(), now);

        VenueType venueType = r.getVenueType() != null ? r.getVenueType() : VenueType.OUTLET;
        Venue venue = resolveVenue(venueType, r.getOutletCode(), r.getVenueName(), r.getVenueAddress());
        List<ActivityProduct> products = buildProducts(r.getProducts());
        String promotionName = blankToNull(r.getPromotionName());
        requireTypeRules(r.getType(), r.getDisplayType(), promotionName, products);

        List<MediaRef> photos = loadPhotos(r.getPhotoFileIds(), Set.of(), actor, now);
        if (photos.isEmpty()) {
            throw badRequest("At least one photo is required");
        }


        Activity activity = newActivity(actor, r.getType(), venue, clientActivityId, false, ActivityStatus.SUBMITTED,
                performedAt.atZone(IST).toLocalDate().toString());
        activity.setStartedAt(performedAt);
        activity.setPerformedAt(performedAt);
        activity.setAccuracyMeters(r.getAccuracyMeters());
        activity.setDisplayType(r.getDisplayType());
        activity.setPromotionName(promotionName);
        activity.setDescription(blankToNull(r.getDescription()));
        activity.setProducts(products);
        activity.setActivityPhotos(photos);

        return toResponse(saveNew(activity, clientActivityId, actor), actor);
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
                return toResponse(ownedOrConflict(existing, actor), actor);
            }
        }

        LocalDate today = LocalDate.now(IST);
        if (r.getPlannedDate().isBefore(today)) {
            throw badRequest("plannedDate cannot be in the past");
        }
        if (r.getPlannedDate().isAfter(today.plusDays(MAX_PLAN_DAYS_AHEAD))) {
            throw badRequest("You can plan at most " + MAX_PLAN_DAYS_AHEAD + " days ahead");
        }
        Venue venue = resolveVenue(r.getVenueType(), r.getOutletCode(), r.getVenueName(), r.getVenueAddress());

        Activity activity = newActivity(actor, r.getType(), venue, clientActivityId, true, ActivityStatus.PENDING_APPROVAL,
                r.getPlannedDate().toString());
        activity.setVenueLocation(venue.location());
        activity.setBeatId(venue.outlet() != null ? venue.outlet().getBeatId() : null);
        activity.setDisplayType(r.getDisplayType());
        activity.setPromotionName(blankToNull(r.getPromotionName()));
        activity.setDescription(blankToNull(r.getDescription()));

        return toResponse(saveNew(activity, clientActivityId, actor), actor);
    }

    @Override
    public ActivityResponse startActivity(String activityId, StartActivityRequest r, User actor) {
        Activity activity = loadOwned(activityId, actor);
        if (activity.getStatus() == ActivityStatus.IN_PROGRESS) {
            return toResponse(activity, actor);
        }
        if (activity.getStatus() == ActivityStatus.PENDING_APPROVAL) {
            throw badRequest("This plan is waiting for manager approval. It can be started once it is approved.");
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
        ActivityFilter running = new ActivityFilter(null, null, null, actor.getUsername(), null, null,
                ActivityStatus.IN_PROGRESS, null, null, null, null, null, 1);
        List<Activity> inProgress = activityRepository.search(running);
        if (!inProgress.isEmpty()) {
            throw conflict("Activity " + inProgress.get(0).getActivityNumber()
                    + " is still in progress. Complete or cancel it first.");
        }

        Range range = checkRange(activity.getVenueLocation(), r.getLatitude(), r.getLongitude());
        GeoJsonPoint where = new GeoJsonPoint(r.getLongitude(), r.getLatitude());
        if (activity.getVenueLocation() == null) {
            activity.setVenueLocation(where);
        }

        activity.setStatus(ActivityStatus.IN_PROGRESS);
        activity.setActivityDay(startDay.toString());
        activity.setStartedAt(startedAt);
        activity.setLocation(where);
        activity.setAccuracyMeters(r.getAccuracyMeters());
        activity.setDistanceFromOutletMeters(range.distance());
        activity.setWithinRange(range.within());
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity), actor);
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
        if (r.getDescription() != null) activity.setDescription(blankToNull(r.getDescription()));
        // The sales and orders already recorded stay in the products
        if (r.getProducts() != null) activity.setProducts(withSaleLinesOf(activity, buildProducts(r.getProducts())));


        requireTypeRules(activity.getType(), activity.getDisplayType(), activity.getPromotionName(), displayProductsOf(activity));

        // Photos of the work, when the app sends them
        if (r.getPhotoFileIds() != null) {
            List<MediaRef> photos = loadPhotos(r.getPhotoFileIds(), ownPhotoIds(activity), actor, Instant.now());
            if (!photos.isEmpty()) {
                activity.setActivityPhotos(photos);
            }
        }

        activity.setPerformedAt(performedAt);
        activity.setStatus(ActivityStatus.SUBMITTED);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity), actor);
    }

    @Override
    public ActivityResponse cancelActivity(String activityId, CancelActivityRequest r, User actor) {
        Activity activity = loadVisible(activityId, actor);
        if (!isOwner(activity, actor) && !isManagerOf(actor, activity)) {
            throw forbidden("You are not allowed to cancel this activity");
        }
        if (activity.getStatus() != ActivityStatus.PLANNED && activity.getStatus() != ActivityStatus.PENDING_APPROVAL
                && activity.getStatus() != ActivityStatus.IN_PROGRESS) {
            throw badRequest("Only a PLANNED, PENDING_APPROVAL or IN_PROGRESS activity can be cancelled. Current status: " + activity.getStatus());
        }
        if (activity.getSoldCount() > 0 || activity.getOrderCount() > 0) {
            throw badRequest("Sales or orders are recorded in this activity, so it cannot be cancelled. Complete it instead.");
        }
        activity.setStatus(ActivityStatus.CANCELLED);
        activity.setCancellationReason(r.getReason().trim());
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity), actor);
    }

    // =====================================================================
    // Customers, orders and sales during the activity
    // =====================================================================

    @Override
    public List<LeadResponse> addLeads(String activityId, AddLeadsRequest r, User actor) {
        Activity activity = loadOwned(activityId, actor);
        Instant editUntil = editWindowEnds(activity);
        boolean open = activity.getStatus() == ActivityStatus.IN_PROGRESS
                || ((activity.getStatus() == ActivityStatus.SUBMITTED || activity.getStatus() == ActivityStatus.REJECTED)
                    && editUntil != null
                    && editUntil.isAfter(Instant.now()));
        if (!open) {
            throw badRequest("Customers can be added while the activity is IN_PROGRESS, or within "
                    + EDIT_WINDOW.toHours() + " hours of "
                    + "recording it (or of being sent back) before it is verified. Current status: " + activity.getStatus());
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
        // ...and against the sales and orders kept in the activity's products
        Set<String> saleMobiles = saleCustomerMobiles(activity);
        for (String mobile : mobiles) {
            if (saleMobiles.contains(mobile)) {
                throw badRequest("Customer " + mask(mobile) + " is already recorded in this activity");
            }
        }

        Instant now = Instant.now();
        List<ActivityLead> customers = new ArrayList<>();
        List<ActivityLead> leads = new ArrayList<>();   // INTERESTED, NOT_INTERESTED, FOLLOW_UP: saved as leads
        for (int i = 0; i < r.getLeads().size(); i++) {
            ActivityLead customer = buildLead(r.getLeads().get(i), mobiles.get(i), activity, actor, now);
            customers.add(customer);
            if (!SALE_OUTCOMES.contains(customer.getOutcome())) {
                leads.add(customer);
            }
        }

        if (!leads.isEmpty()) {
            try {
                leadRepository.saveAll(leads);
            } catch (DuplicateKeyException e) {
                throw conflict("One of these customers was just recorded in this activity. Refresh and try again.");
            }
        }

        // SOLD, ORDER_PLACED, DELIVERED: their products go into the activity, one line per product
        List<ActivityProduct> products = new ArrayList<>(allProducts(activity));
        for (ActivityLead customer : customers) {
            if (SALE_OUTCOMES.contains(customer.getOutcome())) {
                products.addAll(saleLines(customer));
            }
        }
        activity.setProducts(products);

        // Keep the totals on the activity up to date
        activity.setLeadCount(activity.getLeadCount() + customers.size());
        refreshSalesTotals(activity);
        activity.setUpdatedBy(actor.getId());
        activityRepository.save(activity);

        return customers.stream().map(c -> toLeadResponse(c, actor)).toList();
    }

    @Override
    public List<LeadResponse> getLeads(String activityId, User actor) {
        Activity activity = loadVisible(activityId, actor);
        return leadRepository.findByActivityIdOrderByRecordedAtAsc(activity.getId()).stream()
                .map(l -> toLeadResponse(l, actor))
                .toList();
    }

    @Override
    public LeadResponse updateLeadOutcome(String activityId, String leadId, UpdateLeadOutcomeRequest r, User actor) {
        requireRecorder(actor);

        Activity activity = findActivity(activityId).orElse(null);
        String key = leadId == null ? "" : leadId.trim();

        // A customer saved as a lead (also orders taken before sales moved to the products)
        ActivityLead lead = findLead(key)
                .filter(l -> activity != null && activity.getId().equals(l.getActivityId()))
                .orElse(null);
        if (lead != null) {
            // Only the person who recorded the customer may change it; anyone else gets a 404
            if (!isRecorder(lead.getUserName(), actor)) {
                throw notFound(CUSTOMER_NOT_FOUND);
            }
            requireOutcomeChange(lead.getCustomerName(), lead.getOutcome(), r.getOutcome());
            lead.setOutcome(r.getOutcome());
            ActivityLead saved = leadRepository.save(lead);
            // The totals follow the new outcome: a delivered order becomes a sale
            refreshSalesTotals(activity);
            activity.setUpdatedBy(actor.getId());
            activityRepository.save(activity);
            return toLeadResponse(saved, actor);
        }

        // A sale or order: its lines in the activity's products, tied to the customer's number
        List<ActivityProduct> lines = activity == null ? List.of()
                : saleLinesOf(activity).stream().filter(line -> key.equals(line.getLeadNumber())).toList();
        if (lines.isEmpty() || !isRecorder(lines.get(0).getUserName(), actor)) {
            throw notFound(CUSTOMER_NOT_FOUND);
        }
        // Every product must be at the same outcome for the whole customer to change; otherwise each product is updated on its own
        ActivityProduct first = lines.get(0);
        if (lines.stream().anyMatch(line -> line.getOutcome() != first.getOutcome())) {
            throw badRequest("The products of " + first.getCustomerName() + " have different outcomes. "
                    + "Update each product with its own outcome.");
        }
        requireOutcomeChange(first.getCustomerName(), first.getOutcome(), r.getOutcome());
        lines.forEach(line -> line.setOutcome(r.getOutcome()));
        refreshSalesTotals(activity);
        activity.setUpdatedBy(actor.getId());
        activityRepository.save(activity);
        return toLeadResponse(saleCustomer(activity, lines), actor);
    }

    /** The recorder changes the outcome of one product of a sale or order. The other products keep theirs. */
    @Override
    public ActivityResponse updateProductOutcome(String activityId, UpdateProductOutcomeRequest r, User actor) {
        requireRecorder(actor);

        Activity activity = findActivity(activityId).orElseThrow(() -> notFound(PRODUCT_NOT_FOUND));
        String leadNumber = r.getLeadNumber().trim();
        String skuCode = r.getSkuCode().trim();
        ActivityProduct line = saleLinesOf(activity).stream()
                .filter(p -> leadNumber.equals(p.getLeadNumber()) && skuCode.equals(p.getSkuCode()))
                .findFirst()
                .orElseThrow(() -> notFound(PRODUCT_NOT_FOUND));
        // Only the person who recorded the sale may change it; anyone else gets a 404
        if (!isRecorder(line.getUserName(), actor)) {
            throw notFound(PRODUCT_NOT_FOUND);
        }
        requireOutcomeChange(line.getCustomerName(), line.getOutcome(), r.getOutcome());
        line.setOutcome(r.getOutcome());
        refreshSalesTotals(activity);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity), actor);
    }

    private ActivityLead buildLead(LeadRequest r, String mobile, Activity activity, User actor, Instant now) {
        if (!r.isConsentGiven()) {
            throw badRequest("consentGiven must be true to save " + r.getCustomerName() + "'s number");
        }

        List<ActivitySaleItem> items = buildSaleItems(r.getItems());
        if (SALE_OUTCOMES.contains(r.getOutcome()) && items.isEmpty()) {
            throw badRequest("items are required when the outcome is " + r.getOutcome() + " (" + r.getCustomerName() + ")");
        }
        if (!SALE_OUTCOMES.contains(r.getOutcome()) && !items.isEmpty()) {
            throw badRequest("items are allowed only for SOLD, ORDER_PLACED or DELIVERED (" + r.getCustomerName() + ")");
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
        productRepository.findAllById(requested.stream().map(i -> i.getSkuCode().trim()).toList())
                .forEach(p -> found.put(p.getId(), p));

        Set<String> seen = new HashSet<>();
        for (LeadItemRequest item : requested) {
            String skuCode = item.getSkuCode().trim();
            if (!seen.add(skuCode)) {
                throw badRequest("The product " + skuCode + " is listed twice");
            }
            Product product = found.get(skuCode);
            if (product == null || product.getStatus() != ProductStatus.ACTIVE) {
                throw badRequest("Product not found or not active: " + skuCode);
            }
            BigDecimal price = item.getUnitPrice() != null ? item.getUnitPrice() : product.getSellingPrice();
            if (price == null) {
                throw badRequest("No price for " + product.getName() + ". Send unitPrice.");
            }
            BigDecimal unitPrice = price.setScale(2, RoundingMode.HALF_UP);
            items.add(ActivitySaleItem.builder()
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
        // A plan the manager sent back goes through approval again; it has not been done yet
        boolean sentBackPlan = isSentBackPlan(activity);
        if (sentBackPlan) {
            if (LocalDate.parse(activity.getActivityDay()).isBefore(LocalDate.now(IST))) {
                throw badRequest("This plan is for " + activity.getActivityDay() + ", which has passed. Plan again instead.");
            }
        } else {
            Instant editUntil = editWindowEnds(activity);
            if (editUntil != null && editUntil.isBefore(Instant.now())) {
                throw badRequest("An activity can be changed only within " + EDIT_WINDOW.toHours()
                        + " hours of recording it (or of being sent back for correction)");
            }
        }

        if (r.getDisplayType() != null) activity.setDisplayType(r.getDisplayType());
        if (r.getPromotionName() != null) activity.setPromotionName(blankToNull(r.getPromotionName()));
        if (r.getDescription() != null) activity.setDescription(blankToNull(r.getDescription()));
        // The sales and orders already recorded stay in the products
        if (r.getProducts() != null) activity.setProducts(withSaleLinesOf(activity, buildProducts(r.getProducts())));


        Set<String> own = ownPhotoIds(activity);
        if (r.getPhotoFileIds() != null) {
            List<MediaRef> photos = loadPhotos(r.getPhotoFileIds(), own, actor, Instant.now());
            if (photos.isEmpty()) {
                throw badRequest("At least one photo is required");
            }
            activity.setActivityPhotos(photos);
        }

        // The rules of the type must still hold after the change
        requireTypeRules(activity.getType(), activity.getDisplayType(), activity.getPromotionName(), displayProductsOf(activity));

        // It goes back to the manager; a sent-back plan goes back for approval first
        activity.setStatus(sentBackPlan ? ActivityStatus.PENDING_APPROVAL : ActivityStatus.SUBMITTED);
        activity.setReviewedBy(null);
        activity.setReviewedByName(null);
        activity.setReviewedAt(null);
        activity.setReviewRemarks(null);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity), actor);
    }

    @Override
    public ActivityResponse approvePlan(String activityId, ReviewPlanRequest r, User actor) {
        Activity activity = loadVisible(activityId, actor);

        if (!isManagerOf(actor, activity)) {
            throw forbidden("Only a manager above the person who planned it can approve or send back a plan");
        }
        if (activity.getStatus() != ActivityStatus.PENDING_APPROVAL) {
            throw badRequest("Only a plan waiting for approval can be approved. Current status: " + activity.getStatus());
        }
        if (LocalDate.parse(activity.getActivityDay()).isBefore(LocalDate.now(IST))) {
            throw badRequest("This plan is for " + activity.getActivityDay() + ", which has passed");
        }
        if (r.getApproved() == null) {
            throw badRequest("approved is required (true to approve, false to send the plan back)");
        }
        String remarks = blankToNull(r.getRemarks());
        if (!r.getApproved() && remarks == null) {
            throw badRequest("remarks (the reason) are required when a plan is sent back");
        }

        activity.setStatus(r.getApproved() ? ActivityStatus.PLANNED : ActivityStatus.REJECTED);
        activity.setReviewedBy(actor.getId());
        activity.setReviewedByName(actor.getUsername());
        activity.setReviewedAt(Instant.now());
        activity.setReviewRemarks(remarks);
        activity.setUpdatedBy(actor.getId());
        return toResponse(activityRepository.save(activity), actor);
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
        return toResponse(activityRepository.save(activity), actor);
    }

    // =====================================================================
    // Read
    // =====================================================================

    @Override
    public ActivityResponse getActivityById(String activityId, User actor) {
        return toResponse(loadVisible(activityId, actor), actor);
    }

    @Override
    public List<ActivitySummaryResponse> listPlanApprovals(User actor) {
        if (RECORDER_ROLES.contains(actor.getRole())) {
            return List.of();
        }
        LocalDate today = LocalDate.now(IST);
        ActivitySearchRequest r = ActivitySearchRequest.builder()
                .status(ActivityStatus.PENDING_APPROVAL)
                .fromDate(today)
                .toDate(today.plusDays(MAX_PLAN_DAYS_AHEAD))
                .build();
        // A manager cannot approve their own plan, so it is left out of their queue
        return searchActivities(r, actor).stream()
                .filter(plan -> !actor.getUsername().equals(plan.getUserName()))
                .toList();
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
        // Activities are stored with the recorder's login name, which is kept in lower case
        String typedName = blankToNull(r.getUserName());
        String recordedBy = Boolean.TRUE.equals(r.getMine()) ? actor.getUsername()
                : typedName == null ? null : typedName.toLowerCase(Locale.ROOT);
        int limit = r.getLimit() != null ? r.getLimit() : DEFAULT_SEARCH_LIMIT;

        // Everyone except admins and national heads sees their own activities and those of people below them,
        // both as the hierarchy was when each activity was recorded and as it is today
        boolean seeAll = SEE_ALL_ROLES.contains(actor.getRole());
        ActivityFilter filter = new ActivityFilter(
                seeAll ? null : actor.getUsername(),
                seeAll ? null : actor.getId(),
                seeAll ? null : teamLoginNames(actor),
                recordedBy,
                blankToNull(r.getOutletCode()),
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

    // =====================================================================
    // Nightly job
    // =====================================================================

    @Override
    public int markMissedActivities() {
        String today = LocalDate.now(IST).toString();
        // A plan that was never approved, or never started, has missed its day too
        List<Activity> overdue = new ArrayList<>(
                activityRepository.findByStatusAndActivityDayLessThan(ActivityStatus.PLANNED, today));
        overdue.addAll(activityRepository.findByStatusAndActivityDayLessThan(ActivityStatus.PENDING_APPROVAL, today));
        for (Activity activity : overdue) {
            activity.setStatus(ActivityStatus.MISSED);
            activity.setUpdatedBy("system");
        }
        if (!overdue.isEmpty()) {
            activityRepository.saveAll(overdue);
        }
        return overdue.size();
    }
    // Rules

    /** What the activity needs to know about the place. outlet is null when the venue is not an outlet. */
    private record Venue(VenueType type, Outlet outlet, String name, String address, GeoJsonPoint location) {
    }

    private Venue resolveVenue(VenueType type, String outletId, String venueName, String venueAddress) {
        String id = blankToNull(outletId);
        String name = blankToNull(venueName);
        if (type == VenueType.OUTLET) {
            if (id == null) {
                throw badRequest("outletCode is required when venueType is OUTLET");
            }
            // The outlet's Mongo id (what the app sends) or its outlet code
            Outlet outlet = outletRepository.findById(id)
                    .or(() -> outletRepository.findByOutletCode(id))
                    .filter(o -> o.getStatus() == OutletStatus.ACTIVE)
                    .orElseThrow(() -> badRequest("Outlet not found or not active: " + id));
            return new Venue(type, outlet, outlet.getName(), blankToNull(venueAddress), outlet.getLocation());
        }
        if (id != null) {
            throw badRequest("outletCode is only for venueType OUTLET");
        }
        if (name == null) {
            throw badRequest("venueName is required for " + type + " (e.g. the mall, park or fair name)");
        }
        // A place that is not an outlet has no saved location; it is recorded where the work is started
        return new Venue(type, null, name, blankToNull(venueAddress), null);
    }

    /** A new activity with who / where fields filled in. */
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
                .outletCode(outlet != null ? outlet.getOutletCode() : null)
                .outletName(outlet != null ? outlet.getName() : null)
                .territoryId(outlet != null ? outlet.getTerritoryId() : null)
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
    private void requireTypeRules(ActivityType type, DisplayType displayType, String promotionName, List<ActivityProduct> products) {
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
            case SHELF_ARRANGEMENT -> {
                // nothing extra
            }
        }
    }

    private Visit resolveVisit(String activityNumber, Outlet outlet, User actor) {
        if (activityNumber== null || activityNumber.isBlank()) {
            if (requireVisit && outlet != null) {
                throw badRequest("Activity is required: record the outlet activity during a activity");
            }
            return null;
        }
        if (outlet == null) {
            throw badRequest("A visit can be linked only to an activity at an outlet");
        }
        String key = activityNumber.trim();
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
            if (activityRepository.existsByPhotoFileId(fileId)) {
                throw badRequest("Photo " + fileId + " is already used in another activity. Take a new photo.");
            }
            photos.add(photo);
        }
        return photos;
    }




    private Set<String> ownPhotoIds(Activity activity) {
        Set<String> ids = new HashSet<>();
        activity.getActivityPhotos().forEach(p -> ids.add(p.getFileId()));
        return ids;
    }

    private List<ActivityProduct> buildProducts(List<ActivityProductRequest> requested) {
        List<ActivityProduct> products = new ArrayList<>();
        if (requested == null) {
            return products;
        }
        Set<String> seen = new LinkedHashSet<>();
        Map<String, Product> found = new HashMap<>();
        productRepository.findAllById(requested.stream().map(ActivityProductRequest::getSkuCode).toList())
                .forEach(p -> found.put(p.getId(), p));

        for (ActivityProductRequest item : requested) {
            if (!seen.add(item.getSkuCode())) {
                throw badRequest("The product " + item.getSkuCode() + " is listed twice");
            }
            Product product = found.get(item.getSkuCode());
            if (product == null) {
                throw badRequest("Product not found: " + item.getSkuCode());
            }
            if (item.getQuantity() == null && item.getFacings() == null) {
                throw badRequest("Send the quantity or the facings for " + product.getName());
            }
            products.add(ActivityProduct.builder()
                    .skuCode(product.getSkuCode())
                    .productName(product.getName())
                    .quantity(item.getQuantity())
                    .facings(item.getFacings())
                    .shelfPosition(item.getShelfPosition())
                    .build());
        }
        return products;
    }


    /** Every product line of the activity: display products, and the sales and orders (which have an outcome). */
    private List<ActivityProduct> allProducts(Activity activity) {
        return activity.getProducts() == null ? List.of() : activity.getProducts();
    }

    /** The products that were displayed or arranged (not sales). */
    private List<ActivityProduct> displayProductsOf(Activity activity) {
        return allProducts(activity).stream().filter(p -> p.getOutcome() == null).toList();
    }

    /** The sales and orders recorded in the activity, one line per product. */
    private List<ActivityProduct> saleLinesOf(Activity activity) {
        return allProducts(activity).stream().filter(p -> p.getOutcome() != null).toList();
    }

    /** The display products sent now, followed by the sales and orders already recorded. */
    private List<ActivityProduct> withSaleLinesOf(Activity activity, List<ActivityProduct> displayProducts) {
        List<ActivityProduct> all = new ArrayList<>(displayProducts);
        all.addAll(saleLinesOf(activity));
        return all;
    }

    /** One line per product of a sale or order, tied to the customer's number, with the mobile number and the remark. */
    private List<ActivityProduct> saleLines(ActivityLead customer) {
        List<ActivityProduct> lines = new ArrayList<>();
        for (ActivitySaleItem item : customer.getItems()) {
            lines.add(ActivityProduct.builder()
                    .skuCode(item.getSkuCode())
                    .productName(item.getProductName())
                    .quantity(item.getQuantity())
                    .unitPrice(item.getUnitPrice())
                    .amount(item.getAmount())
                    .outcome(customer.getOutcome())
                    .leadNumber(customer.getLeadNumber())
                    .customerName(customer.getCustomerName())
                    .mobileNumber(customer.getMobileNumber())
                    .remarks(customer.getRemarks())
                    .paymentMode(customer.getPaymentMode())
                    .userName(customer.getUserName())
                    .recordedAt(customer.getRecordedAt())
                    .build());
        }
        return lines;
    }

    /** The customer as one record again (for the response), built from the lines of one sale or order. */
    private ActivityLead saleCustomer(Activity activity, List<ActivityProduct> lines) {
        ActivityProduct first = lines.get(0);
        List<ActivitySaleItem> items = new ArrayList<>();
        BigDecimal total = null;
        for (ActivityProduct line : lines) {
            items.add(ActivitySaleItem.builder()
                    .skuCode(line.getSkuCode())
                    .productName(line.getProductName())
                    .quantity(line.getQuantity())
                    .unitPrice(line.getUnitPrice())
                    .amount(line.getAmount())
                    .build());
            total = add(total, line.getAmount());
        }
        return ActivityLead.builder()
                .leadNumber(first.getLeadNumber())
                .activityId(activity.getId())
                .activityNumber(activity.getActivityNumber())
                .customerName(first.getCustomerName())
                .mobileNumber(first.getMobileNumber())
                .remarks(first.getRemarks())
                .outcome(first.getOutcome())
                .items(items)
                .totalAmount(total)
                .paymentMode(first.getPaymentMode())
                .userName(first.getUserName())
                .recordedAt(first.getRecordedAt())
                .build();
    }

    /**
     * Sets the sales and order totals from the products and from older leads, so they always match the outcomes.
     * SOLD and DELIVERED are sales; ORDER_PLACED is an order that is not delivered yet.
     * The count is of customers: a customer with one product delivered and another still on order is in both.
     */
    private void refreshSalesTotals(Activity activity) {
        BigDecimal salesAmount = new BigDecimal("0.00");
        BigDecimal orderAmount = new BigDecimal("0.00");
        Set<String> soldCustomers = new HashSet<>();
        Set<String> orderCustomers = new HashSet<>();

        for (ActivityProduct line : saleLinesOf(activity)) {
            if (isSale(line.getOutcome())) {
                salesAmount = add(salesAmount, line.getAmount());
                soldCustomers.add(line.getLeadNumber());
            } else if (line.getOutcome() == OrderOutcome.ORDER_PLACED) {
                orderAmount = add(orderAmount, line.getAmount());
                orderCustomers.add(line.getLeadNumber());
            }
        }
        // Customers recorded as leads before sales moved to the products
        for (ActivityLead lead : leadRepository.findByActivityIdOrderByRecordedAtAsc(activity.getId())) {
            if (isSale(lead.getOutcome())) {
                salesAmount = add(salesAmount, lead.getTotalAmount());
                soldCustomers.add(lead.getLeadNumber());
            } else if (lead.getOutcome() == OrderOutcome.ORDER_PLACED) {
                orderAmount = add(orderAmount, lead.getTotalAmount());
                orderCustomers.add(lead.getLeadNumber());
            }
        }

        activity.setSalesAmount(salesAmount);
        activity.setOrderAmount(orderAmount);
        activity.setSoldCount(soldCustomers.size());
        activity.setOrderCount(orderCustomers.size());
    }

    private static boolean isSale(OrderOutcome outcome) {
        return outcome == OrderOutcome.SOLD || outcome == OrderOutcome.DELIVERED;
    }

    /** The mobile numbers of the customers with a sale or order in this activity. */
    private Set<String> saleCustomerMobiles(Activity activity) {
        Set<String> mobiles = new HashSet<>();
        for (ActivityProduct line : saleLinesOf(activity)) {
            if (line.getMobileNumber() != null) {
                mobiles.add(line.getMobileNumber());
            }
        }
        return mobiles;
    }

    /**
     * The products as they are. A sale's mobile number is shown in full only to the person who recorded it;
     * anyone else sees it masked, as on the leads.
     */
    private List<ActivityProduct> productsFor(Activity a, User viewer) {
        return allProducts(a).stream()
                .map(p -> p.getOutcome() == null || p.getMobileNumber() == null || isRecorder(p.getUserName(), viewer)
                        ? p
                        : p.toBuilder().mobileNumber(mask(p.getMobileNumber())).build())
                .toList();
    }

    private void requireOutcomeChange(String customerName, OrderOutcome from, OrderOutcome to) {
        if (!LEAD_OUTCOME_CHANGES.getOrDefault(from, Set.of()).contains(to)) {
            throw badRequest("The outcome of " + customerName + " cannot be changed from " + from + " to " + to);
        }
    }

    private boolean isRecorder(String userName, User user) {
        return user.getUsername() != null && user.getUsername().equals(userName);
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
    // Permissions

    private void requireRecorder(User actor) {
        if (actor == null || !RECORDER_ROLES.contains(actor.getRole())) {
            throw forbidden("Only a promoter or a sales representative can record activities");
        }
    }

    /** Activities are stored with the login name of the person who recorded them, not the Mongo id. */
    private boolean isOwner(Activity activity, User user) {
        return user.getUsername() != null && user.getUsername().equals(activity.getUserName());
    }

    /**
     * A manager above the owner, or admin / national head. "Above" is checked against the path the activity was
     * recorded with and against the owner's path today, so someone moved to a new manager is covered too.
     */
    private boolean isManagerOf(User user, Activity activity) {
        if (isOwner(activity, user)) {
            return false;
        }
        if (SEE_ALL_ROLES.contains(user.getRole())) {
            return true;
        }
        if (activity.getUserPath() != null && activity.getUserPath().contains(user.getId())) {
            return true;
        }
        return currentPathOfOwner(activity).contains(user.getId());
    }

    /** The owner's hierarchy path as it is today (empty if the owner no longer exists). */
    private List<String> currentPathOfOwner(Activity activity) {
        if (activity.getUserName() == null) {
            return List.of();
        }
        return userRepository.findByUserName(activity.getUserName())
                .map(User::getPath)
                .orElse(List.of());
    }

    /** Login names of everyone whose path today includes this user, at any depth: their current team. */
    private List<String> teamLoginNames(User viewer) {
        return userRepository.findByPath(viewer.getId()).stream()
                .map(User::getUsername)
                .toList();
    }

    private boolean canView(Activity activity, User user) {
        return isOwner(activity, user) || isManagerOf(user, activity);
    }

    /** By Mongo id or by number (ACT-2627-000123). */
    private Optional<Activity> findActivity(String key) {
        String k = key == null ? "" : key.trim();
        return activityRepository.findById(k).or(() -> activityRepository.findByActivityNumber(k));
    }

    /** By Mongo id or by lead number (LD-2627-000123). */
    private Optional<ActivityLead> findLead(String key) {
        String k = key == null ? "" : key.trim();
        return leadRepository.findById(k).or(() -> leadRepository.findByLeadNumber(k));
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

    /**
     * When the activity can no longer be changed by the person who recorded it: EDIT_WINDOW after it was recorded,
     * or after it was sent back for correction. Null when there is no time to measure from.
     */
    private Instant editWindowEnds(Activity activity) {
        Instant start = activity.getStatus() == ActivityStatus.REJECTED && activity.getReviewedAt() != null
                ? activity.getReviewedAt()
                : activity.getCreatedAt();
        return start == null ? null : start.plus(EDIT_WINDOW);
    }

    /** A plan the manager sent back: it was never completed, so it goes through approval again. */
    private static boolean isSentBackPlan(Activity activity) {
        return activity.isPlanned()
                && activity.getStatus() == ActivityStatus.REJECTED
                && activity.getPerformedAt() == null;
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

    private ActivityResponse toResponse(Activity a, User viewer) {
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
                .outletCode(a.getOutletCode())
                .outletName(a.getOutletName())
                .territoryId(a.getTerritoryId())
                .beatId(a.getBeatId())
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
                .description(a.getDescription())
                .products(productsFor(a, viewer))
                .photos(a.getActivityPhotos())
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
                .outletCode(a.getOutletCode())
                .outletName(a.getOutletName())
                .userName(a.getUserName())
                .activityDay(LocalDate.parse(a.getActivityDay()))
                .performedAt(a.getPerformedAt())
                .productCount(displayProductsOf(a).size())
                .photoCount(a.getActivityPhotos() == null ? 0 : a.getActivityPhotos().size())
                .withinRange(a.getWithinRange())
                .planned(a.isPlanned())
                .leadCount(a.getLeadCount())
                .salesAmount(a.getSalesAmount())
                .orderAmount(a.getOrderAmount())
                .build();
    }

    /** The person who recorded the customer sees the full number; managers see it masked. */
    private LeadResponse toLeadResponse(ActivityLead l, User viewer) {
        boolean recorder = viewer.getUsername() != null && viewer.getUsername().equals(l.getUserName());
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
