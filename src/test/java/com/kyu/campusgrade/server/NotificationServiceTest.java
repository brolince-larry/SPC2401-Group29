package com.kyu.campusgrade.server;

import com.kyu.campusgrade.interfaces.StudentListener;
import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserRole;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// Tests leases, failure isolation and the notifier pool.
class NotificationServiceTest {

    private static final Duration WAIT = Duration.ofSeconds(5);

    private NotificationService notifications =
            new NotificationService(4, Duration.ofHours(24), Clock.systemUTC());

    @AfterEach
    void tearDown() {
        notifications.close();
    }

    @Test
    void unsubscribedStudentIsNotNotified() throws Exception {
        List<String> first = new CopyOnWriteArrayList<>();
        List<String> second = new CopyOnWriteArrayList<>();
        notifications.subscribe("S1", first::add);
        notifications.subscribe("S2", second::add);
        notifications.unsubscribe("S2");

        assertEquals(1, notifications.publish("SPC2401"));
        assertTrue(notifications.awaitIdle(WAIT));

        assertEquals(List.of("SPC2401"), first);
        assertTrue(second.isEmpty());
    }

    @Test
    void repeatedSubscriptionDeliversOnce() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        StudentListener listener = unit -> calls.incrementAndGet();
        notifications.subscribe("S1", listener);
        notifications.subscribe("S1", listener);

        notifications.publish("SPC2401");
        assertTrue(notifications.awaitIdle(WAIT));

        assertEquals(1, calls.get());
    }

    @Test
    void unreachableListenerIsRemovedAndOthersStillReceive() throws Exception {
        AtomicInteger delivered = new AtomicInteger();
        notifications.subscribe("DEAD", unit -> {
            throw new RemoteException("client is gone");
        });
        notifications.subscribe("BROKEN", unit -> {
            throw new IllegalStateException("client bug");
        });
        notifications.subscribe("ALIVE", unit -> delivered.incrementAndGet());

        notifications.publish("SPC2401");
        assertTrue(notifications.awaitIdle(WAIT));

        assertEquals(1, delivered.get());
        assertEquals(1, notifications.getSubscriptionCount());
    }

    @Test
    void leaseExpiresUnlessRenewed() throws Exception {
        notifications.close();
        AtomicReference<Instant> now = new AtomicReference<>(Instant.EPOCH);
        Clock clock = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId zone) { return this; }
            public Instant instant() { return now.get(); }
        };
        notifications = new NotificationService(2, Duration.ofHours(24), clock);
        StudentListener listener = unit -> { };
        notifications.subscribe("SLEEPER", listener);
        notifications.subscribe("AWAKE", listener);

        now.set(Instant.EPOCH.plus(Duration.ofHours(23)));
        notifications.subscribe("AWAKE", listener);

        // The sleeping laptop stays away for two days in total.
        now.set(Instant.EPOCH.plus(Duration.ofHours(46)));
        assertEquals(1, notifications.publish("SPC2401"));
        assertTrue(notifications.awaitIdle(WAIT));
    }

    @Test
    void publishReturnsWhileSlowCallbacksAreStillRunning() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        notifications.subscribe("SLOW", unit -> await(release));

        notifications.publish("SPC2401");

        assertFalse(notifications.awaitIdle(Duration.ofMillis(100)));
        release.countDown();
        assertTrue(notifications.awaitIdle(WAIT));
    }

    @Test
    void manyStudentsAreNotifiedSimultaneously() throws Exception {
        AtomicInteger delivered = new AtomicInteger();

        for (int i = 0; i < 200; i++) {
            notifications.subscribe("S" + i, unit -> delivered.incrementAndGet());
        }

        assertEquals(200, notifications.publish("SPC2401"));
        assertTrue(notifications.awaitIdle(WAIT));
        assertEquals(200, delivered.get());
    }

    // Question 4.2: a callback that calls getMark must not deadlock.
    @Test
    void callbackMayCallGetMarkWithoutDeadlock() throws Exception {
        AuthenticationService authentication = new AuthenticationService();
        authentication.registerUser("lecturer", "LecturerPass123", UserRole.LECTURER, null);
        authentication.registerUser("student", "StudentPass123", UserRole.STUDENT, "KYU001");
        GradeServiceImpl service = new GradeServiceImpl(new MarkStore(), authentication);

        try {
            String lecturer = service.login("lecturer", "LecturerPass123");
            String student = service.login("student", "StudentPass123");
            AtomicReference<Integer> seen = new AtomicReference<>();
            service.submitMark(lecturer, "KYU001", "SPC2401", 78);
            service.subscribe(student, "KYU001", unit -> {
                try {
                    seen.set(service.getMark(student, "KYU001", unit));
                } catch (RemoteException e) {
                    throw new AssertionError(e);
                }
            });

            service.publishMarks(lecturer, "SPC2401");

            assertTrue(service.awaitNotifications(WAIT));
            assertEquals(78, seen.get());
        } finally {
            service.close();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
