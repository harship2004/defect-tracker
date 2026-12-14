package com.defecttracker;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Defect analyzer. Runs aggregate SQL against MySQL and returns the numbers the dashboard shows:
 * totals, open/closed split, mean time to resolve, breakdowns by status/severity/priority,
 * a 12-month created-vs-resolved trend, and open defects per assignee.
 * An optional projectId limits every figure to one project.
 */
public final class AnalyticsService {

    private static final String OPEN_CONDITION = "status NOT IN ('RESOLVED', 'CLOSED')";

    public Map<String, Object> build(Integer projectId) throws SQLException {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", summary(projectId));
        out.put("byStatus", countBy("status", projectId, Fields.Status.values()));
        out.put("bySeverity", countBy("severity", projectId, Fields.Severity.values()));
        out.put("byPriority", countBy("priority", projectId, Fields.Priority.values()));
        out.put("monthlyTrend", monthlyTrend(projectId));
        out.put("openByAssignee", openByAssignee(projectId));
        return out;
    }

    private Map<String, Object> summary(Integer projectId) throws SQLException {
        String sql = """
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN status NOT IN ('RESOLVED', 'CLOSED') THEN 1 ELSE 0 END), 0) AS open_count,
                       COALESCE(SUM(CASE WHEN status = 'CLOSED' THEN 1 ELSE 0 END), 0) AS closed_count,
                       AVG(CASE WHEN resolved_at IS NOT NULL
                                THEN TIMESTAMPDIFF(HOUR, created_at, resolved_at) / 24.0 END) AS avg_days,
                       COALESCE(SUM(CASE WHEN severity IN ('HIGH', 'CRITICAL')
                                          AND status NOT IN ('RESOLVED', 'CLOSED')
                                          AND created_at < NOW() - INTERVAL 7 DAY
                                         THEN 1 ELSE 0 END), 0) AS stale_count
                FROM defects
                """ + whereProject(projectId);

        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            bindProject(ps, projectId, 1);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                Map<String, Object> s = new LinkedHashMap<>();
                s.put("total", rs.getLong("total"));
                s.put("open", rs.getLong("open_count"));
                s.put("closed", rs.getLong("closed_count"));
                double avg = rs.getDouble("avg_days");
                s.put("avgDaysToResolve", rs.wasNull() ? null : Math.round(avg * 10) / 10.0);
                s.put("highOrCriticalOpenOver7Days", rs.getLong("stale_count"));
                return s;
            }
        }
    }

    /** Counts defects per value of one enum column. Values with no defects are included as 0. */
    private Map<String, Object> countBy(String column, Integer projectId, Enum<?>[] values) throws SQLException {
        Map<String, Object> counts = new LinkedHashMap<>();
        for (Enum<?> v : values) {
            counts.put(v.name(), 0L);
        }
        // "column" is always one of our own constant names, never user input.
        String sql = "SELECT " + column + ", COUNT(*) AS c FROM defects" + whereProject(projectId)
                + " GROUP BY " + column;
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            bindProject(ps, projectId, 1);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    counts.put(rs.getString(1), rs.getLong(2));
                }
            }
        }
        return counts;
    }

    /** One row per month for the last 12 months: defects created and defects resolved. */
    private List<Map<String, Object>> monthlyTrend(Integer projectId) throws SQLException {
        YearMonth now = YearMonth.now();
        LocalDate start = now.minusMonths(11).atDay(1);
        Map<String, Long> created = monthCounts("created_at", projectId, start);
        Map<String, Long> resolved = monthCounts("resolved_at", projectId, start);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 11; i >= 0; i--) {
            String month = now.minusMonths(i).toString(); // yyyy-MM
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", month);
            row.put("created", created.getOrDefault(month, 0L));
            row.put("resolved", resolved.getOrDefault(month, 0L));
            rows.add(row);
        }
        return rows;
    }

    private Map<String, Long> monthCounts(String column, Integer projectId, LocalDate start) throws SQLException {
        String sql = "SELECT DATE_FORMAT(" + column + ", '%Y-%m') AS m, COUNT(*) AS c FROM defects"
                + " WHERE " + column + " IS NOT NULL AND " + column + " >= ?"
                + (projectId == null ? "" : " AND project_id = ?")
                + " GROUP BY m";
        Map<String, Long> result = new HashMap<>();
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDate(1, java.sql.Date.valueOf(start));
            if (projectId != null) {
                ps.setInt(2, projectId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("m"), rs.getLong("c"));
                }
            }
        }
        return result;
    }

    /** The ten assignees with the most open defects. Unassigned defects are grouped under "Unassigned". */
    private List<Map<String, Object>> openByAssignee(Integer projectId) throws SQLException {
        String sql = "SELECT COALESCE(assignee, 'Unassigned') AS who, COUNT(*) AS c FROM defects WHERE "
                + OPEN_CONDITION
                + (projectId == null ? "" : " AND project_id = ?")
                + " GROUP BY who ORDER BY c DESC LIMIT 10";
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            bindProject(ps, projectId, 1);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("assignee", rs.getString("who"));
                    row.put("count", rs.getLong("c"));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    private static String whereProject(Integer projectId) {
        return projectId == null ? "" : " WHERE project_id = ?";
    }

    private static void bindProject(PreparedStatement ps, Integer projectId, int index) throws SQLException {
        if (projectId != null) {
            ps.setInt(index, projectId);
        }
    }
}
