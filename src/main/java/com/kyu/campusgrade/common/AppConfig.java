package com.kyu.campusgrade.common;

import java.util.Optional;

// Reads settings from a -D system property first, then an environment variable.
public final class AppConfig {

    private AppConfig() {
        // Prevent object creation.
    }

    public static Optional<String> find(String name) {

        String value = System.getProperty(name);

        if (value == null || value.isBlank()) {
            value = System.getenv(name);
        }

        return value == null || value.isBlank()
                ? Optional.empty()
                : Optional.of(value);
    }

    public static String get(String name, String defaultValue) {
        return find(name).orElse(defaultValue);
    }

    public static String require(String name) {
        return find(name).orElseThrow(() -> new IllegalStateException(
                "Required environment variable is missing: " + name
        ));
    }

    public static int getInt(String name, int defaultValue, int min, int max) {

        Optional<String> value = find(name);

        if (value.isEmpty()) {
            return defaultValue;
        }

        try {
            int number = Integer.parseInt(value.get().trim());

            if (number >= min && number <= max) {
                return number;
            }
        } catch (NumberFormatException e) {
            // Reported by the exception below.
        }

        throw new IllegalStateException(
                name + " must be a whole number from " + min + " to " + max + "."
        );
    }

    // Set a JVM property only when the user has not already set it.
    public static void defaultSystemProperty(String name, String value) {
        if (System.getProperty(name) == null) {
            System.setProperty(name, value);
        }
    }
}
