# Career Ledger

**Live app:** [job-application-tracker-production-77818524.up.railway.app](https://job-application-tracker-production-77818524.up.railway.app/)

**A clear, local workspace for tracking every step of your job search.**

Career Ledger keeps application details and progress in one place. Record a role, update its status as conversations move forward, and use search and filters to find the opportunities you need to follow up on.

## Features

- Create, view, edit, and delete application records backed by MySQL.
- Track the application statuses **Applied**, **OA**, **Interview**, **Selected**, and **Rejected**.
- Search company names and roles, filter by status, and sort by application date.
- Review total, in-progress, and selected application counts.
- Use form validation, inline errors, loading and empty states, and a confirmation dialog before deleting a record.
- Serve the frontend and API from the same Java server. The server binds to `0.0.0.0`, reads its port from `PORT`, and defaults to port `8080` for local development. It supports the configured local frontend development origin `http://127.0.0.1:5500` for CORS preflight requests.

## Tech stack

| Area | Technology |
| --- | --- |
| Language | Java 21 |
| Build | Apache Maven |
| Database | MySQL 8 |
| Database access | JDBC with MySQL Connector/J 9.5.0 |
| HTTP server | Java built-in `com.sun.net.httpserver.HttpServer` |
| JSON | Gson 2.14.0 |
| Frontend | HTML, CSS, and vanilla JavaScript |

The project has no frontend framework or separate JavaScript build step.

## Application architecture

```mermaid
flowchart LR
    Browser[Browser] -->|HTTP requests| Server[ApplicationServer]
    Server -->|Application model| Service[ApplicationService]
    Service -->|validate and delegate| DAO[ApplicationDAO]
    DAO <-->|map application records| Model[Application model]
    DAO -->|request JDBC connection| Connection[DatabaseConnection]
    Connection -->|JDBC| Database[(MySQL)]
    Server -->|GET /, /css/*, /js/*| Web[Classpath web resources]
    Server -->|Gson JSON responses| Browser
```

- **Model — `Application`:** carries the application fields between the HTTP, service, and persistence layers.
- **DAO — `ApplicationDAO`:** performs SQL operations with prepared statements, maps result rows to models, and retrieves generated IDs when inserting.
- **Service — `ApplicationService`:** validates application fields and delegates database work to the DAO.
- **Server — `ApplicationServer`:** runs the HTTP server, routes API and static-resource requests, and handles JSON and HTTP responses.
- **Connection — `DatabaseConnection`:** reads the database environment variables, initializes the MySQL driver, and obtains JDBC connections.

## Project structure

```text
src/
├── main/
│   ├── java/com/jobtracker/
│   │   ├── dao/ApplicationDAO.java
│   │   ├── model/Application.java
│   │   ├── server/ApplicationServer.java
│   │   ├── service/ApplicationService.java
│   │   └── util/DatabaseConnection.java
│   └── resources/
│       ├── schema.sql
│       └── web/
│           ├── index.html
│           ├── css/style.css
│           └── js/app.js
└── test/java/com/jobtracker/util/
    └── DatabaseConnectionDiagnostics.java

pom.xml
.gitignore
README.md
```

`DatabaseConnectionDiagnostics` is a standalone manual troubleshooting utility; Maven does not run it as an automated test.

## Getting started

### Prerequisites

- JDK 21
- Maven
- MySQL 8 running locally
- The MySQL command-line client, or MySQL Workbench, to apply the schema

Clone the repository from its GitHub page using the HTTPS URL shown there, then open the cloned project directory in PowerShell. The commands below assume the current directory is the project root.

### Create the database

From PowerShell, run the schema script through the MySQL client. MySQL prompts for the account password; the password is not part of the command:

```powershell
cmd.exe /c 'mysql -u root -p < src\main\resources\schema.sql'
```

Alternatively, open `src/main/resources/schema.sql` in MySQL Workbench and execute it. The script creates the `job_tracker` database and the `applications` table, including the allowed-status constraint and created/updated timestamps.

### Configure the connection

`DB_PASSWORD` is read from the process environment. In PowerShell, enter it at a secure prompt before building or starting the server:

```powershell
$securePassword = Read-Host 'MySQL password' -AsSecureString
$networkCredential = [System.Net.NetworkCredential]::new('', $securePassword)
$env:DB_PASSWORD = $networkCredential.Password
Remove-Variable securePassword, networkCredential
```

The password is not echoed by the prompt or stored in project files. It is available to processes started from this PowerShell session. Remove it from the session after stopping the server with `Remove-Item Env:DB_PASSWORD`.

The connection utility defaults to `jdbc:mysql://localhost:3306/job_tracker` and user `root`. Override these only if your local MySQL setup differs:

```powershell
$env:DB_URL = 'jdbc:mysql://localhost:3306/job_tracker'
$env:DB_USER = 'root'
```

### Build and run

Build the application from the project root:

```powershell
mvn compile
```

Start the server with the Maven Exec plugin and runtime dependencies on the classpath:

```powershell
mvn org.codehaus.mojo:exec-maven-plugin:3.5.0:java `
  '-Dexec.mainClass=com.jobtracker.server.ApplicationServer' `
  '-Dexec.classpathScope=runtime'
```

The Exec plugin version is declared in `pom.xml` and runs with the project's runtime dependencies. Once the startup message appears, open **http://127.0.0.1:8080**. Stop the server with `Ctrl+C`.

### Railway deployment configuration

`railway.toml` configures Railway to build with `mvn -B package`, start the shaded executable JAR, and use `/` as its health check. The server listens on `0.0.0.0` and reads Railway's `PORT` variable; when `PORT` is absent, it uses `8080`.

Before deploying, add these variables to the Railway application service:

- `DB_URL`: JDBC URL for the existing Railway MySQL database.
- `DB_USER`: MySQL username.
- `DB_PASSWORD`: MySQL password, stored only as a Railway service variable.

The application does not create or migrate the database schema at startup. Ensure the approved `applications` table already exists before deploying. The repository configuration does not include credentials, and `.env.railway` remains Git-ignored.

## API reference

API resource responses use JSON with UTF-8 encoding; successful CORS preflight requests return `204` with no body. Application IDs are positive integers.

| Method | Route | Success | Description |
| --- | --- | --- | --- |
| `GET` | `/api/applications` | `200` | Return all applications as a JSON array. |
| `GET` | `/api/applications/{id}` | `200` | Return one application; `404` if it does not exist. |
| `POST` | `/api/applications` | `201` | Validate and create an application; the response includes its generated ID. |
| `PUT` | `/api/applications/{id}` | `200` | Validate and update an application; `404` if it does not exist. |
| `DELETE` | `/api/applications/{id}` | `200` | Delete an application and return a confirmation message. |

### Application fields

| Field | Type | Requirement |
| --- | --- | --- |
| `id` | integer | Generated by the database; used in item routes. |
| `company` | string | Required; at most 150 characters. |
| `role` | string | Required; at most 150 characters. |
| `applicationDate` | string (`YYYY-MM-DD`) | Required. |
| `status` | string | Required; one of `Applied`, `OA`, `Interview`, `Selected`, `Rejected`. |
| `jobUrl` | string or `null` | Optional; at most 2,048 characters and must be a valid HTTP or HTTPS URL when supplied. |
| `notes` | string or `null` | Optional; limited to the MySQL `TEXT` capacity of 65,535 UTF-8 bytes. |
| `createdAt` | ISO local date-time string | Database-created timestamp, present on records fetched from MySQL. |
| `updatedAt` | ISO local date-time string | Database-maintained timestamp, present on records fetched from MySQL. |

`POST` and `PUT` request bodies contain the writable fields: `company`, `role`, `applicationDate`, `status`, `jobUrl`, and `notes`. The server trims company and role values before saving. JSON request bodies are limited to 64 KiB.

### Errors and preflight

- `400 Bad Request`: invalid ID or application fields, invalid date, or malformed JSON.
- `404 Not Found`: application or endpoint does not exist.
- `405 Method Not Allowed`: method is not supported for the route.
- `413 Payload Too Large`: request body exceeds 64 KiB.
- `500 Internal Server Error`: unexpected server or database failure; the response does not include internal exception details.
- `OPTIONS` handles CORS preflight for `http://127.0.0.1:5500`, allowing the API methods and `Content-Type` header configured by the server.

## Engineering details

- Database configuration comes from `DB_URL`, `DB_USER`, and `DB_PASSWORD`; the password is not stored in source code.
- SQL values are bound with JDBC `PreparedStatement` parameters.
- JDBC connections, statements, and result sets use try-with-resources.
- The service enforces limits that match the schema and accepts only HTTP(S) job URLs.
- Request bodies are read with a 64 KiB bound, including chunked requests.
- Static serving is restricted to the index page and `.css`/`.js` resources under the classpath `web` directory. The server rejects traversal paths and does not expose arbitrary classpath resources.
- The HTTP server binds to `0.0.0.0` for Railway and defaults to port `8080` for local development.

## Future ideas

These are possible enhancements, not implemented features:

- Add automated tests for service validation and HTTP request handling.
- Add pagination if application lists grow substantially.
- Add export or backup support for application records.

## Author

**Anshul Gupta** · [GitHub](https://github.com/Anshul2202)
