package com.bnagritech.tradesphere.auth.repository;

import com.bnagritech.tradesphere.auth.model.User;

import java.util.List;

public interface UserRepositoryCustom {

    /** Users matching the filter, sorted by full name, at most filter.limit(). */
    List<User> search(UserFilter filter);

    /** Copies a manager's full name onto everyone who reports to them. Returns how many users changed. */
    long updateManagerFullName(String managerUsername, String managerFullName);
}
