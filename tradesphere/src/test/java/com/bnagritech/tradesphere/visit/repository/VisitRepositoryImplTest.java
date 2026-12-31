package com.bnagritech.tradesphere.visit.repository;

import com.bnagritech.tradesphere.visit.model.Visit;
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
class VisitRepositoryImplTest {

    @Mock
    private MongoTemplate mongoTemplate;

    @Test
    void summarySearchLeavesOutTheGpsTrackAndStatusHistory() {
        when(mongoTemplate.find(any(Query.class), eq(Visit.class))).thenReturn(List.of());

        new VisitRepositoryImpl(mongoTemplate).searchSummaries(noFilter());

        Document fields = capturedQuery().getFieldsObject();
        assertEquals(0, fields.get("trackPoints"));
        assertEquals(0, fields.get("statusHistory"));
    }

    @Test
    void fullSearchStillReturnsEveryField() {
        when(mongoTemplate.find(any(Query.class), eq(Visit.class))).thenReturn(List.of());

        new VisitRepositoryImpl(mongoTemplate).search(noFilter());

        assertTrue(capturedQuery().getFieldsObject().isEmpty());
    }

    @Test
    void attendanceSearchLeavesOutTheGpsTrackAndStatusHistory() {
        when(mongoTemplate.find(any(Query.class), eq(Visit.class))).thenReturn(List.of());

        new VisitRepositoryImpl(mongoTemplate).searchAttendance(noFilter(), 0, 25);

        Document fields = capturedQuery().getFieldsObject();
        assertEquals(0, fields.get("trackPoints"));
        assertEquals(0, fields.get("statusHistory"));
    }

    private static VisitFilter noFilter() {
        return new VisitFilter(null, null, null, null, null, null, null);
    }

    private Query capturedQuery() {
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(captor.capture(), eq(Visit.class));
        return captor.getValue();
    }
}
