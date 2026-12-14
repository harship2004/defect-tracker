package com.defecttracker;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads settings (DT_DB_URL, DT_DB_USER, DT_DB_PASSWORD, DT_PORT).
 * Order: real environment variable, then a settings file in the project folder, then the default.
 * The settings file is "application-local.properties" (or ".env"), with lines like DT_DB_USER=dt_app.
 * It lets you press Run in an IDE without setting environment variables.
 * Both names are listed in .gitignore, so the password is never committed.
 */
final class Config {

    // Declared before FILE_VALUES because static fields are initialised in order.
    private static final String[] FILE_NAMES = {"application-local.properties", ".env"};
    private static final Map<String, String> FILE_VALUES = loadEnvFile();

    private Config() {
    }

    static String get(String key, String fallback) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            value = FILE_VALUES.get(key);
        }
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private static Map<String, String> loadEnvFile() {
        Map<String, String> values = new HashMap<>();
        for (Path candidate : candidates()) {
            if (Files.isRegularFile(candidate)) {
                try {
                    for (String line : Files.readAllLines(candidate, StandardCharsets.UTF_8)) {
                        String l = line.strip();
                        int eq = l.indexOf('=');
                        if (l.isEmpty() || l.startsWith("#") || eq < 1) {
                            continue;
                        }
                        values.put(l.substring(0, eq).strip(), unquote(l.substring(eq + 1).strip()));
                    }
                    System.out.println("Loaded settings from " + candidate.toAbsolutePath().normalize());
                } catch (IOException e) {
                    System.err.println("Could not read " + candidate + ": " + e.getMessage());
                }
                break;
            }
        }
        return values;
    }

    /** Settings files in the working directory, a "defect-tracker" subfolder of it, and the project folder of the compiled code. */
    private static List<Path> candidates() {
        List<Path> dirs = new ArrayList<>();
        dirs.add(Path.of(""));
        dirs.add(Path.of("defect-tracker"));
        try {
            // target/classes or target/defect-tracker.jar -> project folder is two levels up
            Path code = Path.of(Config.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (code.getParent() != null && code.getParent().getParent() != null) {
                dirs.add(code.getParent().getParent());
            }
        } catch (URISyntaxException | RuntimeException e) {
            // Location unknown; the other folders still apply.
        }
        List<Path> list = new ArrayList<>();
        for (Path dir : dirs) {
            for (String name : FILE_NAMES) {
                list.add(dir.resolve(name));
            }
        }
        return list;
    }

    private static String unquote(String v) {
        if (v.length() >= 2 && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }
}
