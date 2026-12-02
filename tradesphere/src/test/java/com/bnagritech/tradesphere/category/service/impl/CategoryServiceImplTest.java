package com.bnagritech.tradesphere.category.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.category.dto.CategoryRequest;
import com.bnagritech.tradesphere.category.dto.CategoryResponse;
import com.bnagritech.tradesphere.category.model.Category;
import com.bnagritech.tradesphere.category.repository.CategoryRepository;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceImplTest {

    @Mock
    private CategoryRepository categoryRepository;

    private CategoryServiceImpl service;
    private User admin;

    @BeforeEach
    void setUp() {
        service = new CategoryServiceImpl(categoryRepository);
        admin = User.builder().id("admin-1").userName("admin").build();
    }

    @Test
    void createStoresTheCategoryAsActiveByDefault() {
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse response = service.createCategory(
                CategoryRequest.builder().categoryId("cat-fert").name("Fertilizer").build(), admin);

        assertEquals("CAT-FERT", response.getCategoryId());
        assertEquals("Fertilizer", response.getName());
        assertEquals(ActiveStatus.ACTIVE, response.getStatus());
    }

    @Test
    void duplicateCategoryIdIsRejected() {
        when(categoryRepository.existsByCategoryId("CAT-FERT")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createCategory(CategoryRequest.builder().categoryId("CAT-FERT")
                        .name("Fertilizer").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void duplicateNameIgnoringCaseIsRejected() {
        when(categoryRepository.existsByNameIgnoreCase("fertilizer")).thenReturn(true);

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () ->
                service.createCategory(CategoryRequest.builder().categoryId("CAT-2")
                        .name("fertilizer").build(), admin));

        assertEquals(HttpStatus.CONFLICT, e.getStatusCode());
    }

    @Test
    void updateChangesStatusAndKeepsTheCategoryId() {
        Category existing = Category.builder().id("doc-1").categoryId("CAT-FERT").name("Fertilizer")
                .status(ActiveStatus.ACTIVE).build();
        when(categoryRepository.findByCategoryId("CAT-FERT")).thenReturn(Optional.of(existing));
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));

        CategoryResponse response = service.updateCategory("CAT-FERT",
                CategoryRequest.builder().name("Fertilizer").status(ActiveStatus.INACTIVE).build(), admin);

        assertEquals(ActiveStatus.INACTIVE, response.getStatus());
        assertEquals("CAT-FERT", response.getCategoryId());
    }

    @Test
    void deleteRemovesAnExistingCategory() {
        Category existing = Category.builder().id("doc-1").categoryId("CAT-FERT").name("Fertilizer").build();
        when(categoryRepository.findByCategoryId("CAT-FERT")).thenReturn(Optional.of(existing));

        service.deleteCategory("CAT-FERT");

        verify(categoryRepository).delete(existing);
    }
}
