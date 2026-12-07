package com.kyu.campusgrade.common;

// Shared limits and default settings.
public final class GradeConstants {

    public static final int MIN_MARK = 0;
    public static final int MAX_MARK = 100;

    public static final String SERVICE_NAME = "GradeService";

    // Defaults only: every value can be overridden through AppConfig.
    public static final String DEFAULT_HOST = "127.0.0.1";
    public static final int DEFAULT_REGISTRY_PORT = 1099;
    public static final int DEFAULT_SERVICE_PORT = 1100;

    public static final long DEFAULT_SUBSCRIPTION_LEASE_MS =
            24 * 60 * 60 * 1000L;

    public static final int DEFAULT_NOTIFIER_THREADS = 20;

    private GradeConstants() {
        // Prevent object creation
    }
}
