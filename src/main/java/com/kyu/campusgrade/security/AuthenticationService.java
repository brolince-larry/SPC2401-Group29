
package com.kyu.campusgrade.security;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// Handles user registration, login and session management.
public class AuthenticationService {

    private final Map<String, UserAccount> users;
    private final Map<String, UserAccount> activeSessions;

    public AuthenticationService() {
        this.users = new ConcurrentHashMap<>();
        this.activeSessions = new ConcurrentHashMap<>();
    }

    // Register a new system user.
    public void registerUser(
            String username,
            String password,
            UserRole role,
            String studentId
    ) {

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username cannot be empty."
            );
        }

        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException(
                    "Password must contain at least 8 characters."
            );
        }

        if (role == null) {
            throw new IllegalArgumentException(
                    "User role cannot be empty."
            );
        }

        if (role == UserRole.STUDENT
                && (studentId == null || studentId.isBlank())) {
            throw new IllegalArgumentException(
                    "Student ID is required for student accounts."
            );
        }

        String normalizedUsername = username.trim().toLowerCase();

        String passwordHash = PasswordHasher.hashPassword(password);

        UserAccount account = new UserAccount(
                normalizedUsername,
                passwordHash,
                role,
                studentId
        );

        UserAccount existing = users.putIfAbsent(
                normalizedUsername,
                account
        );

        if (existing != null) {
            throw new IllegalArgumentException(
                    "Username already exists."
            );
        }
    }

    // Authenticate a user and create a session.
    public String login(String username, String password) {

        if (username == null || username.isBlank()
                || password == null) {
            throw new IllegalArgumentException(
                    "Username and password are required."
            );
        }

        String normalizedUsername = username.trim().toLowerCase();

        UserAccount account = users.get(normalizedUsername);

        if (account == null
                || !PasswordHasher.verifyPassword(
                        password,
                        account.getPasswordHash()
                )) {

            throw new SecurityException(
                    "Invalid username or password."
            );
        }

        String sessionToken = UUID.randomUUID().toString();

        activeSessions.put(sessionToken, account);

        return sessionToken;
    }

    // Retrieve an authenticated user from a session.
    public UserAccount authenticateSession(String sessionToken) {

        if (sessionToken == null || sessionToken.isBlank()) {
            throw new SecurityException(
                    "Authentication required."
            );
        }

        UserAccount account = activeSessions.get(sessionToken);

        if (account == null) {
            throw new SecurityException(
                    "Invalid or expired session."
            );
        }

        return account;
    }

    // End a user's session.
    public void logout(String sessionToken) {

        if (sessionToken == null || sessionToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Session token cannot be empty."
            );
        }

        activeSessions.remove(sessionToken);
    }

    // Check whether a username is registered.
    public boolean userExists(String username) {

        if (username == null || username.isBlank()) {
            return false;
        }

        return users.containsKey(
                username.trim().toLowerCase()
        );
    }

    // Return the number of registered users.
    public int getUserCount() {
        return users.size();
    }
}
