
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

// Tests authenticated remote grading operations.
class GradeServiceImplTest {

    private GradeServiceImpl gradeService;
    private AuthenticationService authenticationService;
    private String adminToken;
    private String lecturerToken;
    private String studentToken;

    @BeforeEach
    void setUp() throws Exception {
        authenticationService = new AuthenticationService();

        authenticationService.registerUser(
                "admin", "AdminPass123", UserRole.ADMIN, null
        );

        authenticationService.registerUser(
                "lecturer", "LecturerPass123", UserRole.LECTURER, null
        );

        authenticationService.registerUser(
                "student", "StudentPass123", UserRole.STUDENT, "19675"
        );

        gradeService = new GradeServiceImpl(
                new MarkStore(),
                authenticationService
        );

        adminToken = gradeService.login("admin", "AdminPass123");
        lecturerToken = gradeService.login("lecturer", "LecturerPass123");
        studentToken = gradeService.login("student", "StudentPass123");
    }

    @AfterEach
    void tearDown() throws Exception {
        if (gradeService != null) {
            UnicastRemoteObject.unexportObject(gradeService, true);
        }
    }

    @Test
    void shouldSubmitAndRetrieveMark() throws Exception {
        gradeService.submitMark(adminToken, "19675", "SPC2401", 75);

        assertEquals(
                75,
                gradeService.getMark(studentToken, "19675", "SPC2401")
        );
    }

    @Test
    void shouldUpdateExistingMark() throws Exception {
        gradeService.submitMark(lecturerToken, "19675", "SPC2401", 60);
        gradeService.submitMark(lecturerToken, "19675", "SPC2401", 85);

        assertEquals(
                85,
                gradeService.getMark(adminToken, "19675", "SPC2401")
        );
    }

    @Test
    void shouldRejectInvalidMark() {
        assertThrows(
                IllegalArgumentException.class,
                () -> gradeService.submitMark(
                        adminToken, "19675", "SPC2401", 120
                )
        );
    }

    @Test
    void shouldRejectStudentMarkSubmission() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.submitMark(
                        studentToken, "19675", "SPC2401", 75
                )
        );
    }

    @Test
    void shouldRejectStudentRetrievingAnotherStudentsMark() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.getMark(
                        studentToken, "20001", "SPC2401"
                )
        );
    }

    @Test
    void shouldThrowWhenMarkDoesNotExist() {
        assertThrows(
                java.rmi.RemoteException.class,
                () -> gradeService.getMark(
                        adminToken, "19675", "UNKNOWN"
                )
        );
    }

    @Test
    void shouldNotifySubscribedStudentWhenMarksArePublished()
            throws Exception {

        AtomicReference<String> notification = new AtomicReference<>();

        StudentListener listener = notification::set;

        gradeService.subscribe(studentToken, "19675", listener);
        gradeService.publishMarks(lecturerToken, "SPC2401");
        assertTrue(gradeService.awaitNotifications(Duration.ofSeconds(5)));

        assertEquals("SPC2401", notification.get());
    }

    @Test
    void shouldRejectStudentPublishingMarks() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.publishMarks(studentToken, "SPC2401")
        );
    }

    @Test
    void shouldStopNotifyingAfterUnsubscribe() throws Exception {
        AtomicReference<String> notification = new AtomicReference<>();

        StudentListener listener = notification::set;

        gradeService.subscribe(studentToken, "19675", listener);
        gradeService.unsubscribe(studentToken, "19675");
        gradeService.publishMarks(lecturerToken, "SPC2401");
        assertTrue(gradeService.awaitNotifications(Duration.ofSeconds(5)));

        assertNull(notification.get());
    }

    @Test
    void shouldRejectInvalidSession() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.submitMark(
                        "invalid-token", "19675", "SPC2401", 75
                )
        );
    }
}
