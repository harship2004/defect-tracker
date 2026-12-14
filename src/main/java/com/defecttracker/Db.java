package com.defecttracker;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.temporal.ChronoUnit;

/**
 * JDBC connection factory. Settings come from environment variables so that no
 * password is ever stored in the source code:
 *   DT_DB_URL, DT_DB_USER, DT_DB_PASSWORD
 */
public final class Db {

    private static final String URL = Config.get("DT_DB_URL",
            "jdbc:mysql://localhost:3306/defect_tracker?useSSL=false&allowPublicKeyRetrieval=true");
    private static final String USER = Config.get("DT_DB_USER", "root");
    private static final String PASSWORD = Config.get("DT_DB_PASSWORD", "");

    private Db() {
    }


    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    /** Runs schema.sql from the classpath. Every statement is idempotent (CREATE ... IF NOT EXISTS). */
    public static void initSchema() throws SQLException, IOException {
        String script;
        try (InputStream in = Db.class.getResourceAsStream("/schema.sql")) {
            if (in == null) {
                throw new IOException("schema.sql was not found on the classpath");
            }
            script = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        // Drop "--" comment lines first, so no comment-only chunk is sent to MySQL
        // (MySQL rejects it with "Query was empty").
        StringBuilder cleaned = new StringBuilder();
        for (String line : script.split("\\R")) {
            if (!line.strip().startsWith("--")) {
                cleaned.append(line).append('\n');
            }
        }
        try (Connection c = getConnection(); Statement st = c.createStatement()) {
            for (String sql : cleaned.toString().split(";")) {
                String statement = sql.strip();
                if (!statement.isEmpty()) {
                    st.execute(statement);
                }
            }
        }
    }

    /** Reads a TIMESTAMP column as an ISO-like string ("2026-12-14 11:36:00"), or null. */
    public static String timestamp(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        if (ts == null) {
            return null;
        }
        return ts.toLocalDateTime().truncatedTo(ChronoUnit.SECONDS).toString().replace('T', ' ');
    }
}
