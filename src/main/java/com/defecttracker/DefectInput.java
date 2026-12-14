package com.defecttracker;

import java.util.Map;

/** Validated data for creating or updating a defect. */
public record DefectInput(int projectId, String title, String description,
                          Fields.Severity severity, Fields.Priority priority, Fields.Status status,
                          String assignee, String reportedBy) {

    /** Builds an input from form fields. Severity, priority and status fall back to sensible defaults. */
    public static DefectInput from(Map<String, String> form) {
        return new DefectInput(
                Validation.positiveInt(form.get("projectId"), "projectId"),
                Validation.required(form.get("title"), "title", 200),
                Validation.optional(form.get("description"), "description", 5000),
                Validation.enumValue(form.get("severity"), Fields.Severity.class, "severity", Fields.Severity.MEDIUM),
                Validation.enumValue(form.get("priority"), Fields.Priority.class, "priority", Fields.Priority.MEDIUM),
                Validation.enumValue(form.get("status"), Fields.Status.class, "status", Fields.Status.OPEN),
                Validation.optional(form.get("assignee"), "assignee", 100),
                Validation.optional(form.get("reportedBy"), "reportedBy", 100));
    }
}
