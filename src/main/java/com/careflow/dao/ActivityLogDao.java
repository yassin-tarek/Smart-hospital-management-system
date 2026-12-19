package com.careflow.dao;

import com.careflow.model.ActivityEntry;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/** Audit log DAO recording important hospital events. */
public interface ActivityLogDao extends Dao<ActivityEntry> {
    int log(Connection connection, Integer userId, String action, String details) throws SQLException;
    List<ActivityEntry> findRecent(Connection connection, int limit) throws SQLException;
}
