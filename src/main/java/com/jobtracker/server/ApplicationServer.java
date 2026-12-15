package com.jobtracker.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import com.jobtracker.model.Application;
import com.jobtracker.service.ApplicationService;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class ApplicationServer {
    private static final int DEFAULT_PORT = 8080;
    private static final int MAX_REQUEST_BODY_BYTES = 64 * 1024;
    private static final String JSON_CONTENT_TYPE = "application/json; charset=UTF-8";
    private static final String APPLICATIONS_PATH = "/api/applications";
    private static final String APPLICATION_ID_PATH = APPLICATIONS_PATH + "/";
    private static final String ALLOWED_ORIGIN = "http://127.0.0.1:5500";
    private static final String ALLOWED_METHODS = "GET, POST, PUT, DELETE, OPTIONS";
    private static final Set<String> CORS_METHODS = Set.of("GET", "POST", "PUT", "DELETE");
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(LocalDate.class, localDateAdapter())
            .registerTypeAdapter(LocalDateTime.class, localDateTimeAdapter())
            .create();

    private final ApplicationService applicationService = new ApplicationService();

    public static void main(String[] args) throws IOException {
        int port = configuredPort();
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        server.createContext("/", new ApplicationServer()::handleRequest);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));

        server.start();
        System.out.println("Job Application Tracker server is listening on 0.0.0.0:" + port);
    }

    private static int configuredPort() {
        String configuredPort = System.getenv("PORT");
        if (configuredPort == null || configuredPort.isBlank()) {
            return DEFAULT_PORT;
        }

        try {
            int port = Integer.parseInt(configuredPort);
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("PORT must be between 1 and 65535.");
            }
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("PORT must be a valid integer.", exception);
        }
    }

    private void handleRequest(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);

        HttpResponse response;
        try {
            response = routeRequest(exchange);
        } catch (RequestBodyTooLargeException exception) {
            response = errorResponse(413, "Request body exceeds the 64 KiB limit.");
        } catch (IllegalArgumentException exception) {
            response = errorResponse(400, exception.getMessage());
        } catch (IOException exception) {
            response = errorResponse(400, "Could not read the JSON request body.");
        } catch (SQLException exception) {
            System.err.printf("Database request failed (SQLState=%s, vendor error code=%d).%n",
                    exception.getSQLState(), exception.getErrorCode());
            response = errorResponse(500, "Internal server error.");
        } catch (RuntimeException exception) {
            response = errorResponse(500, "Internal server error.");
        }

        try {
            sendResponse(exchange, response);
        } finally {
            exchange.close();
        }
    }

    private HttpResponse routeRequest(HttpExchange exchange) throws IOException, SQLException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        if ("OPTIONS".equals(method)) {
            return handlePreflight(exchange);
        }

        if (APPLICATIONS_PATH.equals(path)) {
            return handleApplicationsCollection(exchange, method);
        }

        if (path.startsWith(APPLICATION_ID_PATH)) {
            String idSegment = path.substring(APPLICATION_ID_PATH.length());
            if (idSegment.contains("/")) {
                return errorResponse(404, "Endpoint not found.");
            }
            return handleApplication(exchange, method, parseId(idSegment));
        }

        if ("/".equals(path) || path.startsWith("/css/") || path.startsWith("/js/")) {
            return serveStaticResource(exchange, "GET, HEAD");
        }

        return errorResponse(404, "Endpoint not found.");
    }

    private static HttpResponse serveStaticResource(HttpExchange exchange, String allowedMethods) {
        String method = exchange.getRequestMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            return methodNotAllowed(exchange, allowedMethods + ", OPTIONS");
        }

        String requestPath = exchange.getRequestURI().getPath();
        String resourcePath;
        String contentType;
        if ("/".equals(requestPath)) {
            resourcePath = "/web/index.html";
            contentType = "text/html; charset=UTF-8";
        } else {
            if (requestPath.indexOf('\\') >= 0 || requestPath.indexOf('\0') >= 0) {
                return errorResponse(404, "Resource not found.");
            }

            String[] segments = requestPath.substring(1).split("/", -1);
            for (String segment : segments) {
                if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                    return errorResponse(404, "Resource not found.");
                }
            }

            if (requestPath.startsWith("/css/") && requestPath.endsWith(".css")) {
                resourcePath = "/web" + requestPath;
                contentType = "text/css; charset=UTF-8";
            } else if (requestPath.startsWith("/js/") && requestPath.endsWith(".js")) {
                resourcePath = "/web" + requestPath;
                contentType = "text/javascript; charset=UTF-8";
            } else {
                return errorResponse(404, "Resource not found.");
            }
        }

        try (InputStream resource = ApplicationServer.class.getResourceAsStream(resourcePath)) {
            if (resource == null) {
                return errorResponse(404, "Resource not found.");
            }
            return new HttpResponse(200, resource.readAllBytes(), contentType);
        } catch (IOException exception) {
            return errorResponse(500, "Internal server error.");
        }
    }

    private HttpResponse handleApplicationsCollection(HttpExchange exchange, String method)
            throws IOException, SQLException {
        return switch (method) {
            case "GET" -> jsonResponse(200, applicationService.getAllApplications());
            case "POST" -> createApplication(exchange);
            default -> methodNotAllowed(exchange, "GET, POST, OPTIONS");
        };
    }

    private HttpResponse handleApplication(HttpExchange exchange, String method, int id)
            throws IOException, SQLException {
        return switch (method) {
            case "GET" -> applicationService.getApplicationById(id)
                    .map(application -> jsonResponse(200, application))
                    .orElseGet(() -> errorResponse(404, "Application not found."));
            case "PUT" -> updateApplication(exchange, id);
            case "DELETE" -> deleteApplication(id);
            default -> methodNotAllowed(exchange, "GET, PUT, DELETE, OPTIONS");
        };
    }

    private HttpResponse createApplication(HttpExchange exchange) throws IOException, SQLException {
        Application created = applicationService.createApplication(readApplication(exchange));
        return jsonResponse(201, created);
    }

    private HttpResponse updateApplication(HttpExchange exchange, int id) throws IOException, SQLException {
        Application application = readApplication(exchange);
        applicationService.updateApplication(id, application);
        // Reloading distinguishes a missing ID from a valid update that changes no values.
        return applicationService.getApplicationById(id)
                .map(savedApplication -> jsonResponse(200, savedApplication))
                .orElseGet(() -> errorResponse(404, "Application not found."));
    }

    private HttpResponse deleteApplication(int id) throws SQLException {
        if (!applicationService.deleteApplication(id)) {
            return errorResponse(404, "Application not found.");
        }
        return jsonResponse(200, Map.of("message", "Application deleted successfully."));
    }

    private static Application readApplication(HttpExchange exchange) throws IOException {
        byte[] requestBody = readRequestBody(exchange);
        try (InputStreamReader reader = new InputStreamReader(
                new ByteArrayInputStream(requestBody), StandardCharsets.UTF_8)) {
            Application application = GSON.fromJson(reader, Application.class);
            if (application == null) {
                throw new IllegalArgumentException("Request body must contain an application JSON object.");
            }
            return application;
        } catch (JsonParseException exception) {
            throw new IllegalArgumentException("Malformed application JSON.", exception);
        }
    }

    private static byte[] readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream requestBody = exchange.getRequestBody()) {
            String contentLength = exchange.getRequestHeaders().getFirst("Content-Length");
            if (contentLength != null) {
                if (!contentLength.matches("[0-9]+")) {
                    throw new IllegalArgumentException("Content-Length must be a valid integer.");
                }
                long declaredLength;
                try {
                    declaredLength = Long.parseLong(contentLength);
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException("Content-Length must be a valid integer.", exception);
                }
                if (declaredLength > MAX_REQUEST_BODY_BYTES) {
                    throw new RequestBodyTooLargeException();
                }
            }

            byte[] body = requestBody.readNBytes(MAX_REQUEST_BODY_BYTES + 1);
            if (body.length > MAX_REQUEST_BODY_BYTES) {
                throw new RequestBodyTooLargeException();
            }
            return body;
        }
    }

    private static int parseId(String idSegment) {
        if (!idSegment.matches("[0-9]+")) {
            throw new IllegalArgumentException("Application ID must be a positive integer.");
        }

        try {
            int id = Integer.parseInt(idSegment);
            if (id <= 0) {
                throw new IllegalArgumentException("Application ID must be a positive integer.");
            }
            return id;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Application ID is outside the supported range.", exception);
        }
    }

    private static HttpResponse handlePreflight(HttpExchange exchange) {
        if (!ALLOWED_ORIGIN.equals(exchange.getRequestHeaders().getFirst("Origin"))) {
            return errorResponse(403, "CORS origin is not allowed.");
        }

        String requestedMethod = exchange.getRequestHeaders().getFirst("Access-Control-Request-Method");
        if (requestedMethod != null && !CORS_METHODS.contains(requestedMethod)) {
            return errorResponse(405, "CORS method is not allowed.");
        }

        String requestedHeaders = exchange.getRequestHeaders().getFirst("Access-Control-Request-Headers");
        if (requestedHeaders != null) {
            for (String header : requestedHeaders.split(",")) {
                if (!"content-type".equals(header.trim().toLowerCase(Locale.ROOT))) {
                    return errorResponse(403, "CORS request header is not allowed.");
                }
            }
        }

        Headers headers = exchange.getResponseHeaders();
        headers.set("Access-Control-Allow-Methods", ALLOWED_METHODS);
        headers.set("Access-Control-Allow-Headers", "Content-Type");
        return new HttpResponse(204, new byte[0], null);
    }

    private static void addCorsHeaders(HttpExchange exchange) {
        if (ALLOWED_ORIGIN.equals(exchange.getRequestHeaders().getFirst("Origin"))) {
            exchange.getResponseHeaders().set("Access-Control-Allow-Origin", ALLOWED_ORIGIN);
            exchange.getResponseHeaders().set("Vary", "Origin");
        }
    }

    private static HttpResponse methodNotAllowed(HttpExchange exchange, String allowedMethods) {
        exchange.getResponseHeaders().set("Allow", allowedMethods);
        return errorResponse(405, "HTTP method is not allowed for this endpoint.");
    }

    private static HttpResponse errorResponse(int statusCode, String message) {
        String safeMessage = message == null ? "Request failed." : message;
        return jsonResponse(statusCode, Map.of("error", safeMessage));
    }

    private static HttpResponse jsonResponse(int statusCode, Object body) {
        byte[] responseBody = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        return new HttpResponse(statusCode, responseBody, JSON_CONTENT_TYPE);
    }

    private static void sendResponse(HttpExchange exchange, HttpResponse response) throws IOException {
        if (response.contentType() != null) {
            exchange.getResponseHeaders().set("Content-Type", response.contentType());
        }

        if (response.statusCode() == 204) {
            exchange.sendResponseHeaders(response.statusCode(), -1);
            return;
        }

        if ("HEAD".equals(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(response.statusCode(), -1);
            return;
        }

        exchange.sendResponseHeaders(response.statusCode(), response.body().length);
        try (OutputStream responseBody = exchange.getResponseBody()) {
            responseBody.write(response.body());
        }
    }

    private static TypeAdapter<LocalDate> localDateAdapter() {
        return new TypeAdapter<LocalDate>() {
            @Override
            public void write(JsonWriter output, LocalDate value) throws IOException {
                output.value(value.toString());
            }

            @Override
            public LocalDate read(JsonReader input) throws IOException {
                if (input.peek() != JsonToken.STRING) {
                    throw new JsonParseException("applicationDate must use YYYY-MM-DD format.");
                }
                try {
                    return LocalDate.parse(input.nextString());
                } catch (DateTimeParseException exception) {
                    throw new JsonParseException("applicationDate must use YYYY-MM-DD format.", exception);
                }
            }
        }.nullSafe();
    }

    private static TypeAdapter<LocalDateTime> localDateTimeAdapter() {
        return new TypeAdapter<LocalDateTime>() {
            @Override
            public void write(JsonWriter output, LocalDateTime value) throws IOException {
                output.value(value.toString());
            }

            @Override
            public LocalDateTime read(JsonReader input) throws IOException {
                if (input.peek() != JsonToken.STRING) {
                    throw new JsonParseException("Timestamp fields must use ISO local date-time strings.");
                }
                try {
                    return LocalDateTime.parse(input.nextString());
                } catch (DateTimeParseException exception) {
                    throw new JsonParseException("Timestamp fields must use ISO local date-time strings.",
                            exception);
                }
            }
        }.nullSafe();
    }

    private record HttpResponse(int statusCode, byte[] body, String contentType) {
    }

    private static final class RequestBodyTooLargeException extends IOException {
        private static final long serialVersionUID = 1L;
    }
}
