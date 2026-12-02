package com.bnagritech.tradesphere.category.controller;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.category.dto.CategoryRequest;
import com.bnagritech.tradesphere.category.dto.CategoryResponse;
import com.bnagritech.tradesphere.category.service.CategoryService;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Category master data. Anyone logged in can read; only ADMIN and NATIONAL_HEAD can change it. */
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    // POST /api/categories
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<CategoryResponse> createCategory(
            @Valid @RequestBody CategoryRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.createCategory(request, currentUser));
    }

    // GET /api/categories?status=ACTIVE
    @GetMapping
    public ResponseEntity<List<CategoryResponse>> getCategories(
            @RequestParam(required = false) ActiveStatus status) {
        return ResponseEntity.ok(categoryService.getCategories(status));
    }

    // GET /api/categories/{categoryId}
    @GetMapping("/{categoryId}")
    public ResponseEntity<CategoryResponse> getCategoryById(@PathVariable String categoryId) {
        return ResponseEntity.ok(categoryService.getCategoryById(categoryId));
    }

    // PUT /api/categories/{categoryId}
    @PutMapping("/{categoryId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<CategoryResponse> updateCategory(
            @PathVariable String categoryId,
            @Valid @RequestBody CategoryRequest request,
            @AuthenticationPrincipal User currentUser) {
        return ResponseEntity.ok(categoryService.updateCategory(categoryId, request, currentUser));
    }

    // DELETE /api/categories/{categoryId}
    @DeleteMapping("/{categoryId}")
    @PreAuthorize("hasAnyRole('ADMIN','NATIONAL_HEAD')")
    public ResponseEntity<Void> deleteCategory(@PathVariable String categoryId) {
        categoryService.deleteCategory(categoryId);
        return ResponseEntity.noContent().build();
    }
}
