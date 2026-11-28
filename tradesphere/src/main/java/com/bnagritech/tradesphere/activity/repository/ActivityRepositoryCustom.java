package com.bnagritech.tradesphere.activity.repository;

import com.bnagritech.tradesphere.activity.model.Activity;

import java.util.List;

public interface ActivityRepositoryCustom {

    /** Activities matching the filter, newest first, at most filter.limit(). */
    List<Activity> search(ActivityFilter filter);
}
