package com.kyu.campusgrade.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

// Timestamped failure log shared by the server and the clients.
public final class FailureLog {

    // A strong reference keeps the configured handlers alive.
    private static final Logger LOGGER = Logger.getLogger("com.kyu.campusgrade");

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm:ss.SSS xxx")
            .withZone(ZoneId.systemDefault());

    private FailureLog() {
        // Prevent object creation.
    }

    // Add a file handler; console logging stays enabled through the parent.
    public static void toFile(String defaultPath) {

        Path path = Path.of(AppConfig.get("KYU_LOG_FILE", defaultPath));

        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }

            Handler handler = new FileHandler(path.toString(), true);
            handler.setFormatter(new Formatter() {
                @Override
                public String format(LogRecord record) {
                    return TIMESTAMP.format(record.getInstant()) + " "
                            + record.getLevel() + " "
                            + formatMessage(record) + System.lineSeparator();
                }
            });
            LOGGER.addHandler(handler);

        } catch (IOException e) {
            LOGGER.warning("Cannot write the log file " + path + ": " + e.getMessage());
        }
    }

    public static void info(String message) {
        LOGGER.info(message);
    }

    public static void warn(String message) {
        LOGGER.warning(message);
    }
}
