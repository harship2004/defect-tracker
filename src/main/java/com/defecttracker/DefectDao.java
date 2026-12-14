package com.defecttracker;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** JDBC data access for the defects table. All SQL uses PreparedStatement parameters. */
public final class DefectDao {

    private static final String SELECT = """
            SELECT d.id, d.project_id, p.name AS project_name, d.title, d.description,
                   d.severity, d.priority, d.status, d.assignee, d.reported_by,
                   d.created_at, d.updated_at, d.resolved_at
            FROM defects d
            JOIN projects p ON p.id = d.project_id
            """;

    /** Filtered list, newest first. Any null filter is ignored. */
    public List<Defect> search(Integer projectId, String status, String severity, String keyword) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT).append("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        if (projectId != null) {
            sql.append("AND d.project_id = ? ");
            params.add(projectId);
        }
        if (status != null) {
            sql.append("AND d.status = ? ");
            params.add(status);
        }
        if (severity != null) {
            sql.append("AND d.severity = ? ");
            params.add(severity);
        }
        if (keyword != null) {
            sql.append("AND (d.title LIKE ? OR d.assignee LIKE ?) ");
            String like = "%" + keyword + "%";
            params.add(like);
            params.add(like);
        }
        sql.append("ORDER BY d.created_at DESC, d.id DESC");

        List<Defect> result = new ArrayList<>();
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(map(rs));
                }
            }
        }
        return result;
    }

    public Optional<Defect> findById(int id) throws SQLException {
        String sql = SELECT + "WHERE d.id = ?";
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Inserts a defect and returns its generated id. resolved_at is set when the status is RESOLVED or CLOSED. */
    public int create(DefectInput in) throws SQLException {
        String sql = """
                INSERT INTO defects (project_id, title, description, severity, priority, status,
                                     assignee, reported_by, resolved_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?,
                        CASE WHEN ? IN ('RESOLVED', 'CLOSED') THEN NOW() ELSE NULL END)
                """;
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindInput(ps, in);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    /** Overwrites the editable fields. Returns false when no defect has that id. */
    public boolean update(int id, DefectInput in) throws SQLException {
        String sql = """
                UPDATE defects
                SET project_id = ?, title = ?, description = ?, severity = ?, priority = ?, status = ?,
                    assignee = ?, reported_by = ?,
                    resolved_at = CASE WHEN ? IN ('RESOLVED', 'CLOSED') THEN COALESCE(resolved_at, NOW()) ELSE NULL END
                WHERE id = ?
                """;
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            bindInput(ps, in);
            ps.setInt(10, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean delete(int id) throws SQLException {
        try (Connection c = Db.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM defects WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /** Binds parameters 1-9, shared by the INSERT and UPDATE statements above. */
    private static void bindInput(PreparedStatement ps, DefectInput in) throws SQLException {
        ps.setInt(1, in.projectId());
        ps.setString(2, in.title());
        ps.setString(3, in.description());
        ps.setString(4, in.severity().name());
        ps.setString(5, in.priority().name());
        ps.setString(6, in.status().name());
        ps.setString(7, in.assignee());
        ps.setString(8, in.reportedBy());
        ps.setString(9, in.status().name());
    }

    private static Defect map(ResultSet rs) throws SQLException {
        return new Defect(
                rs.getInt("id"),
                rs.getInt("project_id"),
                rs.getString("project_name"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("severity"),
                rs.getString("priority"),
                rs.getString("status"),
                rs.getString("assignee"),
                rs.getString("reported_by"),
                Db.timestamp(rs, "created_at"),
                Db.timestamp(rs, "updated_at"),
                Db.timestamp(rs, "resolved_at"));
    }
}
