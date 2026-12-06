
package com.kyu.campusgrade.common;

public final class GradeValidator {

    private GradeValidator() {
        // Prevent object creation
    }

    public static void validateStudentId(String studentId) {

        if (studentId == null || studentId.isBlank()) {
            throw new IllegalArgumentException(
                    "Student ID cannot be empty."
            );
        }
    }

    public static void validateUnitCode(String unitCode) {

        if (unitCode == null || unitCode.isBlank()) {
            throw new IllegalArgumentException(
                    "Unit code cannot be empty."
            );
        }
    }

    public static void validateMark(int mark) {

        if (mark < GradeConstants.MIN_MARK ||
                mark > GradeConstants.MAX_MARK) {

            throw new IllegalArgumentException(
                    "Mark must be between 0 and 100."
            );
        }
    }

    // The request ID lets the server recognise a retried call.
    public static void validateRequestId(String requestId) {

        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException(
                    "Request ID cannot be empty."
            );
        }
    }

    public static void validateSubmission(
            String studentId,
            String unitCode,
            int mark) {

        validateStudentId(studentId);
        validateUnitCode(unitCode);
        validateMark(mark);
    }
}
