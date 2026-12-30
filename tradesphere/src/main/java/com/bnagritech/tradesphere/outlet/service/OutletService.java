package com.bnagritech.tradesphere.outlet.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.dto.BeatsResponse;
import com.bnagritech.tradesphere.outlet.dto.*;
import com.bnagritech.tradesphere.outlet.model.OutletAddress;
import com.bnagritech.tradesphere.product.dto.ProductSummaryResponse;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface OutletService {

    /** Creates an outlet. Retrying with the same clientOutletId returns the outlet already created. */
    OutletResponse createOutlet(CreateOutletRequest request, User currentUser);

    /** Changes the fields that are sent. Some fields are manager-only. */
    OutletResponse updateOutlet(String outletId, UpdateOutletRequest request, User currentUser);

    /** Approve, reject, deactivate, reactivate or resubmit. */
    OutletResponse updateOutletStatus(String outletId, UpdateOutletStatusRequest request, User currentUser);

    /** One outlet, if the caller may see it. */
    OutletResponse getOutletById(String outletId, User currentUser);

    /** One outlet found by its code (for example OUT-000123), if the caller may see it. */
    OutletResponse getOutletByCode(String outletCode, User currentUser);

    /** Outlets the caller may see, narrowed by the filters, sorted by name. */
    List<OutletSummaryResponse> searchOutlets(OutletSearchRequest request, User currentUser);

    /** ACTIVE outlets around a point, nearest first. */
    List<NearByOutletResponse> findNearbyOutlets(NearByOutletRequest request, User currentUser);

    /** ACTIVE outlets of a beat, sorted by name (used when planning visits). */
    List<OutletSummaryResponse> getOutletsByBeat(String beatId, User currentUser);

    // Delete Outlet
    void deleteOutlet(String outletCode, User currentUser);
    //get all
    List<OutletSummaryResponse> getAllOutlets();
    List<OutletAddress> searchByCity(String city);
    List<OutletAddress> searchByState(String state);

    /**
     * Sets beatId on the given outlets, so they belong to the beat. Outlets are matched by id or outlet code.
     * Called when a beat is created or its outlet list is saved.
     */
    void assignOutletsToBeat(String beatId, Collection<String> outletRefs);

    /**
     * Clears beatId on outlets removed from a beat. An outlet is only cleared while it still points at this beat,
     * so an outlet already moved to another beat is left alone.
     */
    void releaseOutletsFromBeat(String beatId, Collection<String> outletRefs);

    /**
     * Clears beatId on every outlet that points at this beat. Used when the beat is deleted, so no outlet keeps
     * a link to a beat that no longer exists.
     */
    void releaseAllOutletsOfBeat(String beatId);

    /**
     * Returns the given refs (outlet Mongo ids or outlet codes) that still belong to an outlet.
     * Used to drop refs left behind by outlets that were deleted.
     */
    Set<String> findExistingOutletRefs(Collection<String> outletRefs);

    /**
     * Outlets (given by id or outlet code) that already belong to a beat other than beatId. An outlet belongs to a
     * beat when its beatId points at that beat, or when that beat lists it. Returns outlet code -> the beat it is in.
     * Used so an outlet is never added to a second beat.
     */
    Map<String, String> findOutletsInOtherBeats(String beatId, Collection<String> outletRefs);
}
