package com.bnagritech.tradesphere.beat.repository;

import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.common.enums.ApprovalStatus;
import com.bnagritech.tradesphere.common.enums.BeatDay;
import com.bnagritech.tradesphere.common.enums.BeatStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BeatRepository extends MongoRepository<Beat, String> {
    // DUPLICATE VALIDATION
    boolean existsByTerritoryIdAndBeatId(String territoryId, String beatId);
    // Unique beat code validation
    boolean existsByBeatId(String beatId);
    // Get single active beat
    Optional<Beat> findByBeatId(String beatId);
    List<Beat> findByAssignedUserId(String assignedUserId);
    List<Beat> findByAssignedUserIdsContaining(String assignedUserId);
    List<Beat> findByUserNameIgnoreCase(String userName);
    // TERRITORY BASED OPERATIONS
    List<Beat> findByTerritoryId(String territoryId);
    List<Beat> findByTerritoryIdIn(Collection<String> territoryIds);
    // Beats whose outlet list holds any of these refs (outlet Mongo ids or outlet codes)
    List<Beat> findByOutletCodesIn(Collection<String> outletRefs);
    // Which of these beat codes still exist (used to ignore an outlet's beatId left over from a deleted beat)
    List<Beat> findByBeatIdIn(Collection<String> beatIds);
    // LOCATION SEARCH
    List<Beat> findBeatByCityIgnoreCase(String city);
    List<Beat> findBeatByStateIgnoreCase(String state);
    // FILTERS FOR DASHBOARD
    List<Beat> findByBeatStatus(BeatStatus beatStatus);

}
