package com.kyu.campusgrade.integration;

import com.kyu.campusgrade.server.GradeServer;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

// Starts the real server and clients in their own JVMs and records their output.
final class Processes implements AutoCloseable {

    static final String PASSWORD = "Integration-Pass-1";
    static final Path LOGS = Path.of("target", "it-logs");

    final int registryPort = freePort();
    final int servicePort = freePort();
    private final List<Child> children = new ArrayList<>();
    private final String scenario;

    Processes(String scenario) {
        this.scenario = scenario;
    }

    final class Child {
        final Process process;
        final Path log;
        private final PrintWriter input;

        Child(Process process, Path log) {
            this.process = process;
            this.log = log;
            this.input = new PrintWriter(process.getOutputStream(), true, StandardCharsets.UTF_8);
        }

        Child send(String... lines) {
            for (String line : lines) {
                input.println(line);
            }
            return this;
        }

        String output() {
            try {
                return Files.readString(log);
            } catch (IOException e) {
                return "";
            }
        }

        int occurrences(String text) {
            return (output().length() - output().replace(text, "").length()) / text.length();
        }

        Child await(String text) throws InterruptedException {
            return await(text, 1);
        }

        Child await(String text, int times) throws InterruptedException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(40);

            while (occurrences(text) < times) {
                if (System.nanoTime() > deadline) {
                    throw new AssertionError("Timed out waiting for '" + text + "' in " + log
                            + ":\n" + output());
                }
                Thread.sleep(50);
            }
            return this;
        }

        void kill() throws InterruptedException {
            process.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
        }
    }

    // Start the server; extra settings override the defaults.
    Child server(String name, Map<String, String> extra) throws Exception {
        java.util.Map<String, String> env = new java.util.HashMap<>(Map.of(
                "KYU_ADMIN_USERNAME", "admin", "KYU_ADMIN_PASSWORD", PASSWORD,
                "KYU_LECTURER_USERNAME", "lecturer", "KYU_LECTURER_PASSWORD", PASSWORD,
                "KYU_STUDENT_USERNAME", "student1", "KYU_STUDENT_PASSWORD", PASSWORD,
                "KYU_STUDENT_ID", "KYU001"));
        env.put("KYU_STUDENT2_USERNAME", "student2");
        env.put("KYU_STUDENT2_PASSWORD", PASSWORD);
        env.put("KYU_STUDENT2_ID", "KYU002");
        env.putAll(extra);

        Child child = start(name, GradeServer.class.getName(), env);
        child.await("Press Ctrl+C to stop.");
        return child;
    }

    Child client(String name, Class<?> main, Map<String, String> extra) throws Exception {
        return start(name, main.getName(), extra);
    }

    private Child start(String name, String mainClass, Map<String, String> env) throws Exception {
        Files.createDirectories(LOGS);
        Path log = LOGS.resolve(scenario + "-" + name + ".log");

        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", classPath(), mainClass);
        builder.environment().keySet().removeIf(key -> key.startsWith("KYU_"));
        builder.environment().put("KYU_RMI_PORT", Integer.toString(registryPort));
        builder.environment().put("KYU_SERVICE_PORT", Integer.toString(servicePort));
        builder.environment().put("KYU_LOG_FILE",
                LOGS.resolve(scenario + "-" + name + "-failures.log").toString());
        builder.environment().putAll(env);
        builder.redirectErrorStream(true).redirectOutput(log.toFile());

        Child child = new Child(builder.start(), log);
        children.add(child);
        return child;
    }

    private static String classPath() {
        return Path.of("target", "classes") + File.pathSeparator
                + Path.of("target", "test-classes");
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        for (Child child : children) {
            try {
                child.kill();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
