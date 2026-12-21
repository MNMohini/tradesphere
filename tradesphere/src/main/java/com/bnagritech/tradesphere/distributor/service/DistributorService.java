package com.bnagritech.tradesphere.distributor.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.beat.dto.BeatsResponse;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.dto.DistributorResponse;
import com.bnagritech.tradesphere.distributor.model.Distributor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DistributorService {

    /** Creates a distributor. distributorId and distributorName must be unique. */
    DistributorResponse createDistributor(DistributorRequest request, User actor);

    // OUTLET RULE: an outlet can be served by only one distributor. Throws 409 if any of these outlets is already
    // served by a different distributor. Pass the distributor's own id when updating it, so its current outlets
    // are not reported as conflicts; pass null when creating.
    void requireOutletsAvailable(String distributorId, Collection<String> outletCodes);

    /** All distributors, sorted by name. */
    List<DistributorResponse> getDistributors();

    DistributorResponse getDistributorById(String distributorId);
    List<DistributorResponse> searchByCity(String city);
    List<DistributorResponse> searchByState(String state);
    /** Changes the name, address and/or outlets. The distributorId cannot change. */
    DistributorResponse updateDistributor(String distributorId, DistributorRequest request, User actor);

    void deleteDistributor(String distributorId);
}
