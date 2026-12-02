package com.bnagritech.tradesphere.category.service.impl;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.category.dto.CategoryRequest;
import com.bnagritech.tradesphere.category.dto.CategoryResponse;
import com.bnagritech.tradesphere.category.model.Category;
import com.bnagritech.tradesphere.category.repository.CategoryRepository;
import com.bnagritech.tradesphere.category.service.CategoryService;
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
public class CategoryServiceImpl implements CategoryService {

    private final CategoryRepository categoryRepository;

    @Override
    public CategoryResponse createCategory(CategoryRequest request, User actor) {
        String categoryId = requireCode(request.getCategoryId());
        String name = requireName(request.getName());

        if (categoryRepository.existsByCategoryId(categoryId)) {
            throw conflict("Category ID already exists: " + categoryId);
        }
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw conflict("Category name already exists: " + name);
        }

        Instant now = Instant.now();
        Category category = Category.builder()
                .categoryId(categoryId)
                .name(name)
                .status(request.getStatus() != null ? request.getStatus() : ActiveStatus.ACTIVE)
                .createdAt(now)
                .updatedAt(now)
                .createdBy(actor.getUsername())
                .updatedBy(actor.getUsername())
                .build();

        try {
            return toResponse(categoryRepository.save(category));
        } catch (DuplicateKeyException e) {
            // Two requests with the same categoryId arrived at the same moment
            throw conflict("Category ID already exists: " + categoryId);
        }
    }

    @Override
    public List<CategoryResponse> getCategories(ActiveStatus status) {
        List<Category> categories = status == null
                ? categoryRepository.findAll()
                : categoryRepository.findByStatus(status);
        return categories.stream()
                .sorted(Comparator.comparing(Category::getName, String.CASE_INSENSITIVE_ORDER))
                .map(this::toResponse)
                .toList();
    }

    @Override
    public CategoryResponse getCategoryById(String categoryId) {
        return toResponse(load(categoryId));
    }

    @Override
    public CategoryResponse updateCategory(String categoryId, CategoryRequest request, User actor) {
        Category category = load(categoryId);

        if (request.getCategoryId() != null
                && !request.getCategoryId().trim().toUpperCase(Locale.ROOT).equals(category.getCategoryId())) {
            throw badRequest("categoryId cannot be changed");
        }

        String name = requireName(request.getName());
        if (!name.equalsIgnoreCase(category.getName())
                && categoryRepository.existsByNameIgnoreCaseAndIdNot(name, category.getId())) {
            throw conflict("Category name already exists: " + name);
        }

        category.setName(name);
        if (request.getStatus() != null) {
            category.setStatus(request.getStatus());
        }
        category.setUpdatedAt(Instant.now());
        category.setUpdatedBy(actor.getUsername());

        return toResponse(categoryRepository.save(category));
    }

    @Override
    public void deleteCategory(String categoryId) {
        categoryRepository.delete(load(categoryId));
    }

    private Category load(String categoryId) {
        return categoryRepository.findByCategoryId(categoryId.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Category not found: " + categoryId));
    }

    private static String requireCode(String categoryId) {
        if (categoryId == null || categoryId.isBlank()) {
            throw badRequest("categoryId is required");
        }
        return categoryId.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw badRequest("name is required");
        }
        return name.trim();
    }

    private CategoryResponse toResponse(Category category) {
        return CategoryResponse.builder()
                .id(category.getId())
                .categoryId(category.getCategoryId())
                .name(category.getName())
                .status(category.getStatus())
                .createdAt(category.getCreatedAt())
                .updatedAt(category.getUpdatedAt())
                .createdBy(category.getCreatedBy())
                .updatedBy(category.getUpdatedBy())
                .build();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
