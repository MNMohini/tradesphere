package com.bnagritech.tradesphere.category.repository;

import com.bnagritech.tradesphere.category.model.Category;
import com.bnagritech.tradesphere.common.enums.ActiveStatus;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends MongoRepository<Category, String> {

    boolean existsByCategoryId(String categoryId);

    Optional<Category> findByCategoryId(String categoryId);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, String id);

    Optional<Category> findByNameIgnoreCase(String name);

    List<Category> findByStatus(ActiveStatus status);
}
