package com.kyu.campusgrade.client;

import com.kyu.campusgrade.common.AppConfig;
import com.kyu.campusgrade.common.FailureLog;
import com.kyu.campusgrade.common.GradeConstants;
import com.kyu.campusgrade.interfaces.GradeService;

import java.rmi.ConnectException;
import java.rmi.ConnectIOException;
import java.rmi.MarshalException;
import java.rmi.NoSuchObjectException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.ServerException;
import java.rmi.UnmarshalException;
import java.rmi.registry.LocateRegistry;

// A connection that times out and retries.
// Callers must only pass operations that are safe to repeat: reads, or writes
// that carry the same request ID on every attempt.
public final class RemoteSession implements AutoCloseable {

    @FunctionalInterface
    public interface Operation<T> {
        T run(GradeService service, String sessionToken) throws RemoteException;
    }

    public static final int MAX_ATTEMPTS = 3;

    private final String host;
    private final int port;

    private GradeService service;
    private String token;

    public RemoteSession(String host, int port) {
        this.host = host;
        this.port = port;
    }

    // Apply RMI settings; call once at the very start of a client's main().
    public static RemoteSession fromConfig(String[] args) {

        String host = args.length > 0
                ? args[0]
                : AppConfig.get("KYU_RMI_HOST", GradeConstants.DEFAULT_HOST);

        int port = AppConfig.getInt(
                "KYU_RMI_PORT", GradeConstants.DEFAULT_REGISTRY_PORT, 1, 65535);

        int timeout = AppConfig.getInt("KYU_TIMEOUT_MS", 5000, 100, 600000);

        // Give up waiting for a reply after this long.
        AppConfig.defaultSystemProperty(
                "sun.rmi.transport.tcp.responseTimeout", Integer.toString(timeout));

        // The address the server uses to call this client back.
        AppConfig.find("KYU_CLIENT_HOSTNAME").ifPresentOrElse(
                name -> System.setProperty("java.rmi.server.hostname", name),
                () -> {
                    if (host.equals("localhost") || host.startsWith("127.")) {
                        AppConfig.defaultSystemProperty(
                                "java.rmi.server.hostname", GradeConstants.DEFAULT_HOST);
                    }
                });

        return new RemoteSession(host, port);
    }

    public void login(String user, String secret) throws RemoteException {

        String newToken = attempt((remote, ignored) -> remote.login(user, secret));

        synchronized (this) {
            token = newToken;
        }
    }

    public <T> T call(Operation<T> operation) throws RemoteException {
        return attempt(operation);
    }

    public void logout() {

        GradeService remote;
        String current;

        synchronized (this) {
            remote = service;
            current = token;
            token = null;
        }

        if (remote != null && current != null) {
            try {
                remote.logout(current);
            } catch (RemoteException e) {
                FailureLog.warn("Could not close the session: " + e.getClass().getSimpleName());
            }
        }
    }

    @Override
    public void close() {
        logout();
    }

    private <T> T attempt(Operation<T> operation) throws RemoteException {

        RemoteException lastFailure = null;

        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                GradeService remote = connect();
                return operation.run(remote, currentToken());

            } catch (RemoteException e) {
                RemoteException cause = unwrap(e);

                if (!isTransient(cause)) {
                    throw cause;
                }

                lastFailure = cause;
                FailureLog.warn("Attempt " + attempt + " of " + MAX_ATTEMPTS + " failed: "
                        + cause.getClass().getSimpleName());

                forgetService();
                pause(500L * attempt);
            }
        }

        throw new RemoteException(
                "The server did not answer after " + MAX_ATTEMPTS
                        + " attempts. The outcome of the request is unknown.", lastFailure);
    }

    private synchronized GradeService connect() throws RemoteException {

        if (service == null) {
            try {
                service = (GradeService) LocateRegistry.getRegistry(host, port)
                        .lookup(GradeConstants.SERVICE_NAME);
            } catch (NotBoundException e) {
                throw new ConnectException("GradeService is not registered yet.");
            }
        }

        return service;
    }

    private synchronized String currentToken() {
        return token;
    }

    private synchronized void forgetService() {
        service = null;
    }

    // RMI wraps a server-side RemoteException inside a ServerException.
    private static RemoteException unwrap(RemoteException e) {
        return e instanceof ServerException && e.detail instanceof RemoteException inner
                ? inner
                : e;
    }

    private static boolean isTransient(RemoteException e) {
        return e instanceof ConnectException
                || e instanceof ConnectIOException
                || e instanceof MarshalException
                || e instanceof UnmarshalException
                || e instanceof NoSuchObjectException
                || e.getCause() instanceof java.net.SocketTimeoutException;
    }

    private static void pause(long millis) throws RemoteException {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RemoteException("Interrupted while retrying.", e);
        }
    }
}
