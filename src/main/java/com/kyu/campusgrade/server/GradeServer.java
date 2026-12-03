package com.kyu.campusgrade.server;

import com.kyu.campusgrade.common.AppConfig;
import com.kyu.campusgrade.common.FailureLog;
import com.kyu.campusgrade.common.GradeConstants;
import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserRole;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.Clock;
import java.time.Duration;

// Starts and registers the authenticated grading server.
public class GradeServer {

    // Strong references keep the exported objects alive.
    private static Registry registry;
    private static GradeServiceImpl service;

    public static void main(String[] args) {

        try {
            start();
        } catch (Exception e) {
            System.err.println("Failed to start the RMI server: " + e.getMessage());
            System.exit(1);
        }
    }

    private static void start() throws Exception {

        String hostname = AppConfig.get("KYU_SERVER_HOSTNAME", GradeConstants.DEFAULT_HOST);
        int registryPort = AppConfig.getInt(
                "KYU_RMI_PORT", GradeConstants.DEFAULT_REGISTRY_PORT, 1, 65535);
        int servicePort = AppConfig.getInt(
                "KYU_SERVICE_PORT", GradeConstants.DEFAULT_SERVICE_PORT, 1, 65535);
        int notifierThreads = AppConfig.getInt(
                "KYU_NOTIFIER_THREADS", GradeConstants.DEFAULT_NOTIFIER_THREADS, 1, 500);
        int leaseSeconds = AppConfig.getInt("KYU_LEASE_SECONDS",
                (int) (GradeConstants.DEFAULT_SUBSCRIPTION_LEASE_MS / 1000), 1, 604800);

        // These properties must be set before the first remote object exists.
        System.setProperty("java.rmi.server.hostname", hostname);
        // Stops one hung student client from holding a notifier thread forever.
        AppConfig.defaultSystemProperty("sun.rmi.transport.tcp.responseTimeout", "10000");

        FailureLog.toFile("logs/server.log");

        AuthenticationService authentication = new AuthenticationService();

        register(authentication, "KYU_ADMIN", UserRole.ADMIN, null);
        register(authentication, "KYU_LECTURER", UserRole.LECTURER, null);
        register(authentication, "KYU_STUDENT", UserRole.STUDENT,
                AppConfig.require("KYU_STUDENT_ID"));

        // Optional second student, to show one listener failing and another not.
        if (AppConfig.find("KYU_STUDENT2_USERNAME").isPresent()) {
            register(authentication, "KYU_STUDENT2", UserRole.STUDENT,
                    AppConfig.require("KYU_STUDENT2_ID"));
        }

        service = new GradeServiceImpl(
                new MarkStore(),
                authentication,
                new NotificationService(
                        notifierThreads, Duration.ofSeconds(leaseSeconds), Clock.systemUTC()),
                servicePort);

        registry = LocateRegistry.createRegistry(registryPort);
        registry.rebind(GradeConstants.SERVICE_NAME, service);

        System.out.println("====================================");
        System.out.println("KYU Campus Grade RMI Server Started");
        System.out.println("Registry: " + hostname + ":" + registryPort);
        System.out.println("Service: " + GradeConstants.SERVICE_NAME + " (port " + servicePort + ")");
        System.out.println("Accounts registered: " + authentication.getUserCount());
        System.out.println("Notifier threads: " + notifierThreads
                + ", subscription lease: " + leaseSeconds + " s");
        System.out.println("Press Ctrl+C to stop.");
        System.out.println("====================================");
    }

    // Register one account from <prefix>_USERNAME and <prefix>_PASSWORD.
    private static void register(AuthenticationService authentication,
            String prefix, UserRole role, String studentId) {

        authentication.registerUser(
                AppConfig.require(prefix + "_USERNAME"),
                AppConfig.require(prefix + "_PASSWORD"),
                role,
                studentId);
    }
}
