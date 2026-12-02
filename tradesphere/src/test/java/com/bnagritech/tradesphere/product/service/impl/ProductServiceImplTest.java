package com.bnagritech.tradesphere.product.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.brand.model.Brand;
import com.bnagritech.tradesphere.brand.repository.BrandRepository;
import com.bnagritech.tradesphere.category.model.Category;
import com.bnagritech.tradesphere.category.repository.CategoryRepository;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import com.bnagritech.tradesphere.common.enums.ProductStatus;
import com.bnagritech.tradesphere.common.enums.ProductUnit;
import com.bnagritech.tradesphere.common.enums.UserRole;
import com.bnagritech.tradesphere.packaging.model.Packaging;
import com.bnagritech.tradesphere.packaging.repository.PackagingRepository;
import com.bnagritech.tradesphere.product.dto.CreateProductRequest;
import com.bnagritech.tradesphere.product.dto.ProductResponse;
import com.bnagritech.tradesphere.product.dto.UpdateProductRequest;
import com.bnagritech.tradesphere.product.model.Product;
import com.bnagritech.tradesphere.product.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    private ProductRepository productRepository;
    @Mock
    private PackagingRepository packagingRepository;
    @Mock
    private BrandRepository brandRepository;
    @Mock
    private CategoryRepository categoryRepository;

    private ProductServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new ProductServiceImpl(productRepository, packagingRepository, brandRepository, categoryRepository);
        admin = User.builder().id("admin-1").userName("admin").role(UserRole.ADMIN).build();
    }

    // ---- create: packaging and GST ----

    @Test
    void createStoresGstAndTheMasterPackagingName() {
        stubCategory("Fertilizer", ActiveStatus.ACTIVE);
        when(packagingRepository.findByNameIgnoreCase("bottle"))
                .thenReturn(Optional.of(Packaging.builder().name("Bottle").build()));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.createProduct(
                createRequest(null, "Fertilizer", " bottle ", new BigDecimal("18")), admin);

        assertEquals("Bottle", response.getPackaging());
        assertEquals(new BigDecimal("18.00"), response.getGstPercent());
    }

    @Test
    void packagingNotInTheMasterIsRejected() {
        stubCategory("Fertilizer", ActiveStatus.ACTIVE);
        when(packagingRepository.findByNameIgnoreCase("crate")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createProduct(createRequest(null, "Fertilizer", "crate", null), admin));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(productRepository, never()).save(any());
    }

    // ---- create: brand and category must exist in MongoDB ----

    @Test
    void createStoresTheMasterBrandAndCategoryNames() {
        when(brandRepository.findByBrandNameIgnoreCase("amul"))
                .thenReturn(Optional.of(Brand.builder().brandName("Amul").status(ActiveStatus.ACTIVE).build()));
        stubCategory("fertilizer", ActiveStatus.ACTIVE, "Fertilizer");
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.createProduct(
                createRequest(" amul ", "fertilizer", null, null), admin);

        assertEquals("Amul", response.getBrand());
        assertEquals("Fertilizer", response.getCategory());
    }

    @Test
    void categoryNotInTheMasterIsRejected() {
        when(categoryRepository.findByNameIgnoreCase("Seeds")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createProduct(createRequest(null, "Seeds", null, null), admin));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertEquals(true, e.getReason().contains("Category not found"));
        verify(productRepository, never()).save(any());
    }

    @Test
    void inactiveCategoryIsRejected() {
        stubCategory("Fertilizer", ActiveStatus.INACTIVE);

        assertThrows(ResponseStatusException.class,
                () -> service.createProduct(createRequest(null, "Fertilizer", null, null), admin));
        verify(productRepository, never()).save(any());
    }

    @Test
    void brandNotInTheMasterIsRejected() {
        when(brandRepository.findByBrandNameIgnoreCase("Unknown")).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.createProduct(createRequest("Unknown", "Fertilizer", null, null), admin));

        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        assertEquals(true, e.getReason().contains("Brand not found"));
        verify(productRepository, never()).save(any());
    }

    @Test
    void inactiveBrandIsRejected() {
        when(brandRepository.findByBrandNameIgnoreCase("Old"))
                .thenReturn(Optional.of(Brand.builder().brandName("Old").status(ActiveStatus.INACTIVE).build()));

        assertThrows(ResponseStatusException.class,
                () -> service.createProduct(createRequest("Old", "Fertilizer", null, null), admin));
        verify(productRepository, never()).save(any());
    }

    @Test
    void missingBrandIsAllowedAndSkipsTheBrandMaster() {
        stubCategory("Fertilizer", ActiveStatus.ACTIVE);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.createProduct(createRequest(null, "Fertilizer", null, null), admin);

        assertNull(response.getBrand());
        verifyNoInteractions(brandRepository);
    }

    @Test
    void blankPackagingMeansNoPackagingAndSkipsTheMaster() {
        stubCategory("Fertilizer", ActiveStatus.ACTIVE);
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.createProduct(createRequest(null, "Fertilizer", "   ", null), admin);

        assertNull(response.getPackaging());
        assertNull(response.getGstPercent());
        verifyNoInteractions(packagingRepository);
    }

    // ---- update ----

    @Test
    void updateChangesGstAndPackagingWhenSent() {
        Product existing = existingProduct().packaging("Bag").build();
        when(productRepository.findById("p-1")).thenReturn(Optional.of(existing));
        when(packagingRepository.findByNameIgnoreCase("sack"))
                .thenReturn(Optional.of(Packaging.builder().name("Sack").build()));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.updateProduct("p-1", UpdateProductRequest.builder()
                .packaging("sack")
                .gstPercent(new BigDecimal("5"))
                .status(ProductStatus.ACTIVE)
                .build(), admin);

        assertEquals("Sack", response.getPackaging());
        assertEquals(new BigDecimal("5.00"), response.getGstPercent());
    }

    @Test
    void updateWithoutGstOrPackagingKeepsTheCurrentValues() {
        Product existing = existingProduct().packaging("Bag").gstPercent(new BigDecimal("18.00")).build();
        when(productRepository.findById("p-1")).thenReturn(Optional.of(existing));
        when(productRepository.save(any(Product.class))).thenAnswer(inv -> inv.getArgument(0));

        ProductResponse response = service.updateProduct("p-1", UpdateProductRequest.builder()
                .name("Urea 50 kg").status(ProductStatus.ACTIVE).build(), admin);

        assertEquals("Bag", response.getPackaging());
        assertEquals(new BigDecimal("18.00"), response.getGstPercent());
    }

    @Test
    void updateWithAnUnknownCategoryIsRejected() {
        when(productRepository.findById("p-1")).thenReturn(Optional.of(existingProduct().build()));
        when(categoryRepository.findByNameIgnoreCase("Seeds")).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> service.updateProduct("p-1",
                UpdateProductRequest.builder().category("Seeds").status(ProductStatus.ACTIVE).build(), admin));
        verify(productRepository, never()).save(any());
    }

    // ---- helpers ----

    private void stubCategory(String requested, ActiveStatus status) {
        stubCategory(requested, status, requested);
    }

    private void stubCategory(String requested, ActiveStatus status, String masterName) {
        when(categoryRepository.findByNameIgnoreCase(requested))
                .thenReturn(Optional.of(Category.builder().name(masterName).status(status).build()));
    }

    private Product.ProductBuilder existingProduct() {
        return Product.builder().id("p-1").skuCode("FERT-URE-50").name("Urea")
                .category("Fertilizer").unit(ProductUnit.BAG).mrp(new BigDecimal("300.00"))
                .sellingPrice(new BigDecimal("250.00")).status(ProductStatus.ACTIVE);
    }

    private CreateProductRequest createRequest(String brand, String category, String packaging, BigDecimal gst) {
        return CreateProductRequest.builder()
                .skuCode("FERT-URE-50")
                .name("Urea")
                .brand(brand)
                .category(category)
                .unit(ProductUnit.BAG)
                .mrp(new BigDecimal("300"))
                .sellingPrice(new BigDecimal("250"))
                .gstPercent(gst)
                .packaging(packaging)
                .build();
    }
}
