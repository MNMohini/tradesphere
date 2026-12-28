package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.activity.model.Activity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** The name must be the repository interface name + "Impl" so Spring Data finds it. */
@RequiredArgsConstructor
public class ActivityRepositoryImpl implements ActivityRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    @Override
    public List<Activity> search(ActivityFilter f) {
        List<Criteria> conditions = new ArrayList<>();

        // Visibility: own activities (stored by login name), activities recorded while the person was below the
        // viewer (userPath holds ids), and the viewer's current team (by login name). Both viewer values are needed,
        // so a missing one fails loudly instead of widening the result.
        if (f.viewerUserName() != null || f.viewerId() != null) {
            List<Criteria> visible = new ArrayList<>();
            visible.add(Criteria.where("userName").is(Objects.requireNonNull(f.viewerUserName(), "viewerUserName")));
            visible.add(Criteria.where("userPath").is(Objects.requireNonNull(f.viewerId(), "viewerId")));
            if (f.teamUserNames() != null && !f.teamUserNames().isEmpty()) {
                visible.add(Criteria.where("userName").in(f.teamUserNames()));
            }
            conditions.add(new Criteria().orOperator(visible));
        }
        if (f.recordedBy() != null) {
            conditions.add(Criteria.where("userName").is(f.recordedBy()));
        }
        if (f.outletCode() != null) {
            conditions.add(Criteria.where("outletCode").is(f.outletCode()));
        }
        if (f.type() != null) {
            conditions.add(Criteria.where("type").is(f.type()));
        }
        if (f.status() != null) {
            conditions.add(Criteria.where("status").is(f.status()));
        }
        if (f.venueType() != null) {
            conditions.add(Criteria.where("venueType").is(f.venueType()));
        }
        // In the territory: the activity's territory matches, or its beat belongs to the territory
        if (f.territoryIds() != null && !f.territoryIds().isEmpty()) {
            List<Criteria> inTerritory = new ArrayList<>();
            inTerritory.add(Criteria.where("territoryId").in(f.territoryIds()));
            if (f.territoryBeatIds() != null && !f.territoryBeatIds().isEmpty()) {
                inTerritory.add(Criteria.where("beatId").in(f.territoryBeatIds()));
            }
            conditions.add(new Criteria().orOperator(inTerritory));
        }
        if (f.fromDay() != null || f.toDay() != null) {
            Criteria day = Criteria.where("activityDay");
            if (f.fromDay() != null) {
                day = day.gte(f.fromDay());
            }
            if (f.toDay() != null) {
                day = day.lte(f.toDay());
            }
            conditions.add(day);
        }

        Query query = new Query();
        if (!conditions.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(conditions));
        }
        query.with(Sort.by(Sort.Direction.DESC, "performedAt")).limit(f.limit());

        return mongoTemplate.find(query, Activity.class);
    }
}
