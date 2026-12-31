package com.bnagritech.tradesphere.order.config;

import com.bnagritech.tradesphere.order.model.Order;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.stereotype.Component;

/**
 * Team order lists and their totals filter and sort by orderDate, and none of the existing
 * order indexes starts with it. This makes sure a descending orderDate index exists. ensureIndex
 * does nothing when the index is already there. A failure is logged and does not stop startup.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderIndexMigration implements ApplicationRunner {

    static final String ORDER_DATE_INDEX = "order_date_desc";

    private final MongoTemplate mongoTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            mongoTemplate.indexOps(Order.class).ensureIndex(
                    new Index().on("orderDate", Sort.Direction.DESC).named(ORDER_DATE_INDEX));
        } catch (RuntimeException ex) {
            log.warn("Could not ensure index {} on orders: {}", ORDER_DATE_INDEX, ex.getMessage());
        }
    }
}
