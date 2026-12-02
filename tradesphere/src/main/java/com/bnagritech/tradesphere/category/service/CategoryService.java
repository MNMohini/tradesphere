package com.bnagritech.tradesphere.category.service;

import com.bnagritech.tradesphere.auth.model.User;
import com.bnagritech.tradesphere.category.dto.CategoryRequest;
import com.bnagritech.tradesphere.category.dto.CategoryResponse;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;

import java.util.List;

public interface CategoryService {

    /** Creates a category. categoryId and name must be unique. */
    CategoryResponse createCategory(CategoryRequest request, User actor);

    /** All categories, or only those with the given status, sorted by name. */
    List<CategoryResponse> getCategories(ActiveStatus status);

    CategoryResponse getCategoryById(String categoryId);

    /** Changes the name and/or status. The categoryId cannot change. */
    CategoryResponse updateCategory(String categoryId, CategoryRequest request, User actor);

    void deleteCategory(String categoryId);
}
