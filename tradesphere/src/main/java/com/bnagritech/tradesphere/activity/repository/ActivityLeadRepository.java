package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.activity.model.ActivityLead;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ActivityLeadRepository extends MongoRepository<ActivityLead, String> {

    /** All customers of one activity, in the order they were recorded. */
    List<ActivityLead> findByActivityIdOrderByRecordedAtAsc(String activityId);

    /** One customer by its number (LD-2627-000123). */
    Optional<ActivityLead> findByLeadNumber(String leadNumber);

    /** Mobile numbers already recorded in an activity (the same customer only once). */
    List<ActivityLead> findByActivityIdAndMobileNumberIn(String activityId, Collection<String> mobileNumbers);
}
