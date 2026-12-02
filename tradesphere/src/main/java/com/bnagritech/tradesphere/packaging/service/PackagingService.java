package com.bnagritech.tradesphere.packaging.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.packaging.dto.PackagingRequest;
import com.bnagritech.tradesphere.packaging.dto.PackagingResponse;

import java.util.List;

public interface PackagingService {

    /** Creates a packaging type. The name must be unique (ignoring case). */
    PackagingResponse createPackaging(PackagingRequest request, User actor);

    /** All packaging types, sorted by name. */
    List<PackagingResponse> getPackagings();

    PackagingResponse getPackagingById(String id);

    PackagingResponse updatePackaging(String id, PackagingRequest request, User actor);

    void deletePackaging(String id);
}
