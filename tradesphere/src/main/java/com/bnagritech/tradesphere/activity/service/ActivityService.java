package com.bnagritech.tradesphere.activity.service;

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
import com.bnagritech.tradesphere.auth.model.User;

import java.util.List;

/**
 * Shelf and promotional activity tracking. Only a PROMOTER or SALES_REPRESENTATIVE records activities.
 * The managers above them (and Admin and National Head) see and verify them.
 * An activity can be at an outlet or anywhere else (mall, park, trade fair, market, event).
 *
 * Planned flow:  plan (PENDING_APPROVAL) -> manager approves (PLANNED) -> start at the venue (IN_PROGRESS)
 *                -> record customers, orders and sales -> complete with photos (SUBMITTED) -> VERIFIED | REJECTED
 *                Manager sends a plan back: PENDING_APPROVAL -> REJECTED; the person corrects it and it is approved again
 *                PENDING_APPROVAL / PLANNED / IN_PROGRESS -> CANCELLED;
 *                PENDING_APPROVAL / PLANNED -> MISSED (nightly, day passed)
 * Direct record: createActivity -> SUBMITTED (no plan)
 *
 * Wherever an activityId is taken, the Mongo id and the number (ACT-2627-000123) both work.
 */
public interface ActivityService {

    /** Records a finished activity straight away (no plan). Retrying with the same clientActivityId returns it. */
    ActivityResponse createActivity(CreateActivityRequest request, User currentUser);

    /** Plans an activity for a day and a place. It waits for a manager's approval before it can be started. */
    ActivityResponse planActivity(PlanActivityRequest request, User currentUser);

    /** Starts a PLANNED activity at the venue; orders and sales can be recorded from now on. */
    ActivityResponse startActivity(String activityNumber, StartActivityRequest request, User currentUser);

    /** Finishes an IN_PROGRESS activity with its photos and sends it to the manager. */
    ActivityResponse completeActivity(String activityNumber, CompleteActivityRequest request, User currentUser);

    /** Calls off a PLANNED or IN_PROGRESS activity (the owner or a manager above them). */
    ActivityResponse cancelActivity(String activityNumber, CancelActivityRequest request, User currentUser);

    /**
     * Records customers met. INTERESTED, NOT_INTERESTED and FOLLOW_UP are saved as leads.
     * SOLD, ORDER_PLACED and DELIVERED are saved as the activity's products (one line per product), not as leads.
     */
    List<LeadResponse> addLeads(String activityNumber, AddLeadsRequest request, User currentUser);

    /** The customers, orders and sales of one activity. */
    List<LeadResponse> getLeads(String activityNumber, User currentUser);

    /**
     * The promoter or sales rep who recorded the customer changes its order outcome once the order is known,
     * e.g. ORDER_PLACED -> DELIVERED. Works for a lead (by its Mongo id or its number, LD-2627-000123) and for a
     * sale or order kept in the activity's products (by its number).
     */
    LeadResponse updateLeadOutcome(String activityNumber, String leadId, UpdateLeadOutcomeRequest request, User currentUser);

    /**
     * The promoter or sales rep who recorded a sale or order changes the outcome of one product of it,
     * e.g. ORDER_PLACED -> DELIVERED. The other products of the same customer keep their outcome.
     */
    ActivityResponse updateProductOutcome(String activityNumber, UpdateProductOutcomeRequest request, User currentUser);

    /**
     * The owner changes an activity that is SUBMITTED or REJECTED, within 48 hours of recording it (or of being sent back).
     * It becomes SUBMITTED again. A sent-back plan becomes PENDING_APPROVAL again instead, while its day has not passed.
     */
    ActivityResponse updateActivity(String activityNumber, UpdateActivityRequest request, User currentUser);

    /** A manager above the owner accepts or refuses a SUBMITTED activity. */
    ActivityResponse reviewActivity(String activityNumber, ReviewActivityRequest request, User currentUser);

    /** A manager above the owner approves a plan waiting for approval (PLANNED), or sends it back (REJECTED). */
    ActivityResponse approvePlan(String activityNumber, ReviewPlanRequest request, User currentUser);

    ActivityResponse getActivityById(String activityNumber, User currentUser);

    /**
     * The plans waiting for approval that the caller can approve: the people below them, for today and the
     * days ahead that can be planned. Empty for promoters and sales reps, who plan but approve nothing.
     */
    List<ActivitySummaryResponse> listPlanApprovals(User currentUser);

    /** Activities the caller may see, narrowed by the filters. With no dates: the last 7 days. */
    List<ActivitySummaryResponse> searchActivities(ActivitySearchRequest request, User currentUser);

    /** Nightly job: PLANNED activities whose day has passed become MISSED. Returns how many. */
    int markMissedActivities();
}
