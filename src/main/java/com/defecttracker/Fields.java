package com.defecttracker;

/** The allowed values for defect fields. They match the ENUM columns in schema.sql. */
public final class Fields {

    private Fields() {
    }

    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }

    public enum Priority { LOW, MEDIUM, HIGH }

    public enum Status { OPEN, IN_PROGRESS, RESOLVED, CLOSED, REOPENED }
}
