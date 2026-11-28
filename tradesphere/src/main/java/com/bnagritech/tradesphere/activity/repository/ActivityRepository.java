package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ActivityRepository extends MongoRepository<Activity, String>, ActivityRepositoryCustom {

    /** Retry safety for uploads from the mobile app. */
    Optional<Activity> findByClientActivityId(String clientActivityId);

    /** Everything recorded during one visit, in the order it was done. */
    List<Activity> findByVisitIdOrderByPerformedAtAsc(String visitId);

    /** Find by number, e.g. ACT-2627-000123. */
    Optional<Activity> findByActivityNumber(String activityNumber);

    /** Used by the nightly job: activities in a status whose day has passed. */
    List<Activity> findByStatusAndActivityDayLessThan(ActivityStatus status, String activityDay);

    /** Is this ImageKit photo already used by an activity? */
    boolean existsByBeforePhotosFileIdOrAfterPhotosFileId(String beforeFileId, String afterFileId);
}
