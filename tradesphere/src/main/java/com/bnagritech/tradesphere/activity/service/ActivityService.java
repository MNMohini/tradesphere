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
import com.bnagritech.tradesphere.activity.dto.StartActivityRequest;
import com.bnagritech.tradesphere.activity.dto.UpdateActivityRequest;
import com.bnagritech.tradesphere.auth.model.User;

import java.util.List;

/**
 * Shelf and promotional activity tracking. Only a PROMOTER or SALES_REPRESENTATIVE records activities.
 * The managers above them (and Admin and National Head) see and verify them.
 * An activity can be at an outlet or anywhere else (mall, park, trade fair, market, event).
 *
 * Planned flow:  plan (PLANNED) -> start at the venue (IN_PROGRESS) -> record customers, orders and sales
 *                -> complete with photos (SUBMITTED) -> VERIFIED | REJECTED
 *                PLANNED / IN_PROGRESS -> CANCELLED;  PLANNED -> MISSED (nightly, day passed)
 * Direct record: createActivity -> SUBMITTED (no plan)
 *
 * Wherever an activityId is taken, the Mongo id and the number (ACT-2627-000123) both work.
 */
public interface ActivityService {

    /** Records a finished activity straight away (no plan). Retrying with the same clientActivityId returns it. */
    ActivityResponse createActivity(CreateActivityRequest request, User currentUser);

    /** Plans an activity for a day and a place. */
    ActivityResponse planActivity(PlanActivityRequest request, User currentUser);

    /** Starts a PLANNED activity at the venue; orders and sales can be recorded from now on. */
    ActivityResponse startActivity(String activityId, StartActivityRequest request, User currentUser);

    /** Finishes an IN_PROGRESS activity with its photos and sends it to the manager. */
    ActivityResponse completeActivity(String activityId, CompleteActivityRequest request, User currentUser);

    /** Calls off a PLANNED or IN_PROGRESS activity (the owner or a manager above them). */
    ActivityResponse cancelActivity(String activityId, CancelActivityRequest request, User currentUser);

    /** Records customers met, with their orders and sales. */
    List<LeadResponse> addLeads(String activityId, AddLeadsRequest request, User currentUser);

    /** The customers, orders and sales of one activity. */
    List<LeadResponse> getLeads(String activityId, User currentUser);

    /** The owner changes an activity that is SUBMITTED or REJECTED, within 24 hours. It becomes SUBMITTED again. */
    ActivityResponse updateActivity(String activityId, UpdateActivityRequest request, User currentUser);

    /** A manager above the owner accepts or refuses a SUBMITTED activity. */
    ActivityResponse reviewActivity(String activityId, ReviewActivityRequest request, User currentUser);

    ActivityResponse getActivityById(String activityId, User currentUser);

    /** Activities the caller may see, narrowed by the filters. With no dates: the last 7 days. */
    List<ActivitySummaryResponse> searchActivities(ActivitySearchRequest request, User currentUser);

    /** Everything recorded during one visit that the caller may see. */
    List<ActivitySummaryResponse> getActivitiesByVisit(String visitId, User currentUser);

    /** Nightly job: PLANNED activities whose day has passed become MISSED. Returns how many. */
    int markMissedActivities();
}
