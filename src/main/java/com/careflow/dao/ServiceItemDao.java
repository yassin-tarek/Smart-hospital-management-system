package com.careflow.dao;

import com.careflow.model.ServiceItem;

import java.sql.Connection;
import java.sql.SQLException;

public interface ServiceItemDao extends Dao<ServiceItem> {
    void delete(Connection connection, int id) throws SQLException;
}
