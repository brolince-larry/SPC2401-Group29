
package com.kyu.campusgrade.server;

import com.kyu.campusgrade.interfaces.StudentListener;
import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserRole;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.rmi.server.UnicastRemoteObject;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// Tests authenticated notification subscriptions.
class NotificationSubscriptionTest {

    private GradeServiceImpl gradeService;
    private AuthenticationService authenticationService;
    private String studentToken;
    private String lecturerToken;

    @BeforeEach
    void setUp() throws Exception {
        authenticationService = new AuthenticationService();

        authenticationService.registerUser(
                "student", "StudentPass123", UserRole.STUDENT, "19675"
        );

        authenticationService.registerUser(
                "lecturer", "LecturerPass123", UserRole.LECTURER, null
        );

        gradeService = new GradeServiceImpl(
                new MarkStore(),
                authenticationService
        );

        studentToken = gradeService.login("student", "StudentPass123");
        lecturerToken = gradeService.login("lecturer", "LecturerPass123");
    }

    @AfterEach
    void tearDown() throws Exception {
        if (gradeService != null) {
            UnicastRemoteObject.unexportObject(gradeService, true);
        }
    }

    @Test
    void shouldNotifySubscribedStudent() throws Exception {
        AtomicReference<String> receivedUnit = new AtomicReference<>();

        StudentListener listener = receivedUnit::set;

        gradeService.subscribe(studentToken, "19675", listener);
        gradeService.publishMarks(lecturerToken, "SPC2401");
        assertTrue(gradeService.awaitNotifications(Duration.ofSeconds(5)));

        assertEquals("SPC2401", receivedUnit.get());
    }

    @Test
    void shouldNotNotifyUnsubscribedStudent() throws Exception {
        AtomicReference<String> receivedUnit = new AtomicReference<>();

        StudentListener listener = receivedUnit::set;

        gradeService.subscribe(studentToken, "19675", listener);
        gradeService.unsubscribe(studentToken, "19675");
        gradeService.publishMarks(lecturerToken, "SPC2401");
        assertTrue(gradeService.awaitNotifications(Duration.ofSeconds(5)));

        assertNull(receivedUnit.get());
    }

    @Test
    void shouldReplaceExistingStudentListener() throws Exception {
        AtomicReference<String> firstNotification = new AtomicReference<>();
        AtomicReference<String> secondNotification = new AtomicReference<>();

        StudentListener firstListener = firstNotification::set;
        StudentListener secondListener = secondNotification::set;

        gradeService.subscribe(studentToken, "19675", firstListener);
        gradeService.subscribe(studentToken, "19675", secondListener);

        gradeService.publishMarks(lecturerToken, "SPC2401");
        assertTrue(gradeService.awaitNotifications(Duration.ofSeconds(5)));

        assertNull(firstNotification.get());
        assertEquals("SPC2401", secondNotification.get());
    }

    @Test
    void shouldRejectEmptyStudentIdWhenSubscribing() {
        assertThrows(
                IllegalArgumentException.class,
                () -> gradeService.subscribe(
                        lecturerToken, "", unitCode -> { }
                )
        );
    }

    @Test
    void shouldRejectEmptyStudentIdWhenUnsubscribing() {
        assertThrows(
                IllegalArgumentException.class,
                () -> gradeService.unsubscribe(lecturerToken, "")
        );
    }

    @Test
    void studentCannotSubscribeForAnotherStudent() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.subscribe(
                        studentToken, "20001", unitCode -> { }
                )
        );
    }

    @Test
    void studentCannotUnsubscribeAnotherStudent() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.unsubscribe(studentToken, "20001")
        );
    }
}
