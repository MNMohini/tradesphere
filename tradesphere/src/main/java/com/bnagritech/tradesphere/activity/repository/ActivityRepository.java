package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.common.enums.ActivityStatus;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ActivityRepository extends MongoRepository<Activity, String>, ActivityRepositoryCustom {

    /** Retry safety for uploads from the mobile app. */
    Optional<Activity> findByClientActivityId(String clientActivityId);

    /** Find by number, e.g. ACT-2627-000123. */
    Optional<Activity> findByActivityNumber(String activityNumber);

    /** Used by the nightly job: activities in a status whose day has passed. */
    List<Activity> findByStatusAndActivityDayLessThan(ActivityStatus status, String activityDay);

    /** Is this ImageKit photo already used by an activity? */
    @Query(value = "{ 'activityPhotos.fileId': ?0 }", exists = true)
    boolean existsByPhotoFileId(String photoFileId);
}
