package com.defecttracker;

import java.util.LinkedHashMap;
import java.util.Map;

/** A defect as read from the database. Enum fields are kept as their names (e.g. "IN_PROGRESS"). */
public record Defect(int id, int projectId, String projectName, String title, String description,
                     String severity, String priority, String status, String assignee, String reportedBy,
                     String createdAt, String updatedAt, String resolvedAt) implements Json.Serializable {

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("projectId", projectId);
        m.put("projectName", projectName);
        m.put("title", title);
        m.put("description", description);
        m.put("severity", severity);
        m.put("priority", priority);
        m.put("status", status);
        m.put("assignee", assignee);
        m.put("reportedBy", reportedBy);
        m.put("createdAt", createdAt);
        m.put("updatedAt", updatedAt);
        m.put("resolvedAt", resolvedAt);
        return m;
    }
}
