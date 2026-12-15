package com.jobtracker.service;

import com.jobtracker.dao.ApplicationDAO;
import com.jobtracker.model.Application;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class ApplicationService {
    private static final Set<String> VALID_STATUSES = Set.of(
            "Applied", "OA", "Interview", "Selected", "Rejected");

    private final ApplicationDAO applicationDAO = new ApplicationDAO();

    public List<Application> getAllApplications() throws SQLException {
        return applicationDAO.findAll();
    }

    public Optional<Application> getApplicationById(int id) throws SQLException {
        validateId(id);
        return applicationDAO.findById(id);
    }

    public Application createApplication(Application application) throws SQLException {
        validateApplication(application);
        applicationDAO.save(application);
        return application;
    }

    public boolean updateApplication(int id, Application application) throws SQLException {
        validateId(id);
        validateApplication(application);
        application.setId(id);
        return applicationDAO.update(application);
    }

    public boolean deleteApplication(int id) throws SQLException {
        validateId(id);
        return applicationDAO.deleteById(id);
    }

    private static void validateApplication(Application application) {
        if (application == null) {
            throw new IllegalArgumentException("Application must not be null.");
        }
        if (application.getCompany() == null || application.getCompany().isBlank()) {
            throw new IllegalArgumentException("Company must not be blank.");
        }
        if (application.getRole() == null || application.getRole().isBlank()) {
            throw new IllegalArgumentException("Role must not be blank.");
        }
        if (application.getApplicationDate() == null) {
            throw new IllegalArgumentException("Application date is required.");
        }
        if (!VALID_STATUSES.contains(application.getStatus())) {
            throw new IllegalArgumentException("Status must be Applied, OA, Interview, Selected, or Rejected.");
        }
    }

    private static void validateId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("Application ID must be greater than zero.");
        }
    }
}
