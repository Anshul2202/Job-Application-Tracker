package com.jobtracker.util;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import com.mysql.cj.jdbc.AbandonedConnectionCleanupThread;

public final class DatabaseConnectionDiagnostics {
    private DatabaseConnectionDiagnostics() {
    }

    public static void main(String[] args) {
        try (Connection connection = DatabaseConnection.getConnection()) {
            System.out.println("SUCCESS: JDBC connection established.");
        } catch (SQLException exception) {
            System.err.println("JDBC connection failed. Diagnostic details follow; messages are omitted.");
            printExceptionChain(exception);
        } finally {
            AbandonedConnectionCleanupThread.checkedShutdown();
        }
    }

    private static void printExceptionChain(Throwable exception) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable current = exception;
        int level = 0;

        while (current != null && visited.add(current)) {
            StringBuilder details = new StringBuilder()
                    .append("Cause ").append(level)
                    .append(": class=").append(current.getClass().getName());
            if (current instanceof SQLException sqlException) {
                details.append(", SQLState=").append(sqlException.getSQLState())
                        .append(", vendorCode=").append(sqlException.getErrorCode());
            }
            System.err.println(details);

            if (current instanceof SQLException sqlException
                    && sqlException.getNextException() != null
                    && !visited.contains(sqlException.getNextException())) {
                current = sqlException.getNextException();
            } else {
                current = current.getCause();
            }
            level++;
        }
    }
}
