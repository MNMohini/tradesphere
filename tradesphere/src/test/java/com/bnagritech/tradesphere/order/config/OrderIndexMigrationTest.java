package com.bnagritech.tradesphere.order.config;

import com.bnagritech.tradesphere.order.model.Order;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexOperations;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderIndexMigrationTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Mock
    private IndexOperations indexOperations;

    @Test
    void ensuresADescendingOrderDateIndexOnOrders() {
        when(mongoTemplate.indexOps(Order.class)).thenReturn(indexOperations);

        new OrderIndexMigration(mongoTemplate).run(null);

        ArgumentCaptor<IndexDefinition> captor = ArgumentCaptor.forClass(IndexDefinition.class);
        verify(indexOperations).ensureIndex(captor.capture());
        Document keys = captor.getValue().getIndexKeys();
        Document options = captor.getValue().getIndexOptions();
        assertEquals(-1, keys.get("orderDate"));
        assertEquals(OrderIndexMigration.ORDER_DATE_INDEX, options.get("name"));
    }

    @Test
    void aFailedIndexCheckIsLoggedAndDoesNotStopStartup() {
        when(mongoTemplate.indexOps(Order.class)).thenReturn(indexOperations);
        when(indexOperations.ensureIndex(any(IndexDefinition.class)))
                .thenThrow(new RuntimeException("index already exists with a different name"));

        assertDoesNotThrow(() -> new OrderIndexMigration(mongoTemplate).run(null));
    }
}
