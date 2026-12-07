package com.kyu.campusgrade.integration;

import com.kyu.campusgrade.client.GradeClient;
import com.kyu.campusgrade.common.GradeConstants;
import com.kyu.campusgrade.interfaces.GradeService;
import com.kyu.campusgrade.model.SubmitMarkRequest;
import com.kyu.campusgrade.notification.StudentNotificationClient;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.rmi.RemoteException;
import java.rmi.ServerException;
import java.rmi.registry.LocateRegistry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

// Server and clients in separate processes, talking over real RMI.
@Timeout(180)
// The relays are used through their open ports, not by name.
@SuppressWarnings("try")
class DistributedSystemTest {

    private static final String PASSWORD = Processes.PASSWORD;
    private static final String NOTICE = "MARK PUBLICATION NOTIFICATION";

    // Start a student client process and subscribe it.
    private static Processes.Child student(Processes system, int number) throws Exception {
        Processes.Child child = system.client(
                "student" + number, StudentNotificationClient.class, Map.of());
        child.send("student" + number, PASSWORD, "KYU00" + number, "1")
                .await("Subscribed.");
        return child;
    }

    private static Processes.Child lecturer(Processes system, Map<String, String> env)
            throws Exception {
        Processes.Child child = system.client("lecturer", GradeClient.class, env);
        child.send("lecturer", PASSWORD).await("Login successful.");
        return child;
    }

    private static GradeService lookup(Processes system) throws Exception {
        return (GradeService) LocateRegistry.getRegistry("127.0.0.1", system.registryPort)
                .lookup(GradeConstants.SERVICE_NAME);
    }

    @Test
    void notificationArrivesAtTheSubscribedStudentProcess() throws Exception {
        try (Processes system = new Processes("notify")) {
            system.server("server", Map.of());
            Processes.Child first = student(system, 1);
            Processes.Child lecturer = lecturer(system, Map.of());

            lecturer.send("1", "KYU001", "SPC2401", "78").await("Mark submitted successfully.");
            lecturer.send("2", "KYU001", "SPC2401").await("Student mark: 78");
            lecturer.send("3", "SPC2401").await("Marks published successfully for SPC2401");
            first.await(NOTICE).await("Your mark: 78");

            first.send("2").await("Unsubscribed.");
            lecturer.send("3", "SPC2401").await("Marks published successfully", 2);
            Thread.sleep(500);
            assertEquals(1, first.occurrences(NOTICE));

            first.send("4").await("Student client closed.");
            lecturer.send("4").await("Client disconnected.");
        }
    }

    @Test
    void offlineStudentIsRemovedAndTheOtherIsStillNotified() throws Exception {
        try (Processes system = new Processes("offline")) {
            Processes.Child server = system.server("server", Map.of());
            Processes.Child first = student(system, 1);
            Processes.Child second = student(system, 2);

            second.kill();
            lecturer(system, Map.of()).send("3", "SPC2401").await("Marks published successfully");

            first.await(NOTICE);
            server.await("Callback to student KYU002 failed");
        }
    }

    @Test
    void badInputAndUnauthorisedActionsAreReportedByTheClient() throws Exception {
        try (Processes system = new Processes("errors")) {
            system.server("server", Map.of());

            system.client("wrong-password", GradeClient.class, Map.of())
                    .send("student1", "wrong-password")
                    .await("Login failed: Invalid username or password.");

            Processes.Child student = system.client("student-as-staff", GradeClient.class, Map.of());
            student.send("student1", PASSWORD).await("Login successful.");
            student.send("1", "KYU001", "SPC2401", "90").await("Access denied");
            student.send("3", "SPC2401").await("Access denied", 2);
            student.send("2", "KYU002", "SPC2401").await("Access denied", 3);
            student.send("4").await("Client disconnected.");

            Processes.Child lecturer = lecturer(system, Map.of());
            lecturer.send("1", "KYU001", "SPC2401", "150").await("Mark must be between 0 and 100.");
            lecturer.send("2", "UNKNOWN9", "SPC2401").await("Mark not found");
            lecturer.send("4").await("Client disconnected.");
        }
    }

    @Test
    void twentyFiveClientsSubmitAtOnceWithoutLostUpdatesOrDeadlock() throws Exception {
        int clients = 25;
        int marksEach = 20;

        try (Processes system = new Processes("concurrency")) {
            system.server("server", Map.of());
            GradeService reader = lookup(system);
            String admin = reader.login("admin", PASSWORD);
            ExecutorService pool = Executors.newFixedThreadPool(clients);
            CountDownLatch go = new CountDownLatch(1);

            try {
                List<Callable<Void>> tasks = new ArrayList<>();
                for (int c = 0; c < clients; c++) {
                    int client = c;
                    tasks.add(() -> {
                        GradeService service = lookup(system);
                        String token = service.login("lecturer", PASSWORD);
                        go.await();
                        for (int m = 0; m < marksEach; m++) {
                            String id = "C" + client + "M" + m;
                            service.submitMark(token, new SubmitMarkRequest(id, id, "SPC2401",
                                    (client + m) % 101));
                            // Read back while the other clients keep writing.
                            assertEquals((client + m) % 101,
                                    service.getMark(token, id, "SPC2401"));
                            service.submitMark(token, id + "X", "SHARED", client);
                        }
                        return null;
                    });
                }

                List<Future<Void>> results = new ArrayList<>();
                tasks.forEach(task -> results.add(pool.submit(task)));
                long start = System.nanoTime();
                go.countDown();

                for (Future<Void> result : results) {
                    result.get();
                }

                for (int c = 0; c < clients; c++) {
                    for (int m = 0; m < marksEach; m++) {
                        assertEquals((c + m) % 101,
                                reader.getMark(admin, "C" + c + "M" + m, "SPC2401"));
                    }
                }
                System.out.printf("CONCURRENCY: %d clients, %d writes and %d reads, "
                                + "0 lost, %d ms%n", clients, clients * marksEach * 2,
                        clients * marksEach,
                        Duration.ofNanos(System.nanoTime() - start).toMillis());
            } finally {
                pool.shutdownNow();
            }
        }
    }

    // Start a lecturer whose calls to the service pass through the relay.
    private static Processes.Child delayedLecturer(Processes system, DelayProxy relay)
            throws Exception {
        Processes.Child child = system.client("lecturer", ProxiedClient.class, Map.of(
                "KYU_TIMEOUT_MS", "1000",
                "TEST_SERVICE_PORT", Integer.toString(system.servicePort),
                "TEST_RELAY_PORT", Integer.toString(relay.port())));
        child.send("lecturer", PASSWORD).await("Login successful.");
        return child;
    }

    @Test
    void networkDelayTriggersTimeoutAndRetryAppliesTheMarkOnce() throws Exception {
        try (Processes system = new Processes("delay")) {
            Processes.Child server = system.server("server", Map.of());

            try (DelayProxy relay = new DelayProxy(system.servicePort)) {
                Processes.Child client = delayedLecturer(system, relay);

                relay.delayMillis.set(300);
                long start = System.nanoTime();
                client.send("1", "KYU001", "SPC2401", "50").await("Mark submitted successfully.");
                long slow = Duration.ofNanos(System.nanoTime() - start).toMillis();
                assertTrue(slow >= 600, "delay was not applied: " + slow + " ms");
                System.out.println("DELAY: 300 ms each way, submit took " + slow + " ms");
                relay.delayMillis.set(0);

                // The reply arrives after the client has given up.
                relay.holdNextReply(3000);
                client.send("1", "KYU001", "SPC2401", "72")
                        .await("Mark was already recorded by an earlier attempt.");
                client.await("Attempt 1 of 3 failed");
                client.send("2", "KYU001", "SPC2401").await("Student mark: 72");
                assertTrue(server.process.isAlive());
            }
        }
    }

    @Test
    void serverStoppedMidCallLeavesTheClientWithAnUnknownOutcome() throws Exception {
        try (Processes system = new Processes("midcall")) {
            Processes.Child server = system.server("server", Map.of());

            try (DelayProxy relay = new DelayProxy(system.servicePort)) {
                Processes.Child client = delayedLecturer(system, relay);
                // Use the connection once, so the held reply is the submit reply.
                client.send("1", "KYU001", "SPC2401", "40").await("Mark submitted successfully.");

                GradeService direct = lookup(system);
                String token = direct.login("admin", PASSWORD);

                relay.holdNextReply(5000);
                client.send("1", "KYU001", "SPC2401", "55");

                // The server has stored the mark but the client has no reply yet.
                awaitMark(direct, token, 55);
                server.kill();
                relay.cut();

                client.await("The outcome of the request is unknown.");

                // The restarted server holds no marks and no old sessions.
                system.server("server-restarted", Map.of());
                GradeService restarted = lookup(system);
                String fresh = restarted.login("admin", PASSWORD);
                assertThrows(RemoteException.class,
                        () -> restarted.getMark(fresh, "KYU001", "SPC2401"));
                client.send("2", "KYU001", "SPC2401").await("Invalid or expired session.");
                System.out.println("MID-CALL STOP: stored before the stop, client told "
                        + "outcome unknown, mark and session gone after restart");
            }
        }
    }

    private static void awaitMark(GradeService service, String token, int expected)
            throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (service.getMark(token, "KYU001", "SPC2401") != expected) {
            assertTrue(System.nanoTime() < deadline, "the mark was never stored");
            Thread.sleep(20);
        }
    }

    @Test
    void unknownMarkArrivesWrappedSoTheClientDoesNotRetryIt() throws Exception {
        try (Processes system = new Processes("unknown")) {
            system.server("server", Map.of());
            GradeService service = lookup(system);
            String token = service.login("lecturer", PASSWORD);

            ServerException error = assertThrows(ServerException.class,
                    () -> service.getMark(token, "NOBODY", "SPC2401"));
            assertTrue(error.detail.getMessage().startsWith("Mark not found"));
        }
    }
}
