package com.bnagritech.tradesphere.outlet.repository;

import com.bnagritech.tradesphere.common.enums.OutletStatus;
import com.bnagritech.tradesphere.outlet.model.Outlet;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

import java.util.Collection;
import java.util.List;

public interface OutletRepositoryCustom {

    /** Outlets matching the filter, sorted by name, at most filter.limit(). */
    List<Outlet> search(OutletFilter filter);

    /** Same as search, but without the status history and feedback, which summary lists never show. */
    List<Outlet> searchSummaries(OutletFilter filter);

    /**
     * The outlets matching the ids or outlet codes, with only the Mongo id and outlet code loaded.
     * Used to check which refs still belong to an outlet, without loading the outlets themselves.
     */
    List<Outlet> findIdAndOutletCodeOnly(Collection<String> ids, Collection<String> outletCodes);

    /**
     * Outlets within radiusMeters of the center, nearest first, at most limit.
     * statuses: only outlets in these statuses are returned (null or empty = any status).
     */
    List<OutletDistance> findNearby(GeoJsonPoint center, double radiusMeters, int limit,
                                    Collection<OutletStatus> statuses);


}
