package com.bnagritech.tradesphere.outlet.repository;

import com.bnagritech.tradesphere.outlet.model.Outlet;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutletRepositoryImplTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Test
    void summarySearchLeavesOutTheStatusHistoryAndFeedback() {
        when(mongoTemplate.find(any(Query.class), eq(Outlet.class))).thenReturn(List.of());

        new OutletRepositoryImpl(mongoTemplate).searchSummaries(filter());

        Document fields = capturedQuery().getFieldsObject();
        assertEquals(0, fields.get("statusHistory"));
        assertEquals(0, fields.get("feedbackAndStock"));
    }

    @Test
    void fullSearchStillReturnsEveryField() {
        when(mongoTemplate.find(any(Query.class), eq(Outlet.class))).thenReturn(List.of());

        new OutletRepositoryImpl(mongoTemplate).search(filter());

        assertTrue(capturedQuery().getFieldsObject().isEmpty());
    }

    @Test
    void refCheckAsksMongoForTheIdAndOutletCodeOnly() {
        when(mongoTemplate.find(any(Query.class), eq(Outlet.class))).thenReturn(List.of());

        new OutletRepositoryImpl(mongoTemplate).findIdAndOutletCodeOnly(List.of("some-id"), List.of("OUT-1"));

        Document fields = capturedQuery().getFieldsObject();
        assertEquals(1, fields.size());
        assertEquals(1, fields.get("outletCode"));
    }

    private static OutletFilter filter() {
        return new OutletFilter(null, null, null, null, null, null, null, null, null, 50);
    }

    private Query capturedQuery() {
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(captor.capture(), eq(Outlet.class));
        return captor.getValue();
    }
}
