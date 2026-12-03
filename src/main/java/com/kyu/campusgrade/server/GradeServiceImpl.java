package com.kyu.campusgrade.server;

import com.kyu.campusgrade.common.FailureLog;
import com.kyu.campusgrade.common.GradeValidator;
import com.kyu.campusgrade.interfaces.GradeService;
import com.kyu.campusgrade.interfaces.StudentListener;
import com.kyu.campusgrade.model.MarkRecord;
import com.kyu.campusgrade.model.SubmitMarkRequest;
import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.AuthorizationService;
import com.kyu.campusgrade.security.UserAccount;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.Duration;
import java.util.UUID;

// Implements the authenticated remote grading service.
// RMI calls this object from many threads at once; all shared state lives in
// thread-safe collaborators, so no method needs to be synchronized.
public class GradeServiceImpl extends UnicastRemoteObject implements GradeService {

    private static final long serialVersionUID = 1L;

    private final transient MarkStore markStore;
    private final transient AuthenticationService authenticationService;
    private final transient NotificationService notifications;

    public GradeServiceImpl() throws RemoteException {
        this(new MarkStore(), new AuthenticationService());
    }

    public GradeServiceImpl(
            MarkStore markStore,
            AuthenticationService authenticationService
    ) throws RemoteException {
        this(markStore, authenticationService, new NotificationService(), 0);
    }

    public GradeServiceImpl(
            MarkStore markStore,
            AuthenticationService authenticationService,
            NotificationService notifications,
            int port
    ) throws RemoteException {
        super(port);

        if (markStore == null || authenticationService == null
                || notifications == null) {
            throw new IllegalArgumentException(
                    "Mark store and authentication service are required."
            );
        }

        this.markStore = markStore;
        this.authenticationService = authenticationService;
        this.notifications = notifications;
    }

    // Authenticate a user and create a session.
    @Override
    public String login(String username, String password)
            throws RemoteException {

        try {
            return authenticationService.login(username, password);
        } catch (SecurityException e) {
            FailureLog.warn("Failed login for user '" + username + "'");
            throw e;
        }
    }

    // End an authenticated session.
    @Override
    public void logout(String sessionToken) throws RemoteException {

        authenticationService.logout(sessionToken);
    }

    // Submit a mark without retry protection.
    @Override
    public void submitMark(
            String sessionToken,
            String studentId,
            String unitCode,
            int mark
    ) throws RemoteException {

        submitMark(sessionToken, new SubmitMarkRequest(
                UUID.randomUUID().toString(), studentId, unitCode, mark
        ));
    }

    // Submit a mark; the request ID makes retries harmless.
    @Override
    public boolean submitMark(String sessionToken, SubmitMarkRequest request)
            throws RemoteException {

        UserAccount account = authenticate(sessionToken);
        authorize(account, () ->
                AuthorizationService.requireMarkSubmissionPermission(account));

        if (request == null) {
            throw new IllegalArgumentException("Submission cannot be null.");
        }

        GradeValidator.validateRequestId(request.getRequestId());
        GradeValidator.validateSubmission(
                request.getStudentId(), request.getUnitCode(), request.getMark());

        return markStore.saveMarkOnce(
                account.getUsername() + ":" + request.getRequestId(),
                request.getStudentId(),
                request.getUnitCode(),
                request.getMark()
        );
    }

    // Retrieve a mark after checking the user's permissions.
    @Override
    public int getMark(
            String sessionToken,
            String studentId,
            String unitCode
    ) throws RemoteException {

        UserAccount account = authenticate(sessionToken);

        authorize(account, () ->
                AuthorizationService.requireMarkRetrievalPermission(account, studentId));

        GradeValidator.validateStudentId(studentId);
        GradeValidator.validateUnitCode(unitCode);

        MarkRecord record = markStore.findMark(studentId, unitCode)
                .orElseThrow(() -> new RemoteException(
                        "Mark not found for this student and unit."
                ));

        return record.getMark();
    }

    // Publish marks without retry protection.
    @Override
    public void publishMarks(
            String sessionToken,
            String unitCode
    ) throws RemoteException {

        publishMarks(sessionToken, unitCode, UUID.randomUUID().toString());
    }

    // Publish marks; callbacks run on the notifier pool, not on this thread.
    @Override
    public boolean publishMarks(
            String sessionToken,
            String unitCode,
            String requestId
    ) throws RemoteException {

        UserAccount account = authenticate(sessionToken);
        authorize(account, () ->
                AuthorizationService.requirePublishPermission(account));

        GradeValidator.validateUnitCode(unitCode);
        GradeValidator.validateRequestId(requestId);

        boolean applied = markStore.publishOnce(
                account.getUsername() + ":" + requestId, unitCode);

        if (applied) {
            int queued = notifications.publish(unitCode);
            FailureLog.info("Published " + unitCode + "; notifications queued: " + queued);
        }

        return applied;
    }

    // Subscribe a student, or renew the lease.
    @Override
    public void subscribe(
            String sessionToken,
            String studentId,
            StudentListener listener
    ) throws RemoteException {

        requireSubscriptionPermission(sessionToken, studentId);

        if (listener == null) {
            throw new RemoteException("Student listener cannot be null.");
        }

        GradeValidator.validateStudentId(studentId);
        notifications.subscribe(studentId, listener);
    }

    // Unsubscribe a student from notifications.
    @Override
    public void unsubscribe(
            String sessionToken,
            String studentId
    ) throws RemoteException {

        requireSubscriptionPermission(sessionToken, studentId);
        GradeValidator.validateStudentId(studentId);
        notifications.unsubscribe(studentId);
    }

    // Wait for queued callbacks (used by tests and orderly shutdown).
    public boolean awaitNotifications(Duration timeout) throws InterruptedException {
        return notifications.awaitIdle(timeout);
    }

    // Unexport the object and stop the notifier pool.
    public void close() {
        try {
            UnicastRemoteObject.unexportObject(this, true);
        } catch (RemoteException e) {
            FailureLog.warn("Service was already unexported.");
        }
        notifications.close();
    }

    private void requireSubscriptionPermission(String sessionToken, String studentId) {

        UserAccount account = authenticate(sessionToken);
        authorize(account, () ->
                AuthorizationService.requireNotificationPermission(account, studentId));
    }

    private UserAccount authenticate(String sessionToken) {
        return authenticationService.authenticateSession(sessionToken);
    }

    private static void authorize(UserAccount account, Runnable check) {
        try {
            check.run();
        } catch (SecurityException e) {
            FailureLog.warn("Access denied for user '" + account.getUsername()
                    + "': " + e.getMessage());
            throw e;
        }
    }
}
