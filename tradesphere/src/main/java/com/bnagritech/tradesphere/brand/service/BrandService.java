package com.bnagritech.tradesphere.brand.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.brand.dto.BrandRequest;
import com.bnagritech.tradesphere.brand.dto.BrandResponse;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;

import java.util.List;

public interface BrandService {

    /** Creates a brand. brandId and brandName must be unique. */
    BrandResponse createBrand(BrandRequest request, User actor);

    /** All brands, or only those with the given status, sorted by name. */
    List<BrandResponse> getBrands(ActiveStatus status);

    BrandResponse getBrandById(String brandId);

    /** Changes the name and/or status. The brandId cannot change. */
    BrandResponse updateBrand(String brandId, BrandRequest request, User actor);

    void deleteBrand(String brandId);
}
