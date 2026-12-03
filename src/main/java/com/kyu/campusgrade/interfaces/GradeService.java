package com.kyu.campusgrade.interfaces;

import com.kyu.campusgrade.model.SubmitMarkRequest;

import java.rmi.Remote;
import java.rmi.RemoteException;

// Main authenticated remote interface for KYU Campus Grade.
public interface GradeService extends Remote {

    // Authenticate a user and create a session.
    String login(String username, String password)
            throws RemoteException;

    // End an authenticated session.
    void logout(String sessionToken)
            throws RemoteException;

    // Submit a student's mark.
    void submitMark(
            String sessionToken,
            String studentId,
            String unitCode,
            int mark
    ) throws RemoteException;

    // Retrieve a student's mark.
    int getMark(
            String sessionToken,
            String studentId,
            String unitCode
    ) throws RemoteException;

    // Publish marks for a particular unit.
    void publishMarks(
            String sessionToken,
            String unitCode
    ) throws RemoteException;

    // Subscribe a student to publication notifications (leased).
    void subscribe(
            String sessionToken,
            String studentId,
            StudentListener listener
    ) throws RemoteException;

    // Unsubscribe a student from notifications.
    void unsubscribe(
            String sessionToken,
            String studentId
    ) throws RemoteException;

    // Submit with a request ID so that a retried call is applied only once.
    // Returns false when the server had already applied this request.
    boolean submitMark(
            String sessionToken,
            SubmitMarkRequest request
    ) throws RemoteException;

    // Publish with a request ID so that a retry does not notify twice.
    // Returns false when the server had already handled this request.
    boolean publishMarks(
            String sessionToken,
            String unitCode,
            String requestId
    ) throws RemoteException;
}
