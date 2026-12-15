package com.jobtracker.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {
    private static final String DEFAULT_URL = "jdbc:mysql://localhost:3306/job_tracker";
    private static final String DEFAULT_USER = "root";

    private DatabaseConnection() {
    }

    public static Connection getConnection() throws SQLException {
        String configuredUrl = System.getenv("DB_URL");
        String configuredUser = System.getenv("DB_USER");
        String url = environmentValueOrDefault(configuredUrl, DEFAULT_URL);
        String user = environmentValueOrDefault(configuredUser, DEFAULT_USER);
        String password = System.getenv("DB_PASSWORD");

        try {
            Class.forName("com.mysql.cj.jdbc.Driver", true,
                    DatabaseConnection.class.getClassLoader());
            return DriverManager.getConnection(url, user, password);
        } catch (ClassNotFoundException exception) {
            throw new SQLException("MySQL JDBC driver class is unavailable.", exception);
        }
    }

    private static String environmentValueOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

}
