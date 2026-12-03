package com.bnagritech.tradesphere.distributor.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.distributor.dto.DistributorRequest;
import com.bnagritech.tradesphere.distributor.dto.DistributorResponse;

import java.util.List;

public interface DistributorService {

    /** Creates a distributor. distributorId and distributorName must be unique. */
    DistributorResponse createDistributor(DistributorRequest request, User actor);

    /** All distributors, sorted by name. */
    List<DistributorResponse> getDistributors();

    DistributorResponse getDistributorById(String distributorId);

    /** Changes the name, address and/or outlets. The distributorId cannot change. */
    DistributorResponse updateDistributor(String distributorId, DistributorRequest request, User actor);

    void deleteDistributor(String distributorId);
}
