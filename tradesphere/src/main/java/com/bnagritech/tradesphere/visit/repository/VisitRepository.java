package com.bnagritech.tradesphere.visit.repository;

import com.bnagritech.tradesphere.common.enums.VisitStatus;
import com.bnagritech.tradesphere.visit.model.Visit;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VisitRepository extends MongoRepository<Visit, String>, VisitRepositoryCustom {

    /** Find by the tracking number, e.g. VI000000001. */
    Optional<Visit> findByVisitId(String visitId);

    /** Retry safety for a walk-in check-in from the mobile app. */
    Optional<Visit> findByClientVisitId(String clientVisitId);

    /** The visit a user is on right now (a user may have only one). */
    Optional<Visit> findFirstByUserIdAndStatus(String userId, VisitStatus status);

    /** A user's visits on one day in the given statuses. */
    List<Visit> findByUserIdAndVisitDayAndStatusIn(String userId, String visitDay, Collection<VisitStatus> statuses);

    /** Visits whose outlet list holds any of these refs (outlet Mongo ids or outlet codes). */
    List<Visit> findByOutletCodesIn(Collection<String> outletRefs);

    /** Visits in any of the given statuses (used by the startup sweep for open visits). */
    List<Visit> findByStatusIn(Collection<VisitStatus> statuses);

    /** Visits for a beat on one day, across all assigned users. */
    List<Visit> findByBeatIdAndVisitDayAndStatusIn(
            String beatId, String visitDay, Collection<VisitStatus> statuses);

    /** A user's visits for one day, in the order they were created. */
    List<Visit> findByUserIdAndVisitDayOrderByCreatedAtAsc(String userId, String visitDay);

    /** Same rows as findByUserIdAndVisitDayOrderByCreatedAtAsc, without the GPS track and status history. */
    @Query(value = "{ 'userId': ?0, 'visitDay': ?1 }", fields = "{ 'trackPoints': 0, 'statusHistory': 0 }",
            sort = "{ 'createdAt': 1 }")
    List<Visit> findSummariesByUserIdAndVisitDay(String userId, String visitDay);

    /** Used by the nightly job: visits in a status whose day has passed. */
    List<Visit> findByStatusAndVisitDayLessThan(VisitStatus status, String visitDay);

    /** A photo may be used for one outlet check-in only. */
    boolean existsByOutletVisitsPictureWithOutletFileId(String fileId);
}
