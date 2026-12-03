
package com.kyu.campusgrade.model;

import java.io.Serializable;


//   Represents a mark submission request.

//   The request ID helps the server identify
// duplicate submissions during retries.
 
public class SubmitMarkRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String requestId;
    private final String studentId;
    private final String unitCode;
    private final int mark;

    public SubmitMarkRequest(
            String requestId,
            String studentId,
            String unitCode,
            int mark) {

        this.requestId = requestId;
        this.studentId = studentId;
        this.unitCode = unitCode;
        this.mark = mark;
    }

    public String getRequestId() {
        return requestId;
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
}
