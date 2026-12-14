package com.defecttracker;

import java.util.LinkedHashMap;
import java.util.Map;

/** A project that groups defects, e.g. one application or module under test. */
public record Project(int id, String name, String description, String createdAt) implements Json.Serializable {

    @Override
    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("description", description);
        m.put("createdAt", createdAt);
        return m;
    }
}
