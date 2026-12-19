package com.careflow.dao;

import com.careflow.database.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** All SQL for the app_setting table (key and value pairs). */
public class SettingDao {

    // 1. Read one setting
    public Optional<String> get(String key) throws SQLException {

        String sql = "SELECT setting_value FROM app_setting WHERE setting_key = ?";

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, key);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(resultSet.getString(1));
                }
            }
        }
        return Optional.empty();
    }

    // 2. Create or change one setting
    public void put(String key, String value) throws SQLException {

        String sql = "INSERT OR REPLACE INTO app_setting"
                + "(setting_key, setting_value) VALUES (?, ?)";

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {

            statement.setString(1, key);
            statement.setString(2, value);
            statement.executeUpdate();
        }
    }
}
