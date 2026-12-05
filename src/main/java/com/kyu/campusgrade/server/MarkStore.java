
package com.kyu.campusgrade.server;

import com.kyu.campusgrade.common.GradeValidator;
import com.kyu.campusgrade.model.MarkRecord;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

// Thread-safe in-memory storage for student marks.
public class MarkStore {

    private final ConcurrentHashMap<String, ConcurrentHashMap<String, MarkRecord>> marks =
            new ConcurrentHashMap<>();

    // Request key to a description of what it did, for duplicate detection.
    private final ConcurrentHashMap<String, String> processedRequests =
            new ConcurrentHashMap<>();

    // Save or update a student's mark.
    public MarkRecord saveMark(String studentId, String unitCode, int mark) {

        GradeValidator.validateSubmission(studentId, unitCode, mark);

        MarkRecord record = new MarkRecord(
                studentId,
                unitCode,
                mark,
                Instant.now()
        );

        marks.computeIfAbsent(studentId, key -> new ConcurrentHashMap<>())
                .put(unitCode, record);

        return record;
    }

    // Find a student's mark for a specific unit.
    public Optional<MarkRecord> findMark(String studentId, String unitCode) {

        ConcurrentHashMap<String, MarkRecord> studentMarks = marks.get(studentId);

        if (studentMarks == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(studentMarks.get(unitCode));
    }

    // Check whether a student has any recorded marks.
    public boolean hasStudent(String studentId) {
        return marks.containsKey(studentId);
    }

    // Count students with recorded marks.
    public int getStudentCount() {
        return marks.size();
    }

    // Count all stored marks.
    public int getMarkCount() {
        return marks.values().stream()
                .mapToInt(ConcurrentHashMap::size)
                .sum();
    }

    // Count the stored marks of one student.
    public int getMarkCount(String studentId) {

        GradeValidator.validateStudentId(studentId);

        ConcurrentHashMap<String, MarkRecord> studentMarks = marks.get(studentId);

        return studentMarks == null ? 0 : studentMarks.size();
    }

    // Check whether a mark exists.
    public boolean hasMark(String studentId, String unitCode) {
        return findMark(studentId, unitCode).isPresent();
    }

    // Apply a submission at most once per request key.
    // Returns false for a duplicate of an already applied request.
    public boolean saveMarkOnce(
            String requestKey,
            String studentId,
            String unitCode,
            int mark
    ) {

        return applyOnce(requestKey, "MARK " + studentId + " " + unitCode + " " + mark,
                () -> saveMark(studentId, unitCode, mark));
    }

    // Record a publication at most once per request key.
    public boolean publishOnce(String requestKey, String unitCode) {
        return applyOnce(requestKey, "PUBLISH " + unitCode, () -> { });
    }

    // compute() locks the key, so two copies of a request cannot both apply.
    private boolean applyOnce(String requestKey, String description, Runnable action) {

        AtomicBoolean applied = new AtomicBoolean();

        String stored = processedRequests.compute(requestKey, (key, existing) -> {
            if (existing != null) {
                return existing;
            }
            action.run();
            applied.set(true);
            return description;
        });

        if (!stored.equals(description)) {
            throw new IllegalArgumentException(
                    "Request ID was already used for a different operation."
            );
        }

        return applied.get();
    }
}
