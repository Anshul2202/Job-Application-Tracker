package com.jobtracker.service;

import com.jobtracker.dao.ApplicationDAO;
import com.jobtracker.model.Application;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class ApplicationService {
    private static final int MAX_COMPANY_LENGTH = 150;
    private static final int MAX_ROLE_LENGTH = 150;
    private static final int MAX_JOB_URL_LENGTH = 2048;
    private static final int MAX_NOTES_BYTES = 65_535;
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
        String company = application.getCompany();
        if (company == null || company.isBlank()) {
            throw new IllegalArgumentException("Company must not be blank.");
        }
        company = company.trim();
        if (characterCount(company) > MAX_COMPANY_LENGTH) {
            throw new IllegalArgumentException("Company must be 150 characters or fewer.");
        }
        application.setCompany(company);

        String role = application.getRole();
        if (role == null || role.isBlank()) {
            throw new IllegalArgumentException("Role must not be blank.");
        }
        role = role.trim();
        if (characterCount(role) > MAX_ROLE_LENGTH) {
            throw new IllegalArgumentException("Role must be 150 characters or fewer.");
        }
        application.setRole(role);

        if (application.getApplicationDate() == null) {
            throw new IllegalArgumentException("Application date is required.");
        }
        if (!VALID_STATUSES.contains(application.getStatus())) {
            throw new IllegalArgumentException("Status must be Applied, OA, Interview, Selected, or Rejected.");
        }

        validateJobUrl(application);
        String notes = application.getNotes();
        if (notes != null && notes.getBytes(StandardCharsets.UTF_8).length > MAX_NOTES_BYTES) {
            throw new IllegalArgumentException("Notes must be 65,535 UTF-8 bytes or fewer.");
        }
    }

    private static void validateJobUrl(Application application) {
        String jobUrl = application.getJobUrl();
        if (jobUrl == null || jobUrl.isBlank()) {
            application.setJobUrl(null);
            return;
        }

        jobUrl = jobUrl.trim();
        if (characterCount(jobUrl) > MAX_JOB_URL_LENGTH) {
            throw new IllegalArgumentException("Job URL must be 2,048 characters or fewer.");
        }

        try {
            URI uri = new URI(jobUrl);
            String scheme = uri.getScheme();
            if (!uri.isAbsolute() || uri.getHost() == null
                    || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                throw new IllegalArgumentException("Job URL must be a valid HTTP or HTTPS URL.");
            }
        } catch (URISyntaxException exception) {
            throw new IllegalArgumentException("Job URL must be a valid HTTP or HTTPS URL.", exception);
        }

        application.setJobUrl(jobUrl);
    }

    private static int characterCount(String value) {
        return value.codePointCount(0, value.length());
    }

    private static void validateId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("Application ID must be greater than zero.");
        }
    }
}
