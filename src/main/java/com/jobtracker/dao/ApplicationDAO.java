package com.jobtracker.dao;

import com.jobtracker.model.Application;
import com.jobtracker.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class ApplicationDAO {
    private static final String SELECT_COLUMNS = "id, company, `role`, application_date, status, "
            + "job_url, notes, created_at, updated_at";

    public List<Application> findAll() throws SQLException {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM applications ORDER BY id";
        List<Application> applications = new ArrayList<>();

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                applications.add(mapRow(resultSet));
            }
        }

        return applications;
    }

    public Optional<Application> findById(int id) throws SQLException {
        String sql = "SELECT " + SELECT_COLUMNS + " FROM applications WHERE id = ?";

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return Optional.of(mapRow(resultSet));
                }
            }
        }

        return Optional.empty();
    }

    public int save(Application application) throws SQLException {
        String sql = "INSERT INTO applications "
                + "(company, `role`, application_date, status, job_url, notes) "
                + "VALUES (?, ?, ?, ?, ?, ?)";

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            setApplicationFields(statement, application);

            if (statement.executeUpdate() != 1) {
                throw new SQLException("Inserting the application did not add one row.");
            }

            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("The database did not return a generated application ID.");
                }

                int id = generatedKeys.getInt(1);
                application.setId(id);
                return id;
            }
        }
    }

    public boolean update(Application application) throws SQLException {
        if (application.getId() == null) {
            return false;
        }

        String sql = "UPDATE applications SET company = ?, `role` = ?, application_date = ?, "
                + "status = ?, job_url = ?, notes = ? WHERE id = ?";

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            setApplicationFields(statement, application);
            statement.setInt(7, application.getId());
            return statement.executeUpdate() == 1;
        }
    }

    public boolean deleteById(int id) throws SQLException {
        String sql = "DELETE FROM applications WHERE id = ?";

        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            return statement.executeUpdate() == 1;
        }
    }

    private static void setApplicationFields(PreparedStatement statement, Application application)
            throws SQLException {
        statement.setString(1, application.getCompany());
        statement.setString(2, application.getRole());

        LocalDate applicationDate = application.getApplicationDate();
        statement.setDate(3, applicationDate == null ? null : Date.valueOf(applicationDate));
        statement.setString(4, application.getStatus());
        statement.setString(5, application.getJobUrl());
        statement.setString(6, application.getNotes());
    }

    private static Application mapRow(ResultSet resultSet) throws SQLException {
        Date applicationDate = resultSet.getDate("application_date");
        Timestamp createdAt = resultSet.getTimestamp("created_at");
        Timestamp updatedAt = resultSet.getTimestamp("updated_at");

        return new Application(
                resultSet.getInt("id"),
                resultSet.getString("company"),
                resultSet.getString("role"),
                applicationDate == null ? null : applicationDate.toLocalDate(),
                resultSet.getString("status"),
                resultSet.getString("job_url"),
                resultSet.getString("notes"),
                createdAt == null ? null : createdAt.toLocalDateTime(),
                updatedAt == null ? null : updatedAt.toLocalDateTime());
    }
}
