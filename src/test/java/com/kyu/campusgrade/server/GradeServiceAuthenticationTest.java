
package com.kyu.campusgrade.server;

import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserRole;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.rmi.server.UnicastRemoteObject;

import static org.junit.jupiter.api.Assertions.*;

// Tests authentication through the remote grading service.
class GradeServiceAuthenticationTest {

    private GradeServiceImpl gradeService;
    private AuthenticationService authenticationService;

    @BeforeEach
    void setUp() throws Exception {
        authenticationService = new AuthenticationService();

        authenticationService.registerUser(
                "admin",
                "AdminPass123",
                UserRole.ADMIN,
                null
        );

        authenticationService.registerUser(
                "student",
                "StudentPass123",
                UserRole.STUDENT,
                "19675"
        );

        gradeService = new GradeServiceImpl(
                new MarkStore(),
                authenticationService
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        if (gradeService != null) {
            UnicastRemoteObject.unexportObject(gradeService, true);
        }
    }

    @Test
    void shouldLoginWithCorrectCredentials() throws Exception {
        String token = gradeService.login("admin", "AdminPass123");

        assertNotNull(token);
        assertFalse(token.isBlank());
    }

    @Test
    void shouldRejectIncorrectPassword() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.login("admin", "WrongPassword123")
        );
    }

    @Test
    void shouldRejectUnknownUsername() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.login("unknown", "Password123")
        );
    }

    @Test
    void shouldLogoutSuccessfully() throws Exception {
        String token = gradeService.login("admin", "AdminPass123");

        assertDoesNotThrow(() -> gradeService.logout(token));

        assertThrows(
                SecurityException.class,
                () -> gradeService.submitMark(
                        token, "19675", "SPC2401", 75
                )
        );
    }

    @Test
    void shouldRejectInvalidSessionToken() {
        assertThrows(
                SecurityException.class,
                () -> gradeService.submitMark(
                        "invalid-session", "19675", "SPC2401", 75
                )
        );
    }

    @Test
    void shouldAllowStudentToLogin() throws Exception {
        String token = gradeService.login(
                "student",
                "StudentPass123"
        );

        assertNotNull(token);
    }
}
