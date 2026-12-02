package com.bnagritech.tradesphere.brand.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.brand.dto.BrandRequest;
import com.bnagritech.tradesphere.brand.dto.BrandResponse;
import com.bnagritech.tradesphere.brand.model.Brand;
import com.bnagritech.tradesphere.brand.repository.BrandRepository;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BrandServiceImplTest {

    @Mock
    private BrandRepository brandRepository;

    private BrandServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new BrandServiceImpl(brandRepository);
        admin = User.builder().id("admin-1").userName("admin").build();
    }

    @Test
    void createStoresTheBrandAsActiveByDefault() {
        when(brandRepository.save(any(Brand.class))).thenAnswer(inv -> inv.getArgument(0));

        BrandResponse response = service.createBrand(
                BrandRequest.builder().brandId("brd-001").brandName("  Amul  ").build(), admin);

        assertEquals("BRD-001", response.getBrandId());
        assertEquals("Amul", response.getBrandName());
        assertEquals(ActiveStatus.ACTIVE, response.getStatus());
    }

    @Test
    void duplicateBrandIdIsRejected() {
        when(brandRepository.existsByBrandId("BRD-001")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createBrand(BrandRequest.builder().brandId("BRD-001").brandName("Amul").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(brandRepository, never()).save(any());
    }

    @Test
    void duplicateBrandNameIgnoringCaseIsRejected() {
        when(brandRepository.existsByBrandNameIgnoreCase("amul")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createBrand(BrandRequest.builder().brandId("BRD-002").brandName("amul").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void updateChangesNameAndStatusButNotTheBrandId() {
        Brand existing = Brand.builder().id("doc-1").brandId("BRD-001").brandName("Amul")
                .status(ActiveStatus.ACTIVE).build();
        when(brandRepository.findByBrandId("BRD-001")).thenReturn(Optional.of(existing));
        when(brandRepository.save(any(Brand.class))).thenAnswer(inv -> inv.getArgument(0));

        BrandResponse response = service.updateBrand("BRD-001",
                BrandRequest.builder().brandName("Amul Dairy").status(ActiveStatus.INACTIVE).build(), admin);

        assertEquals("Amul Dairy", response.getBrandName());
        assertEquals(ActiveStatus.INACTIVE, response.getStatus());
        assertEquals("BRD-001", response.getBrandId());
    }

    @Test
    void changingTheBrandIdIsRejected() {
        Brand existing = Brand.builder().id("doc-1").brandId("BRD-001").brandName("Amul").build();
        when(brandRepository.findByBrandId("BRD-001")).thenReturn(Optional.of(existing));

        assertThrows(ResponseStatusException.class, () ->
                service.updateBrand("BRD-001", BrandRequest.builder().brandId("BRD-999")
                        .brandName("Amul").build(), admin));
        verify(brandRepository, never()).save(any());
    }

    @Test
    void unknownBrandIsNotFound() {
        when(brandRepository.findByBrandId("NOPE")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.getBrandById("nope"));

        assertEquals(HttpStatus.NOT_FOUND, e.getStatusCode());
    }

    @Test
    void listCanFilterByStatus() {
        when(brandRepository.findByStatus(ActiveStatus.INACTIVE)).thenReturn(List.of(
                Brand.builder().brandId("BRD-003").brandName("Old").status(ActiveStatus.INACTIVE).build()));

        List<BrandResponse> brands = service.getBrands(ActiveStatus.INACTIVE);

        assertEquals(1, brands.size());
        assertEquals("BRD-003", brands.get(0).getBrandId());
    }
}
