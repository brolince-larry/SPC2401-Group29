
package com.kyu.campusgrade.security;

// Enforces role-based access permissions.
public final class AuthorizationService {

    private AuthorizationService() {
        // Prevent object creation.
    }

    // Check whether a user can submit marks.
    public static void requireMarkSubmissionPermission(
            UserAccount account
    ) {

        requireAuthenticated(account);

        if (account.getRole() != UserRole.ADMIN
                && account.getRole() != UserRole.LECTURER) {

            throw new SecurityException(
                    "You are not authorized to submit marks."
            );
        }
    }

    // Check whether a user can retrieve a student's marks.
    public static void requireMarkRetrievalPermission(
            UserAccount account,
            String requestedStudentId
    ) {

        requireAuthenticated(account);

        if (account.getRole() == UserRole.ADMIN
                || account.getRole() == UserRole.LECTURER) {
            return;
        }

        if (account.getRole() == UserRole.STUDENT
                && account.getStudentId() != null
                && account.getStudentId().equals(requestedStudentId)) {
            return;
        }

        throw new SecurityException(
                "You are not authorized to view these marks."
        );
    }

    // Check whether a user can publish marks.
    public static void requirePublishPermission(
            UserAccount account
    ) {

        requireAuthenticated(account);

        if (account.getRole() != UserRole.ADMIN
                && account.getRole() != UserRole.LECTURER) {

            throw new SecurityException(
                    "You are not authorized to publish marks."
            );
        }
    }

    // Check whether a user can subscribe to notifications.
    public static void requireNotificationPermission(
            UserAccount account,
            String requestedStudentId
    ) {

        requireAuthenticated(account);

        if (account.getRole() == UserRole.ADMIN
                || account.getRole() == UserRole.LECTURER) {
            return;
        }

        if (account.getRole() == UserRole.STUDENT
                && account.getStudentId() != null
                && account.getStudentId().equals(requestedStudentId)) {
            return;
        }

        throw new SecurityException(
                "You are not authorized to subscribe for this student."
        );
    }

    // Ensure the account is authenticated.
    private static void requireAuthenticated(UserAccount account) {

        if (account == null) {
            throw new SecurityException(
                    "Authentication is required."
            );
        }
    }
}
