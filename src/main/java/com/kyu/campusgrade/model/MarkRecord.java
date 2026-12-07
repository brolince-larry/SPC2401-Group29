

package com.kyu.campusgrade.model;

import java.io.Serializable;
import java.time.Instant;


//  Represents a student's mark for a particular unit.
 
//   This object can be serialized and transferred
//   between Java RMI processes.
 
public class MarkRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String studentId;
    private final String unitCode;
    private final int mark;
    private final Instant submittedAt;

    public MarkRecord(
            String studentId,
            String unitCode,
            int mark,
            Instant submittedAt) {

        this.studentId = studentId;
        this.unitCode = unitCode;
        this.mark = mark;
        this.submittedAt = submittedAt;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public int getMark() {
        return mark;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }
}
