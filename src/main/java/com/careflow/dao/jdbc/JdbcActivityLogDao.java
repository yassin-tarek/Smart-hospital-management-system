package com.careflow.dao.jdbc;

import com.careflow.dao.ActivityLogDao;
import com.careflow.model.ActivityEntry;
import com.careflow.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class JdbcActivityLogDao extends AbstractJdbcDao<ActivityEntry> implements ActivityLogDao {

    @Override
    public int insert(Connection connection, ActivityEntry entry) throws SQLException {
        int id = log(connection, entry.getUserId(), entry.getAction(), entry.getDetails());
        entry.setId(id);
        return id;
    }

    @Override
    public int log(Connection connection, Integer userId, String action, String details)
            throws SQLException {
        return insertAndGetId(connection,
                "INSERT INTO activity_log (user_id, action, details) VALUES (?, ?, ?)",
                userId, action, details);
    }

    @Override
    public void update(Connection connection, ActivityEntry entry) throws SQLException {
        executeUpdate(connection,
                "UPDATE activity_log SET user_id = ?, action = ?, details = ? WHERE id = ?",
                entry.getUserId(), entry.getAction(), entry.getDetails(), entry.getId());
    }

    @Override
    public Optional<ActivityEntry> findById(Connection connection, int id) throws SQLException {
        return queryOne(connection, "SELECT * FROM activity_log WHERE id = ?", id);
    }

    @Override
    public List<ActivityEntry> findAll(Connection connection) throws SQLException {
        return queryList(connection, "SELECT * FROM activity_log ORDER BY id DESC");
    }

    @Override
    public List<ActivityEntry> findRecent(Connection connection, int limit) throws SQLException {
        return queryList(connection,
                "SELECT * FROM activity_log ORDER BY id DESC LIMIT ?", limit);
    }

    @Override
    protected ActivityEntry mapRow(ResultSet rs) throws SQLException {
        return new ActivityEntry(
                rs.getInt("id"),
                getNullableInt(rs, "user_id"),
                rs.getString("action"),
                rs.getString("details"),
                DateTimeUtil.parseDateTime(rs.getString("created_at"))
        );
    }
}
