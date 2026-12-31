package com.bnagritech.tradesphere.product.repository;

import com.bnagritech.tradesphere.product.model.Product;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ProductRepository extends MongoRepository<Product, String>, ProductRepositoryCustom {

    Optional<Product> findBySkuCode(String skuCode);
    boolean existsBySkuCode(String skuCode);

    /** Every product for the product list. The price history is left out, the list never shows it. */
    @Query(value = "{}", fields = "{ 'priceHistory': 0 }")
    List<Product> findAllSummaries();
}