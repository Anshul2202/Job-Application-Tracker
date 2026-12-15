package com.jobtracker.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.IdentityHashMap;
import java.util.Set;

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

        System.err.printf("JDBC configuration: DB_URL=%s, DB_USER=%s, DB_PASSWORD present and nonempty=%s.%n",
                isConfigured(configuredUrl) ? "environment" : "default",
                isConfigured(configuredUser) ? "environment" : "default",
                password != null && !password.isEmpty());

        try {
            Class.forName("com.mysql.cj.jdbc.Driver", true,
                    DatabaseConnection.class.getClassLoader());
            reportDriverAvailability();
            return DriverManager.getConnection(url, user, password);
        } catch (ClassNotFoundException exception) {
            SQLException sqlException = new SQLException("MySQL JDBC driver class is unavailable.", exception);
            Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            logExceptionChain(sqlException, visited, 0);
            throw sqlException;
        } catch (SQLException exception) {
            Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            logExceptionChain(exception, visited, 0);
            throw exception;
        }
    }

    private static String environmentValueOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static boolean isConfigured(String value) {
        return value != null && !value.isBlank();
    }

    private static void reportDriverAvailability() {
        String driverClassName = "com.mysql.cj.jdbc.Driver";
        try {
            Class.forName(driverClassName, false, DatabaseConnection.class.getClassLoader());
            System.err.println("JDBC driver class loadable=true.");
        } catch (ClassNotFoundException | LinkageError exception) {
            System.err.printf("JDBC driver class loadable=false; exception class=%s.%n",
                    exception.getClass().getName());
        }

        Enumeration<java.sql.Driver> drivers = DriverManager.getDrivers();
        boolean foundDriver = false;
        while (drivers.hasMoreElements()) {
            java.sql.Driver driver = drivers.nextElement();
            System.err.printf("DriverManager registered driver class=%s.%n", driver.getClass().getName());
            foundDriver |= driverClassName.equals(driver.getClass().getName());
        }
        System.err.printf("DriverManager has MySQL driver registered=%s.%n", foundDriver);
    }

    private static void logExceptionChain(Throwable exception, Set<Throwable> visited, int depth) {
        if (exception == null || !visited.add(exception)) {
            return;
        }

        if (exception instanceof SQLException sqlException) {
            System.err.printf("JDBC failure cause %d: class=%s, SQLState=%s, vendorCode=%d.%n",
                    depth, exception.getClass().getName(), sqlException.getSQLState(),
                    sqlException.getErrorCode());
            logExceptionChain(sqlException.getNextException(), visited, depth + 1);
        } else {
            System.err.printf("JDBC failure cause %d: class=%s.%n", depth, exception.getClass().getName());
        }
        logExceptionChain(exception.getCause(), visited, depth + 1);
    }
}
