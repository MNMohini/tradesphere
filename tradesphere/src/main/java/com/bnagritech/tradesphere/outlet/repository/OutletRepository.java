package com.bnagritech.tradesphere.outlet.repository;

import com.bnagritech.tradesphere.beat.model.Beat;
import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import com.bnagritech.tradesphere.outlet.model.OutletAddress;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OutletRepository extends MongoRepository<Outlet, String>, OutletRepositoryCustom {

    Optional<Outlet> findByOutletCode(String outletCode);

    /** Retry safety for "create outlet" from the mobile app. */
    Optional<Outlet> findByClientOutletId(String clientOutletId);

    /** ERP or distributor codes must not repeat. */
    boolean existsByExternalCode(String externalCode);
    /** Outlets in a city / state (case-insensitive). city and state are inside the embedded address. */
    List<Outlet> findByAddressCityIgnoreCase(String city);
    List<Outlet> findByAddressStateIgnoreCase(String state);
    /** Outlets of a beat, used when planning visits. */
    List<Outlet> findByBeatIdAndStatusOrderByNameAsc(String beatId, OutletStatus status);
    /** Outlets whose beatId is this beat, whether or not the beat's own outlet list names them. */
    List<Outlet> findByBeatId(String beatId);
    /** Outlets that point at some beat (used by the startup sweep for beats that were deleted). */
    List<Outlet> findByBeatIdNotNull();
    /** A beat's outlet list holds Mongo ids or outlet codes, so both are matched. */
    List<Outlet> findByIdInOrOutletCodeIn(Collection<String> ids, Collection<String> outletCodes);

    /** Every outlet for summary lists. The status history and feedback are left out (lists never show them). */
    @Query(value = "{}", fields = "{ 'statusHistory': 0, 'feedbackAndStock': 0 }")
    List<Outlet> findAllSummaries();

    /** A beat's outlets with the given status, by name, for summary lists. Same rows as findByBeatIdAndStatusOrderByNameAsc. */
    @Query(value = "{ 'beatId': ?0, 'status': ?1 }", fields = "{ 'statusHistory': 0, 'feedbackAndStock': 0 }",
            sort = "{ 'name': 1 }")
    List<Outlet> findSummariesByBeatIdAndStatus(String beatId, OutletStatus status);
}
