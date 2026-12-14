package com.defecttracker;

import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * REST-style API under /api. Request bodies are form-encoded; responses are JSON.
 *
 *   GET    /api/projects                 list projects
 *   POST   /api/projects                 create project (name, description)
 *   GET    /api/defects                  list defects (projectId, status, severity, q)
 *   POST   /api/defects                  create defect
 *   GET    /api/defects/{id}             get one defect
 *   PUT    /api/defects/{id}             update defect (all fields)
 *   DELETE /api/defects/{id}             delete defect
 *   GET    /api/analytics                analyzer output (optional projectId)
 */
public final class ApiController {

    private static final Pattern DEFECT_PATH = Pattern.compile("/defects/(\\d+)");

    private final ProjectDao projects;
    private final DefectDao defects;
    private final AnalyticsService analytics;

    public ApiController(ProjectDao projects, DefectDao defects, AnalyticsService analytics) {
        this.projects = projects;
        this.defects = defects;
        this.analytics = analytics;
    }

    public void handle(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
        String path = ex.getRequestURI().getPath().substring("/api".length());
        try {
            Map<String, String> query = Http.parseForm(ex.getRequestURI().getRawQuery());
            Map<String, String> form = Map.of();
            if (method.equals("POST") || method.equals("PUT")) {
                form = Http.parseForm(Http.readBody(ex));
            }
            Reply reply = route(method, path, query, form);
            Http.sendJson(ex, reply.status(), Json.encode(reply.body()));
        } catch (HttpError e) {
            Http.sendJson(ex, e.status, error(e.getMessage()));
        } catch (IllegalArgumentException e) {
            // Validation failures and malformed numbers
            Http.sendJson(ex, 400, error(e.getMessage()));
        } catch (SQLException e) {
            if ("23000".equals(e.getSQLState())) {
                Http.sendJson(ex, 409, error("A record with the same unique value already exists"));
            } else {
                e.printStackTrace();
                Http.sendJson(ex, 500, error("Database error - see the server log"));
            }
        } catch (RuntimeException e) {
            // Anything unexpected: log it and still answer, instead of dropping the connection.
            e.printStackTrace();
            Http.sendJson(ex, 500, error("Internal server error - see the server log"));
        }
    }

    private Reply route(String method, String path, Map<String, String> query, Map<String, String> form)
            throws SQLException {

        if (path.equals("/projects")) {
            return switch (method) {
                case "GET" -> Reply.ok(projects.findAll());
                case "POST" -> {
                    String name = Validation.required(form.get("name"), "name", 100);
                    String description = Validation.optional(form.get("description"), "description", 500);
                    yield Reply.created(projects.create(name, description));
                }
                default -> throw methodNotAllowed();
            };
        }

        if (path.equals("/defects")) {
            return switch (method) {
                case "GET" -> Reply.ok(defects.search(
                        Validation.optionalInt(query.get("projectId"), "projectId"),
                        filterValue(query.get("status"), Fields.Status.class, "status"),
                        filterValue(query.get("severity"), Fields.Severity.class, "severity"),
                        Validation.optional(query.get("q"), "q", 100)));
                case "POST" -> {
                    DefectInput input = DefectInput.from(form);
                    requireProject(input.projectId());
                    int id = defects.create(input);
                    yield Reply.created(findDefect(id));
                }
                default -> throw methodNotAllowed();
            };
        }

        Matcher m = DEFECT_PATH.matcher(path);
        if (m.matches()) {
            int id;
            try {
                id = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                throw new HttpError(404, "Defect " + m.group(1) + " not found");
            }
            return switch (method) {
                case "GET" -> Reply.ok(findDefect(id));
                case "PUT" -> {
                    DefectInput input = DefectInput.from(form);
                    requireProject(input.projectId());
                    if (!defects.update(id, input)) {
                        throw new HttpError(404, "Defect " + id + " not found");
                    }
                    yield Reply.ok(findDefect(id));
                }
                case "DELETE" -> {
                    if (!defects.delete(id)) {
                        throw new HttpError(404, "Defect " + id + " not found");
                    }
                    yield Reply.ok(Map.of("deleted", id));
                }
                default -> throw methodNotAllowed();
            };
        }

        if (path.equals("/analytics") && method.equals("GET")) {
            return Reply.ok(analytics.build(Validation.optionalInt(query.get("projectId"), "projectId")));
        }

        throw new HttpError(404, "Unknown endpoint: " + path);
    }

    private void requireProject(int projectId) throws SQLException {
        if (projects.findById(projectId).isEmpty()) {
            throw new IllegalArgumentException("projectId " + projectId + " does not exist");
        }
    }

    private Defect findDefect(int id) throws SQLException {
        return defects.findById(id).orElseThrow(() -> new HttpError(404, "Defect " + id + " not found"));
    }

    /** Null when the filter is absent, otherwise the validated enum name. */
    private static <E extends Enum<E>> String filterValue(String value, Class<E> type, String field) {
        return (value == null || value.isBlank()) ? null : Validation.enumValue(value, type, field).name();
    }

    private static HttpError methodNotAllowed() {
        return new HttpError(405, "Method not allowed");
    }

    private static String error(String message) {
        return Json.encode(Map.of("error", message));
    }

    /** Carries an HTTP status out of route(). */
    static final class HttpError extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final int status;

        HttpError(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private record Reply(int status, Object body) {
        static Reply ok(Object body) {
            return new Reply(200, body);
        }

        static Reply created(Object body) {
            return new Reply(201, body);
        }
    }
}
