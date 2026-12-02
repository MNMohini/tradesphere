package com.bnagritech.tradesphere.brand.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.brand.dto.BrandRequest;
import com.bnagritech.tradesphere.brand.dto.BrandResponse;
import com.bnagritech.tradesphere.brand.model.Brand;
import com.bnagritech.tradesphere.brand.repository.BrandRepository;
import com.bnagritech.tradesphere.brand.service.BrandService;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class BrandServiceImpl implements BrandService {

    private final BrandRepository brandRepository;

    @Override
    public BrandResponse createBrand(BrandRequest request, User actor) {
        String brandId = requireCode(request.getBrandId());
        String brandName = requireName(request.getBrandName());

        if (brandRepository.existsByBrandId(brandId)) {
            throw conflict("Brand ID already exists: " + brandId);
        }
        if (brandRepository.existsByBrandNameIgnoreCase(brandName)) {
            throw conflict("Brand name already exists: " + brandName);
        }

        Instant now = Instant.now();
        Brand brand = Brand.builder()
                .brandId(brandId)
                .brandName(brandName)
                .status(request.getStatus() != null ? request.getStatus() : ActiveStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .createdBy(actor.getUsername())
                .updatedBy(actor.getUsername())
                .build();

        try {
            return toResponse(brandRepository.save(brand));
        } catch (DuplicateKeyException e) {
            // Two requests with the same brandId arrived at the same moment
            throw conflict("Brand ID already exists: " + brandId);
        }
    }

    @Override
    public List<BrandResponse> getBrands(ActiveStatus status) {
        List<Brand> brands = status == null
                ? brandRepository.findAll()
                : brandRepository.findByStatus(status);
        return brands.stream()
                .sorted(Comparator.comparing(Brand::getBrandName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public BrandResponse getBrandById(String brandId) {
        return toResponse(load(brandId));
    }

    @Override
    public BrandResponse updateBrand(String brandId, BrandRequest request, User actor) {
        Brand brand = load(brandId);

        if (request.getBrandId() != null
                && !request.getBrandId().trim().toUpperCase(Locale.ROOT).equals(brand.getBrandId())) {
            throw badRequest("brandId cannot be changed");
        }

        String name = requireName(request.getBrandName());
        if (!name.equalsIgnoreCase(brand.getBrandName())
                && brandRepository.existsByBrandNameIgnoreCaseAndIdNot(name, brand.getId())) {
            throw conflict("Brand name already exists: " + name);
        }

        brand.setBrandName(name);
        if (request.getStatus() != null) {
            brand.setStatus(request.getStatus());
        }
        brand.setUpdatedAt(Instant.now());
        brand.setUpdatedBy(actor.getUsername());

        return toResponse(brandRepository.save(brand));
    }

    @Override
    public void deleteBrand(String brandId) {
        brandRepository.delete(load(brandId));
    }

    private Brand load(String brandId) {
        return brandRepository.findByBrandId(brandId.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Brand not found: " + brandId));
    }

    private static String requireCode(String brandId) {
        if (brandId == null || brandId.isBlank()) {
            throw badRequest("brandId is required");
        }
        return brandId.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireName(String brandName) {
        if (brandName == null || brandName.isBlank()) {
            throw badRequest("brandName is required");
        }
        return brandName.trim();
    }

    private BrandResponse toResponse(Brand brand) {
        return BrandResponse.builder()
                .id(brand.getId())
                .brandId(brand.getBrandId())
                .brandName(brand.getBrandName())
                .status(brand.getStatus())
                .createdAt(brand.getCreatedAt())
                .updatedAt(brand.getUpdatedAt())
                .createdBy(brand.getCreatedBy())
                .updatedBy(brand.getUpdatedBy())
                .build();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
