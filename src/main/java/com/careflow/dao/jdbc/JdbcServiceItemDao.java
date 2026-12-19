package com.careflow.dao.jdbc;

import com.careflow.dao.ServiceItemDao;
import com.careflow.model.ServiceItem;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public class JdbcServiceItemDao extends AbstractJdbcDao<ServiceItem> implements ServiceItemDao {

    @Override
    public int insert(Connection connection, ServiceItem item) throws SQLException {
        int id = insertAndGetId(connection,
                "INSERT INTO service_item (name, price) VALUES (?, ?)",
                item.getName(), item.getPrice());
        item.setId(id);
        return id;
    }

    @Override
    public void update(Connection connection, ServiceItem item) throws SQLException {
        executeUpdate(connection,
                "UPDATE service_item SET name = ?, price = ? WHERE id = ?",
                item.getName(), item.getPrice(), item.getId());
    }

    @Override
    public Optional<ServiceItem> findById(Connection connection, int id) throws SQLException {
        return queryOne(connection, "SELECT * FROM service_item WHERE id = ?", id);
    }

    @Override
    public List<ServiceItem> findAll(Connection connection) throws SQLException {
        return queryList(connection, "SELECT * FROM service_item ORDER BY name ASC");
    }

    @Override
    public void delete(Connection connection, int id) throws SQLException {
        executeUpdate(connection, "DELETE FROM service_item WHERE id = ?", id);
    }

    @Override
    protected ServiceItem mapRow(ResultSet rs) throws SQLException {
        return new ServiceItem(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getLong("price")
        );
    }
}
