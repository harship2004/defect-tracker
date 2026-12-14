package com.defecttracker;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.sql.SQLException;
import java.util.concurrent.Executors;

/**
 * Entry point. Starts a lightweight HTTP server (JDK built-in, no servlet container needed):
 * the web UI is served from /, the JSON API from /api/.
 */
public final class App {

    private App() {
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(Config.get("DT_PORT", "8080"));

        try {
            Db.initSchema();
        } catch (SQLException e) {
            System.err.println("Could not connect to MySQL: " + e.getMessage());
            System.err.println("Check DT_DB_URL, DT_DB_USER and DT_DB_PASSWORD, and that the database exists.");
            System.exit(1);
        } catch (IOException e) {
            System.err.println("Could not read schema.sql: " + e.getMessage());
            System.exit(1);
        }

        ApiController api = new ApiController(new ProjectDao(), new DefectDao(), new AnalyticsService());

        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
        } catch (java.net.BindException e) {
            System.err.println("Port " + port + " is already in use - is the app already running?");
            System.err.println("Stop the other copy, or set DT_PORT to a different port.");
            System.exit(1);
            return;
        }
        server.createContext("/api/", api::handle);
        server.createContext("/", App::serveStatic);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("Software Defect Tracker running at http://localhost:" + port);
    }

    private static void serveStatic(HttpExchange ex) throws IOException {
        if (!"GET".equalsIgnoreCase(ex.getRequestMethod())) {
            Http.sendJson(ex, 405, "{\"error\":\"Method not allowed\"}");
            return;
        }
        String path = ex.getRequestURI().getPath();
        if (path.equals("/")) {
            path = "/index.html";
        }
        if (path.contains("..")) {
            Http.sendJson(ex, 400, "{\"error\":\"Bad path\"}");
            return;
        }
        try (InputStream in = App.class.getResourceAsStream("/static" + path)) {
            if (in == null) {
                Http.sendJson(ex, 404, "{\"error\":\"Not found\"}");
                return;
            }
            Http.send(ex, 200, contentType(path), in.readAllBytes());
        }
    }

    private static String contentType(String path) {
        if (path.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (path.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (path.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        return "application/octet-stream";
    }

}
