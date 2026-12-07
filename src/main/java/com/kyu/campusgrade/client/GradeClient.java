package com.kyu.campusgrade.client;

import com.kyu.campusgrade.common.FailureLog;
import com.kyu.campusgrade.common.GradeValidator;
import com.kyu.campusgrade.model.SubmitMarkRequest;

import java.rmi.RemoteException;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.UUID;

// Administrator and lecturer client.
public class GradeClient {

    public static void main(String[] args) {

        RemoteSession session = RemoteSession.fromConfig(args);
        FailureLog.toFile("logs/client.log");
        Scanner input = new Scanner(System.in);

        try (session) {
            System.out.println("\n===== USER LOGIN =====");
            session.login(prompt(input, "Username: "), prompt(input, "Password: "));
            System.out.println("Login successful.");
            runMenu(input, session);

        } catch (NoSuchElementException e) {
            System.out.println("\nInput closed.");

        } catch (SecurityException | IllegalArgumentException e) {
            System.out.println("Login failed: " + e.getMessage());

        } catch (RemoteException e) {
            System.err.println("Cannot reach the server: " + e.getMessage());
        }

        System.out.println("Client disconnected.");
    }

    private static String prompt(Scanner input, String text) {
        System.out.print(text);
        System.out.flush();
        return input.nextLine().trim();
    }

    private static void runMenu(Scanner input, RemoteSession session) {

        while (true) {
            displayMenu();
            String choice = prompt(input, "Choose an option: ");

            try {
                switch (choice) {
                    case "1" -> submitStudentMark(input, session);
                    case "2" -> retrieveStudentMark(input, session);
                    case "3" -> publishUnitMarks(input, session);
                    case "4" -> {
                        return;
                    }
                    default -> System.out.println("Invalid option. Choose 1 to 4.");
                }

            } catch (NumberFormatException e) {
                System.out.println("Please enter a valid whole number.");

            } catch (IllegalArgumentException e) {
                System.out.println("Validation error: " + e.getMessage());

            } catch (SecurityException e) {
                System.out.println("Access denied: " + e.getMessage());

            } catch (RemoteException e) {
                System.out.println("Remote service error: " + e.getMessage());
            }
        }
    }

    private static void displayMenu() {
        System.out.println("\n===== KYU CAMPUS GRADE CLIENT =====");
        System.out.println("1. Submit student mark");
        System.out.println("2. Retrieve student mark");
        System.out.println("3. Publish unit marks");
        System.out.println("4. Exit");
    }

    private static void submitStudentMark(Scanner input, RemoteSession session)
            throws RemoteException {

        String studentId = prompt(input, "Enter student ID: ");
        String unitCode = prompt(input, "Enter unit code: ");
        int mark = Integer.parseInt(prompt(input, "Enter mark (0-100): "));

        GradeValidator.validateSubmission(studentId, unitCode, mark);

        // The same request ID is reused by every retry of this submission.
        SubmitMarkRequest request = new SubmitMarkRequest(
                UUID.randomUUID().toString(), studentId, unitCode, mark);

        boolean applied = session.call((service, token) -> service.submitMark(token, request));

        System.out.println(applied
                ? "Mark submitted successfully."
                : "Mark was already recorded by an earlier attempt.");
    }

    private static void retrieveStudentMark(Scanner input, RemoteSession session)
            throws RemoteException {

        String studentId = prompt(input, "Enter student ID: ");
        String unitCode = prompt(input, "Enter unit code: ");

        GradeValidator.validateStudentId(studentId);
        GradeValidator.validateUnitCode(unitCode);

        int mark = session.call((service, token) ->
                service.getMark(token, studentId, unitCode));

        System.out.println("Student mark: " + mark);
    }

    private static void publishUnitMarks(Scanner input, RemoteSession session)
            throws RemoteException {

        String unitCode = prompt(input, "Enter unit code to publish: ");

        GradeValidator.validateUnitCode(unitCode);

        String requestId = UUID.randomUUID().toString();

        boolean applied = session.call((service, token) ->
                service.publishMarks(token, unitCode, requestId));

        System.out.println((applied
                ? "Marks published successfully for "
                : "Already published by an earlier attempt: ")
                + unitCode);
    }
}
