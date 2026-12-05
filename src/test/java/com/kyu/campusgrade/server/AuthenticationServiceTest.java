
package com.kyu.campusgrade.server;

import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserAccount;
import com.kyu.campusgrade.security.UserRole;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Tests user authentication and session management.
class AuthenticationServiceTest {

    private AuthenticationService authenticationService;

    @BeforeEach
    void setUp() {
        authenticationService = new AuthenticationService();
    }

    // Test successful user registration.
    @Test
    void shouldRegisterUser() {

        authenticationService.registerUser(
                "lecturer1",
                "SecurePass123",
                UserRole.LECTURER,
                null
        );

        assertTrue(authenticationService.userExists("lecturer1"));
        assertEquals(1, authenticationService.getUserCount());
    }

    // Test successful login.
    @Test
    void shouldLoginWithCorrectCredentials() {

        authenticationService.registerUser(
                "lecturer1",
                "SecurePass123",
                UserRole.LECTURER,
                null
        );

        String token = authenticationService.login(
                "lecturer1",
                "SecurePass123"
        );

        assertNotNull(token);
        assertFalse(token.isBlank());
    }

    // Test rejection of an incorrect password.
    @Test
    void shouldRejectIncorrectPassword() {

        authenticationService.registerUser(
                "lecturer1",
                "SecurePass123",
                UserRole.LECTURER,
                null
        );

        assertThrows(
                SecurityException.class,
                () -> authenticationService.login(
                        "lecturer1",
                        "WrongPassword"
                )
        );
    }

    // Test rejection of an unknown username.
    @Test
    void shouldRejectUnknownUser() {

        assertThrows(
                SecurityException.class,
                () -> authenticationService.login(
                        "unknown",
                        "SecurePass123"
                )
        );
    }

    // Test rejection of duplicate usernames.
    @Test
    void shouldRejectDuplicateUsername() {

        authenticationService.registerUser(
                "lecturer1",
                "SecurePass123",
                UserRole.LECTURER,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> authenticationService.registerUser(
                        "lecturer1",
                        "AnotherPass123",
                        UserRole.LECTURER,
                        null
                )
        );
    }

    // Test rejection of short passwords.
    @Test
    void shouldRejectShortPassword() {

        assertThrows(
                IllegalArgumentException.class,
                () -> authenticationService.registerUser(
                        "lecturer1",
                        "short",
                        UserRole.LECTURER,
                        null
                )
        );
    }

    // Test that a student must have a student ID.
    @Test
    void shouldRequireStudentId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> authenticationService.registerUser(
                        "student1",
                        "SecurePass123",
                        UserRole.STUDENT,
                        null
                )
        );
    }

    // Test successful session authentication.
    @Test
    void shouldAuthenticateValidSession() {

        authenticationService.registerUser(
                "student1",
                "SecurePass123",
                UserRole.STUDENT,
                "19675"
        );

        String token = authenticationService.login(
                "student1",
                "SecurePass123"
        );

        UserAccount account =
                authenticationService.authenticateSession(token);

        assertEquals("student1", account.getUsername());
        assertEquals(UserRole.STUDENT, account.getRole());
        assertEquals("19675", account.getStudentId());
    }

    // Test logout invalidates the session.
    @Test
    void shouldInvalidateSessionAfterLogout() {

        authenticationService.registerUser(
                "lecturer1",
                "SecurePass123",
                UserRole.LECTURER,
                null
        );

        String token = authenticationService.login(
                "lecturer1",
                "SecurePass123"
        );

        authenticationService.logout(token);

        assertThrows(
                SecurityException.class,
                () -> authenticationService.authenticateSession(token)
        );
    }

    // Test rejection of an invalid session token.
    @Test
    void shouldRejectInvalidSession() {

        assertThrows(
                SecurityException.class,
                () -> authenticationService.authenticateSession(
                        "invalid-token"
                )
        );
    }
}
