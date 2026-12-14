# Software Defect Tracker and Analyzer

A web-based software defect (bug) tracker written in Java. It stores projects and defects in MySQL through JDBC, provides a JSON REST API, and includes an analyzer dashboard that summarises defect status, severity, priority, resolution time and monthly trends.

![Analyzer dashboard with demo data](docs/screenshot.png)

## Features

- **Projects**: group defects by application or module.
- **Defects**: create, view, edit, delete and filter defects (by status, severity and free-text search on title or assignee).
- **Workflow**: `OPEN → IN_PROGRESS → RESOLVED → CLOSED`, with `REOPENED` for regressions. The resolved timestamp is set and cleared automatically.
- **Analyzer dashboard**:
  - totals, open and closed counts
  - average days to resolve
  - count of High/Critical defects open for more than 7 days
  - breakdown by status, severity and priority
  - created vs. resolved per month for the last 12 months
  - open defects per assignee

## Tech stack

| Layer      | Technology                                                   |
|------------|--------------------------------------------------------------|
| Language   | Java 17+ (records, text blocks, pattern matching)            |
| Database   | MySQL 8 (MariaDB 10.x also works)                            |
| Data access| JDBC with `PreparedStatement` (MySQL Connector/J)            |
| Web server | JDK built-in `com.sun.net.httpserver` (no servlet container) |
| Frontend   | HTML, CSS and vanilla JavaScript                             |
| Build      | Maven                                                        |

## Project structure

```
defect-tracker/
├── pom.xml
├── requirements.txt                    what to install
├── application-local.properties.example  settings template (copy without .example)
├── setup-database.ps1                  one-time database setup (Windows)
├── run.ps1                             build and run without Maven (Windows)
├── sql/sample-data.sql                 optional demo data
├── docs/screenshot.png                 dashboard screenshot used in this README
└── src/main/
    ├── java/com/defecttracker/
    │   ├── App.java                    entry point, HTTP server, static files
    │   ├── ApiController.java          REST routing and error handling
    │   ├── Config.java                 reads settings (env vars, then application-local.properties)
    │   ├── Db.java                     JDBC connection and schema setup
    │   ├── ProjectDao.java             JDBC access to projects
    │   ├── DefectDao.java              JDBC access to defects
    │   ├── AnalyticsService.java       analyzer SQL aggregations
    │   ├── Defect.java / Project.java model records
    │   ├── DefectInput.java            validated input for create and update
    │   ├── Fields.java                 status, severity and priority enums
    │   ├── Validation.java             input validation helpers
    │   ├── Json.java                   small JSON writer (no external library)
    │   └── Http.java                   form parsing and response helpers
    └── resources/
        ├── schema.sql                  tables, created automatically at startup
        └── static/                     index.html, app.js, style.css
```

## How to run

### 1. Install the prerequisites

See `requirements.txt` for the full list with versions.

- JDK 17 or newer (`java -version` to check)
- MySQL 8.x (or MariaDB 10.x), running on `localhost:3306`
- Maven 3.8+ is only needed for option C below

On Windows you can install them with winget:

```powershell
winget install --id EclipseAdoptium.Temurin.21.JDK -e
winget install Oracle.MySQL
```

### 2. Create your settings file

Copy `application-local.properties.example` to `application-local.properties` in the project folder
and set your own password for the app's database user:

```properties
DT_DB_USER=dt_app
DT_DB_PASSWORD=choose_a_password
DT_PORT=8080
```

The app reads this file automatically. It is in `.gitignore`, so the password is never committed.
(Environment variables with the same names override it.)

### 3. Set up the database (one time)

**Windows** - run the setup script. It asks for your MySQL **root** password, then creates the
database, the app user from your settings file, the tables and the demo data. It is safe to run again.

```powershell
powershell -ExecutionPolicy Bypass -File .\setup-database.ps1
```

**Any system, by hand** - log in with `mysql -u root -p` and run (use the password from your settings file):

```sql
CREATE DATABASE defect_tracker CHARACTER SET utf8mb4;
CREATE USER 'dt_app'@'localhost' IDENTIFIED BY 'choose_a_password';
GRANT ALL PRIVILEGES ON defect_tracker.* TO 'dt_app'@'localhost';
```

The tables are created automatically when the app starts. Optional demo data:

```bash
mysql -u dt_app -p defect_tracker < sql/sample-data.sql                    # Linux / macOS / cmd
Get-Content sql\sample-data.sql | mysql -u dt_app -p defect_tracker        # Windows PowerShell
```

### 4. Start the app - pick one way

**A. VS Code**

1. Install the **Extension Pack for Java** (Microsoft) and open the project folder.
2. Wait until the Java extension has finished loading (status bar).
3. Open `src/main/java/com/defecttracker/App.java` and click **Run** above `main` (or press F5).
4. Stop it with the red square in the debug toolbar.

**B. Script, no IDE or Maven needed (Windows)**

```powershell
powershell -ExecutionPolicy Bypass -File .\run.ps1
```

It downloads the MySQL driver once into `target\lib`, compiles the code and starts the app.
Stop it with Ctrl+C.

**C. Maven, as a runnable jar**

```bash
mvn clean package
java -jar target/defect-tracker.jar
```

Whichever way you choose, the console shows:

```
Loaded settings from ...application-local.properties
Software Defect Tracker running at http://localhost:8080
```

Open **http://localhost:8080** in a browser.

### Troubleshooting

| Message | What to do |
|---|---|
| `Could not connect to MySQL` | Check that the MySQL service is running and that the user and password in `application-local.properties` match the ones in MySQL (re-run `setup-database.ps1`). |
| `Port 8080 is already in use` | The app is already running somewhere. Stop it, or set `DT_PORT` to another port. |
| `... cannot be loaded because running scripts is disabled` | Start the script with `powershell -ExecutionPolicy Bypass -File ...` as shown above. |
| `The argument '.\setup-database.ps1' ... does not exist` | The terminal is in another folder. `cd` into the project folder or give the full path to the script. |
| `javac not found` | Install JDK 17+ and open a new terminal. |

## Configuration

| Variable        | Default                                                                                   |
|-----------------|-------------------------------------------------------------------------------------------|
| `DT_DB_URL`     | `jdbc:mysql://localhost:3306/defect_tracker?useSSL=false&allowPublicKeyRetrieval=true` |
| `DT_DB_USER`    | `root`                                                                                    |
| `DT_DB_PASSWORD`| *(empty)*                                                                                 |
| `DT_PORT`       | `8080`                                                                                    |

Each setting is read from the environment variable first, then from `application-local.properties` (or `.env`) in the project folder, then the default. Both are in `.gitignore`, so the password is never committed to the repository.

## REST API

All request bodies are `application/x-www-form-urlencoded`. Responses are JSON. Errors have the form `{"error": "..."}`.

| Method | Path                | Description                                                   | Success |
|--------|---------------------|---------------------------------------------------------------|---------|
| GET    | `/api/projects`     | List projects                                                 | 200     |
| POST   | `/api/projects`     | Create project: `name` (required), `description`              | 201     |
| GET    | `/api/defects`      | List defects. Optional query: `projectId`, `status`, `severity`, `q` | 200 |
| POST   | `/api/defects`      | Create defect: `projectId`, `title` (required), `description`, `severity`, `priority`, `status`, `assignee`, `reportedBy` | 201 |
| GET    | `/api/defects/{id}` | Get one defect                                                | 200     |
| PUT    | `/api/defects/{id}` | Update a defect (same fields as POST)                         | 200     |
| DELETE | `/api/defects/{id}` | Delete a defect                                               | 200     |
| GET    | `/api/analytics`    | Analyzer data. Optional query: `projectId`                    | 200     |

Example:

```bash
curl -X POST http://localhost:8080/api/defects \
     --data "projectId=1&title=Login fails after reset&severity=CRITICAL&priority=HIGH&assignee=Asha"
```

Status codes: `400` for validation errors, `404` for unknown IDs or endpoints, `405` for unsupported methods, `409` for duplicate names, and `500` for database errors (details go to the server log).

## Design notes

- **Security**: every SQL statement uses bound parameters. Enum values are checked against a whitelist before they reach the database. Static files are served only from the classpath, and `..` in paths is rejected.
- **No external JSON library**: a small writer in `Json.java` keeps the only runtime dependency MySQL Connector/J.
- **Analyzer in SQL**: aggregation runs in MySQL (`GROUP BY`, `CASE WHEN`, `TIMESTAMPDIFF`) and not in Java, so it scales with data size.
- **Connections**: each DAO call opens a connection and closes it with try-with-resources. For a larger deployment, use a connection pool such as HikariCP.

## Possible extensions

- Users and login, with role-based permissions
- Comments and attachments on defects
- Activity history (audit log) for status changes
- Charts using Chart.js or a similar library
- Unit tests with JUnit 5 and Testcontainers for MySQL

