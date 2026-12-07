package com.kyu.campusgrade.server;

import com.kyu.campusgrade.model.SubmitMarkRequest;
import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserRole;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// Tests request ID semantics.
class ReliabilityTest {

    private GradeServiceImpl service;
    private AuthenticationService authentication;
    private String lecturer;
    private String student;

    @BeforeEach
    void setUp() throws Exception {
        authentication = new AuthenticationService();
        authentication.registerUser("lecturer", "LecturerPass123", UserRole.LECTURER, null);
        authentication.registerUser("student", "StudentPass123", UserRole.STUDENT, "KYU001");
        service = new GradeServiceImpl(new MarkStore(), authentication);
        lecturer = service.login("lecturer", "LecturerPass123");
        student = service.login("student", "StudentPass123");
    }

    @AfterEach
    void tearDown() {
        service.close();
    }

    @Test
    void lateRetryDoesNotOverwriteANewerMark() throws Exception {
        SubmitMarkRequest first = new SubmitMarkRequest("r1", "KYU001", "SPC2401", 40);

        assertTrue(service.submitMark(lecturer, first));
        assertTrue(service.submitMark(lecturer,
                new SubmitMarkRequest("r2", "KYU001", "SPC2401", 90)));
        assertFalse(service.submitMark(lecturer, first));

        assertEquals(90, service.getMark(lecturer, "KYU001", "SPC2401"));
    }

    @Test
    void reusingARequestIdForDifferentDataIsRejected() throws Exception {
        service.submitMark(lecturer, new SubmitMarkRequest("r1", "KYU001", "SPC2401", 40));

        assertThrows(IllegalArgumentException.class, () -> service.submitMark(lecturer,
                new SubmitMarkRequest("r1", "KYU001", "SPC2401", 41)));
    }

    @Test
    void retriedPublishNotifiesOnce() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        service.subscribe(student, "KYU001", unit -> calls.incrementAndGet());

        assertTrue(service.publishMarks(lecturer, "SPC2401", "p1"));
        assertFalse(service.publishMarks(lecturer, "SPC2401", "p1"));
        assertTrue(service.awaitNotifications(java.time.Duration.ofSeconds(5)));

        assertEquals(1, calls.get());
    }

    @Test
    void concurrentCopiesOfOneRequestApplyExactlyOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(25);
        SubmitMarkRequest request = new SubmitMarkRequest("same", "KYU001", "SPC2401", 70);

        try {
            List<Callable<Boolean>> calls = new ArrayList<>();
            for (int i = 0; i < 100; i++) {
                calls.add(() -> service.submitMark(lecturer, request));
            }

            int applied = 0;
            for (Future<Boolean> result : pool.invokeAll(calls)) {
                applied += result.get() ? 1 : 0;
            }
            assertEquals(1, applied);
        } finally {
            pool.shutdownNow();
        }
    }
}
