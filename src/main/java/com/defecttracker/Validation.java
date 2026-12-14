package com.defecttracker;

import java.util.Arrays;
import java.util.Locale;

/** Input checks. Every failure throws IllegalArgumentException, which the API turns into HTTP 400. */
public final class Validation {

    private Validation() {
    }

    /** Trimmed value, or null when blank. Rejects values longer than maxLength. */
    public static String optional(String value, String field, int maxLength) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (v.isEmpty()) {
            return null;
        }
        if (v.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters");
        }
        return v;
    }

    public static String required(String value, String field, int maxLength) {
        String v = optional(value, field, maxLength);
        if (v == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return v;
    }

    public static int positiveInt(String value, String field) {
        int n;
        try {
            n = Integer.parseInt(value == null ? "" : value.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be a whole number");
        }
        if (n <= 0) {
            throw new IllegalArgumentException(field + " must be greater than zero");
        }
        return n;
    }

    /** Null when the value is absent or blank, otherwise a positive integer. */
    public static Integer optionalInt(String value, String field) {
        return optional(value, field, 20) == null ? null : positiveInt(value, field);
    }

    /** Case-insensitive enum lookup. */
    public static <E extends Enum<E>> E enumValue(String value, Class<E> type, String field) {
        String v = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(type, v);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(field + " must be one of " + Arrays.toString(type.getEnumConstants()));
        }
    }

    /** Same as enumValue, but returns fallback when the value is absent or blank. */
    public static <E extends Enum<E>> E enumValue(String value, Class<E> type, String field, E fallback) {
        return (value == null || value.isBlank()) ? fallback : enumValue(value, type, field);
    }
}
