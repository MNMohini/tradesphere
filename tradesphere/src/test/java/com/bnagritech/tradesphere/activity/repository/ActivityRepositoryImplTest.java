package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.activity.model.Activity;
import com.bnagritech.tradesphere.activity.model.ActivityLead;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.query.Query;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The search query uses the fields the documents really have, and every index points at a real field. */
class ActivityRepositoryImplTest {

    private MongoTemplate mongoTemplate;
    private ActivityRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.find(any(Query.class), eq(Activity.class))).thenReturn(List.of());
        repository = new ActivityRepositoryImpl(mongoTemplate);
    }

    @Test
    void viewerScopeMatchesLoginNameForOwnActivitiesAndIdForThoseBelow() {
        String query = queryFor(new ActivityFilter("ravi", "u1", null, null, null, null, null, null, null, null, null, 100));

        assertTrue(query.contains("$or"), query);
        assertTrue(query.contains("userName") && query.contains("ravi"), query);
        assertTrue(query.contains("userPath") && query.contains("u1"), query);
        assertFalse(query.contains("userId"), query);
    }

    @Test
    void recordedByFilterMatchesTheLoginName() {
        String query = queryFor(new ActivityFilter(null, null, "ravi", null, null, null, null, null, null, null, null, 100));

        assertTrue(query.contains("userName") && query.contains("ravi"), query);
        assertFalse(query.contains("$or"), query);
        assertFalse(query.contains("userId"), query);
    }

    @Test
    void noViewerScopeAddsNoVisibilityCondition() {
        String query = queryFor(new ActivityFilter(null, null, null, null, null, null, null, null, null, null, null, 100));

        assertFalse(query.contains("$or"), query);
        assertFalse(query.contains("userPath"), query);
    }

    @Test
    void everyIndexOfActivityAndLeadNamesOnlyFieldsThatExist() {
        assertIndexesUseRealFields(Activity.class);
        assertIndexesUseRealFields(ActivityLead.class);
    }

    private String queryFor(ActivityFilter filter) {
        repository.search(filter);
        ArgumentCaptor<Query> captor = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(captor.capture(), eq(Activity.class));
        return captor.getValue().getQueryObject().toJson();
    }

    private static void assertIndexesUseRealFields(Class<?> type) {
        Set<String> fields = new HashSet<>();
        for (Field field : type.getDeclaredFields()) {
            fields.add(field.getName());
        }
        CompoundIndexes indexes = type.getAnnotation(CompoundIndexes.class);
        assertNotNull(indexes, type.getSimpleName());

        Pattern key = Pattern.compile("'([A-Za-z0-9_.]+)'\\s*:");
        Set<String> names = new HashSet<>();
        for (CompoundIndex index : indexes.value()) {
            assertTrue(names.add(index.name()), "duplicate index name " + index.name());
            Matcher m = key.matcher(index.def());
            int keys = 0;
            while (m.find()) {
                keys++;
                String root = m.group(1).split("\\.")[0];
                assertTrue(fields.contains(root),
                        type.getSimpleName() + " index " + index.name() + " uses unknown field " + m.group(1));
            }
            assertTrue(keys > 0, type.getSimpleName() + " index " + index.name() + " has no keys");
        }
    }
}
