
package com.kyu.campusgrade.security;

import java.io.Serializable;

// Represents an authenticated system user.
public class UserAccount implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String username;
    private final String passwordHash;
    private final UserRole role;
    private final String studentId;

    public UserAccount(
            String username,
            String passwordHash,
            UserRole role,
            String studentId
    ) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.studentId = studentId;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public String getStudentId() {
        return studentId;
    }
}
