package com.kyu.campusgrade.notification;

import com.kyu.campusgrade.client.RemoteSession;
import com.kyu.campusgrade.common.AppConfig;
import com.kyu.campusgrade.common.FailureLog;
import com.kyu.campusgrade.common.GradeValidator;
import com.kyu.campusgrade.interfaces.StudentListener;

import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

// Student client: subscribes, views marks and receives publication callbacks.
public class StudentNotificationClient extends UnicastRemoteObject
        implements StudentListener {

    private static final long serialVersionUID = 1L;

    private final String studentId;
    private final transient RemoteSession session;
    private transient volatile boolean subscribed;

    public StudentNotificationClient(String studentId, RemoteSession session)
            throws RemoteException {
        super();
        this.studentId = studentId;
        this.session = session;
    }

    // Callback from the server. Calling getMark from here is safe because the
    // server holds no lock while it notifies.
    @Override
    public void markPublished(String unitCode) throws RemoteException {

        System.out.println("\n====================================");
        System.out.println("MARK PUBLICATION NOTIFICATION");
        System.out.println("Received at: "
                + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS")));
        System.out.println("Student ID: " + studentId);
        System.out.println("Unit Code: " + unitCode);
        System.out.println(describeMark(unitCode));
        System.out.println("====================================");
    }

    private String describeMark(String unitCode) {
        try {
            int mark = session.call((service, token) ->
                    service.getMark(token, studentId, unitCode));
            return "Your mark: " + mark;
        } catch (RemoteException e) {
            return "No mark to show: " + e.getMessage();
        } catch (SecurityException e) {
            return "Could not read the mark: " + e.getMessage();
        }
    }

    private void subscribe() throws RemoteException {
        session.call((service, token) -> {
            service.subscribe(token, studentId, this);
            return null;
        });
        subscribed = true;
    }

    private void unsubscribe() throws RemoteException {
        session.call((service, token) -> {
            service.unsubscribe(token, studentId);
            return null;
        });
        subscribed = false;
    }

    // Renew the lease while subscribed.
    private void renewLease() {
        if (subscribed) {
            try {
                subscribe();
            } catch (RemoteException | RuntimeException e) {
                FailureLog.warn("Lease renewal failed: " + e.getMessage());
            }
        }
    }

    public static void main(String[] args) {

        RemoteSession session = RemoteSession.fromConfig(args);
        FailureLog.toFile("logs/student-client.log");
        Scanner input = new Scanner(System.in);
        ScheduledExecutorService renewals = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "lease-renewal");
            thread.setDaemon(true);
            return thread;
        });
        StudentNotificationClient client = null;

        try (session) {
            System.out.println("===== STUDENT LOGIN =====");
            session.login(prompt(input, "Username: "), prompt(input, "Password: "));

            String studentId = prompt(input, "Enter your student ID: ");
            GradeValidator.validateStudentId(studentId);

            client = new StudentNotificationClient(studentId, session);
            System.out.println("Login successful.");

            int renewSeconds = AppConfig.getInt("KYU_RENEW_SECONDS", 60, 1, 1500);
            renewals.scheduleWithFixedDelay(
                    client::renewLease, renewSeconds, renewSeconds, TimeUnit.SECONDS);

            client.runMenu(input);

        } catch (NoSuchElementException e) {
            System.out.println("\nInput closed.");

        } catch (SecurityException e) {
            System.err.println("Access denied: " + e.getMessage());

        } catch (RemoteException | IllegalArgumentException | IllegalStateException e) {
            System.err.println("Notification client error: " + e.getMessage());

        } finally {
            renewals.shutdownNow();

            if (client != null) {
                try {
                    UnicastRemoteObject.unexportObject(client, true);
                } catch (NoSuchObjectException e) {
                    FailureLog.warn("Listener was already closed.");
                }
            }
        }

        System.out.println("Student client closed.");
    }

    private void runMenu(Scanner input) {

        while (true) {
            System.out.println("\n===== STUDENT MENU =====");
            System.out.println("1. Subscribe to publications");
            System.out.println("2. Unsubscribe");
            System.out.println("3. View my mark");
            System.out.println("4. Logout and exit");

            String choice = prompt(input, "Choose an option: ");

            try {
                switch (choice) {
                    case "1" -> {
                        subscribe();
                        System.out.println("Subscribed.");
                    }
                    case "2" -> {
                        unsubscribe();
                        System.out.println("Unsubscribed.");
                    }
                    case "3" -> {
                        String unit = prompt(input, "Enter unit code: ");
                        GradeValidator.validateUnitCode(unit);
                        System.out.println(describeMark(unit));
                    }
                    case "4" -> {
                        if (subscribed) {
                            unsubscribe();
                        }
                        return;
                    }
                    default -> System.out.println("Invalid option. Choose 1 to 4.");
                }

            } catch (IllegalArgumentException e) {
                System.out.println("Validation error: " + e.getMessage());

            } catch (SecurityException e) {
                System.out.println("Access denied: " + e.getMessage());

            } catch (RemoteException e) {
                System.out.println("Remote service error: " + e.getMessage());
            }
        }
    }

    private static String prompt(Scanner input, String text) {
        System.out.print(text);
        System.out.flush();
        return input.nextLine().trim();
    }
}
