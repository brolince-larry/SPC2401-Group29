
package com.kyu.campusgrade.server;

import com.kyu.campusgrade.security.AuthorizationService;
import com.kyu.campusgrade.security.UserAccount;
import com.kyu.campusgrade.security.UserRole;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Tests role-based access control.
class AuthorizationServiceTest {

    private final UserAccount admin = new UserAccount(
            "admin",
            "hash",
            UserRole.ADMIN,
            null
    );

    private final UserAccount lecturer = new UserAccount(
            "lecturer",
            "hash",
            UserRole.LECTURER,
            null
    );

    private final UserAccount student = new UserAccount(
            "student",
            "hash",
            UserRole.STUDENT,
            "19675"
    );

    // Test that administrators can submit marks.
    @Test
    void adminCanSubmitMarks() {

        assertDoesNotThrow(
                () -> AuthorizationService
                        .requireMarkSubmissionPermission(admin)
        );
    }

    // Test that lecturers can submit marks.
    @Test
    void lecturerCanSubmitMarks() {

        assertDoesNotThrow(
                () -> AuthorizationService
                        .requireMarkSubmissionPermission(lecturer)
        );
    }

    // Test that students cannot submit marks.
    @Test
    void studentCannotSubmitMarks() {

        assertThrows(
                SecurityException.class,
                () -> AuthorizationService
                        .requireMarkSubmissionPermission(student)
        );
    }

    // Test that students can retrieve their own marks.
    @Test
    void studentCanRetrieveOwnMarks() {

        assertDoesNotThrow(
                () -> AuthorizationService
                        .requireMarkRetrievalPermission(student, "19675")
        );
    }

    // Test that students cannot retrieve another student's marks.
    @Test
    void studentCannotRetrieveAnotherStudentsMarks() {

        assertThrows(
                SecurityException.class,
                () -> AuthorizationService
                        .requireMarkRetrievalPermission(student, "20001")
        );
    }

    // Test that lecturers can publish marks.
    @Test
    void lecturerCanPublishMarks() {

        assertDoesNotThrow(
                () -> AuthorizationService
                        .requirePublishPermission(lecturer)
        );
    }

    // Test that students cannot publish marks.
    @Test
    void studentCannotPublishMarks() {

        assertThrows(
                SecurityException.class,
                () -> AuthorizationService
                        .requirePublishPermission(student)
        );
    }

    // Test that students can subscribe to their own notifications.
    @Test
    void studentCanSubscribeToOwnNotifications() {

        assertDoesNotThrow(
                () -> AuthorizationService
                        .requireNotificationPermission(student, "19675")
        );
    }

    // Test that students cannot subscribe for another student.
    @Test
    void studentCannotSubscribeForAnotherStudent() {

        assertThrows(
                SecurityException.class,
                () -> AuthorizationService
                        .requireNotificationPermission(student, "20001")
        );
    }

    // Test that unauthenticated users cannot submit marks.
    @Test
    void unauthenticatedUserCannotSubmitMarks() {

        assertThrows(
                SecurityException.class,
                () -> AuthorizationService
                        .requireMarkSubmissionPermission(null)
        );
    }
}
