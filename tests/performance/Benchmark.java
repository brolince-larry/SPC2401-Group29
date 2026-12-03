import com.kyu.campusgrade.common.GradeConstants;
import com.kyu.campusgrade.interfaces.GradeService;
import com.kyu.campusgrade.interfaces.StudentListener;
import com.kyu.campusgrade.model.SubmitMarkRequest;
import com.kyu.campusgrade.security.AuthenticationService;
import com.kyu.campusgrade.security.UserRole;
import com.kyu.campusgrade.server.GradeServiceImpl;
import com.kyu.campusgrade.server.MarkStore;
import com.kyu.campusgrade.server.NotificationService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.rmi.Remote;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.server.UnicastRemoteObject;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

// Performance measurements. Run it with tests/performance/run-benchmarks.sh.
public class Benchmark {

    // The simulated request of question 4.3: some CPU, then a disk wait.
    private static final int CPU_MS = 4;
    private static final int WAIT_MS = 6;
    private static final int LOAD_CLIENTS = 32;
    private static final int LOAD_REQUESTS = 1000;
    private static final String PASSWORD = "Benchmark-Pass-1";

    private static final List<String> ROWS = new ArrayList<>();

    // Remote interface used only by the worker-thread experiment.
    public interface Work extends Remote {
        void run() throws RemoteException;
    }

    private static final class PooledWork implements Work {
        private final ExecutorService workers;

        PooledWork(int threads) {
            workers = Executors.newFixedThreadPool(threads);
        }

        @Override
        public void run() throws RemoteException {
            try {
                workers.submit(Benchmark::simulate).get();
            } catch (Exception e) {
                throw new RemoteException("work failed", e);
            }
        }
    }

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

    public static void main(String[] args) throws Exception {
        switch (args[0]) {
            case "work-server" -> workServer(
                    Integer.parseInt(args[1]), Integer.parseInt(args[2]));
            case "local-workers" -> localWorkers(Integer.parseInt(args[1]));
            case "run" -> runAll(Path.of(args[1]));
            default -> throw new IllegalArgumentException(args[0]);
        }
        System.exit(0);
    }

    private static void runAll(Path output) throws Exception {
        ROWS.add("experiment,config,n,mean_ms,p95_ms,throughput_per_s");
        workerThreads();
        localCalls();
        server("memory");
        notificationFanOut();
        Files.write(output, ROWS);
    }

    // ---------- 4.3: worker threads on one CPU core ----------
    private static void workerThreads() throws Exception {
        for (int threads : new int[]{1, 2, 4, 8, 16}) {
            Process local = child(true, "local-workers", Integer.toString(threads));
            try (BufferedReader out = reader(local)) {
                String line;
                while ((line = out.readLine()) != null) {
                    if (line.startsWith("workers-local,")) {
                        record(line);
                    }
                }
            }
            local.waitFor();

            int port = freePort();
            Process server = child(true, "work-server",
                    Integer.toString(threads), Integer.toString(port));
            try (BufferedReader out = reader(server)) {
                awaitLine(out, "READY");
                Work work = (Work) LocateRegistry.getRegistry("127.0.0.1", port).lookup("work");
                load(LOAD_CLIENTS, 200, work::run);
                record(load(LOAD_CLIENTS, LOAD_REQUESTS, work::run)
                        .row("workers-remote", Integer.toString(threads)));
            } finally {
                server.destroyForcibly().waitFor();
            }
        }
    }

    private static void workServer(int threads, int port) throws Exception {
        System.setProperty("java.rmi.server.hostname", "127.0.0.1");
        var registry = LocateRegistry.createRegistry(port);
        Work work = new PooledWork(threads);
        registry.rebind("work", UnicastRemoteObject.exportObject(work, 0));
        System.out.println("READY");
        Thread.sleep(Long.MAX_VALUE);
    }

    private static void localWorkers(int threads) throws Exception {
        PooledWork work = new PooledWork(threads);
        load(LOAD_CLIENTS, 200, work::run);
        System.out.println(load(LOAD_CLIENTS, LOAD_REQUESTS, work::run)
                .row("workers-local", Integer.toString(threads)));
    }

    // Burn CPU time (not wall time), then wait as for a disk.
    private static void simulate() {
        ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        long end = bean.getCurrentThreadCpuTime() + CPU_MS * 1_000_000L;
        while (bean.getCurrentThreadCpuTime() < end) {
            Thread.onSpinWait();
        }
        try {
            Thread.sleep(WAIT_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------- direct method call, no network ----------
    private static void localCalls() throws Exception {
        AuthenticationService authentication = new AuthenticationService();
        authentication.registerUser("lecturer", PASSWORD, UserRole.LECTURER, null);
        GradeServiceImpl service = new GradeServiceImpl(new MarkStore(), authentication);
        String token = service.login("lecturer", PASSWORD);
        service.submitMark(token, "KYU001", "SPC2401", 70);
        Action get = () -> service.getMark(token, "KYU001", "SPC2401");
        repeat(50_000, get);
        record(repeat(100_000, get).row("getMark-local", "memory"));
        service.close();
    }

    // ---------- the real server in its own process ----------
    private static void server(String storage) throws Exception {
        int registryPort = freePort();
        ProcessBuilder builder = new ProcessBuilder(javaBinary(), "-cp",
                System.getProperty("java.class.path"), "com.kyu.campusgrade.server.GradeServer");
        var env = builder.environment();
        env.keySet().removeIf(key -> key.startsWith("KYU_"));
        env.put("KYU_ADMIN_USERNAME", "admin");
        env.put("KYU_ADMIN_PASSWORD", PASSWORD);
        env.put("KYU_LECTURER_USERNAME", "lecturer");
        env.put("KYU_LECTURER_PASSWORD", PASSWORD);
        env.put("KYU_STUDENT_USERNAME", "student1");
        env.put("KYU_STUDENT_PASSWORD", PASSWORD);
        env.put("KYU_STUDENT_ID", "KYU001");
        env.put("KYU_RMI_PORT", Integer.toString(registryPort));
        env.put("KYU_SERVICE_PORT", Integer.toString(freePort()));
        env.put("KYU_LOG_FILE", "target/perf/server.log");
        builder.redirectErrorStream(true);
        Process process = builder.start();

        try (BufferedReader out = reader(process)) {
            awaitLine(out, "Press Ctrl+C to stop.");
            // Keep draining the server's log so it never blocks.
            Thread drain = new Thread(() -> {
                try {
                    while (out.readLine() != null) {
                        // discarded
                    }
                } catch (IOException e) {
                    // server closed
                }
            });
            drain.setDaemon(true);
            drain.start();
            try {
                measureServer(storage, registryPort, process);
            } finally {
                // Stop the server before the reader closes, or close() waits on
                // the draining thread for ever.
                process.destroy();
                process.waitFor(10, TimeUnit.SECONDS);
            }
        } finally {
            process.destroy();
            process.waitFor(10, TimeUnit.SECONDS);
        }
    }

    private static void measureServer(String storage, int port, Process process)
            throws Exception {
        GradeService service = (GradeService) LocateRegistry
                .getRegistry("127.0.0.1", port).lookup(GradeConstants.SERVICE_NAME);
        String lecturer = service.login("lecturer", PASSWORD);
        String student = service.login("student1", PASSWORD);
        service.submitMark(lecturer, "KYU001", "SPC2401", 70);

        Action login = () -> service.logout(service.login("lecturer", PASSWORD));
        repeat(5, login);
        record(repeat(30, login).row("login-remote", storage));

        Action get = () -> service.getMark(lecturer, "KYU001", "SPC2401");
        repeat(2000, get);
        record(repeat(3000, get).row("getMark-remote", storage));

        AtomicInteger next = new AtomicInteger();
        Action submit = () -> service.submitMark(lecturer, new SubmitMarkRequest(
                UUID.randomUUID().toString(), "S" + next.incrementAndGet(), "SPC2401", 60));
        repeat(300, submit);
        record(repeat(1000, submit).row("submitMark-remote", storage));

        // Time from calling publish until the callback runs in this process.
        LinkedBlockingQueue<Long> received = new LinkedBlockingQueue<>();
        StudentListener listener = unit -> received.add(System.nanoTime());
        StudentListener stub = (StudentListener) UnicastRemoteObject.exportObject(listener, 0);
        service.subscribe(student, "KYU001", stub);
        long[] times = new long[300];
        for (int i = -50; i < times.length; i++) {
            long start = System.nanoTime();
            service.publishMarks(lecturer, "SPC2401");
            long arrived = received.poll(10, TimeUnit.SECONDS);
            if (i >= 0) {
                times[i] = arrived - start;
            }
        }
        record(new Result(times, 0).row("notification", storage));
        service.unsubscribe(student, "KYU001");
        UnicastRemoteObject.unexportObject(listener, true);

        for (int clients : new int[]{1, 5, 10, 25, 50}) {
            record(load(clients, 10_000, get)
                    .row("concurrent-getMark-" + storage, Integer.toString(clients)));
        }

        // 4.4: three independent calls, one after another or all at once.
        ExecutorService three = Executors.newFixedThreadPool(3);
        Action sequential = () -> {
            get.run();
            get.run();
            get.run();
        };
        Callable<Void> one = () -> {
            get.run();
            return null;
        };
        Action concurrent = () -> {
            for (Future<Void> call : three.invokeAll(List.of(one, one, one))) {
                call.get();
            }
        };
        repeat(1000, sequential);
        repeat(1000, concurrent);
        record(repeat(2000, sequential).row("three-calls-sequential", storage));
        record(repeat(2000, concurrent).row("three-calls-concurrent", storage));
        three.shutdown();

        String memory = Files.readAllLines(Path.of("/proc/" + process.pid() + "/status")).stream()
                .filter(line -> line.startsWith("VmRSS"))
                .findFirst().orElse("VmRSS: unknown")
                .replaceAll("\\s+", " ");
        System.out.println("RESOURCE " + storage + " server " + memory + ", CPU time "
                + process.info().totalCpuDuration().map(Duration::toMillis).orElse(-1L) + " ms");
    }

    // ---------- 2.2: 2,000 subscribers, 50 ms per callback ----------
    private static void notificationFanOut() throws Exception {
        for (int threads : new int[]{1, 20}) {
            try (NotificationService notifications = new NotificationService(
                    threads, Duration.ofHours(1), Clock.systemUTC())) {
                StudentListener slow = unit -> {
                    try {
                        Thread.sleep(50);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                };
                for (int i = 0; i < 2000; i++) {
                    notifications.subscribe("S" + i, slow);
                }
                // Silence one log line per delivery during the timing.
                java.util.logging.Logger.getLogger("com.kyu.campusgrade")
                        .setLevel(java.util.logging.Level.WARNING);
                long start = System.nanoTime();
                notifications.publish("SPC2401");
                long returned = System.nanoTime();
                notifications.awaitIdle(Duration.ofMinutes(5));
                long done = System.nanoTime();
                record(single("fanout-publish-returns", threads, returned - start));
                record(single("fanout-all-delivered", threads, done - start));
            }
        }
    }

    private static String single(String name, int threads, long nanos) {
        return String.format(Locale.ROOT, "%s,%d,1,%.3f,,", name, threads, nanos / 1e6);
    }

    // ---------- measuring helpers ----------
    private record Result(long[] nanos, long wallNanos) {
        String row(String experiment, String config) {
            long[] sorted = nanos.clone();
            Arrays.sort(sorted);
            double mean = Arrays.stream(sorted).average().orElse(0) / 1e6;
            double p95 = sorted[(int) Math.ceil(sorted.length * 0.95) - 1] / 1e6;
            String rate = wallNanos == 0 ? ""
                    : String.format(Locale.ROOT, "%.1f", sorted.length / (wallNanos / 1e9));
            return String.format(Locale.ROOT, "%s,%s,%d,%.4f,%.4f,%s",
                    experiment, config, sorted.length, mean, p95, rate);
        }
    }

    private static Result repeat(int count, Action action) throws Exception {
        long[] times = new long[count];
        long begin = System.nanoTime();
        for (int i = 0; i < count; i++) {
            long start = System.nanoTime();
            action.run();
            times[i] = System.nanoTime() - start;
        }
        return new Result(times, System.nanoTime() - begin);
    }

    private static Result load(int clients, int requests, Action action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(clients);
        long[] times = new long[requests];
        AtomicInteger next = new AtomicInteger();
        Callable<Void> worker = () -> {
            int i;
            while ((i = next.getAndIncrement()) < requests) {
                long start = System.nanoTime();
                action.run();
                times[i] = System.nanoTime() - start;
            }
            return null;
        };
        long begin = System.nanoTime();
        List<Callable<Void>> workers = new ArrayList<>();
        for (int c = 0; c < clients; c++) {
            workers.add(worker);
        }
        for (Future<Void> done : pool.invokeAll(workers)) {
            done.get();
        }
        long wall = System.nanoTime() - begin;
        pool.shutdown();
        return new Result(times, wall);
    }

    private static void record(String row) {
        System.out.println(row);
        ROWS.add(row);
    }

    // ---------- process helpers ----------
    private static String javaBinary() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    // Start another JVM; optionally pin it to CPU core 0.
    private static Process child(boolean oneCore, String... args) throws IOException {
        List<String> command = new ArrayList<>();
        if (oneCore) {
            command.addAll(List.of("taskset", "-c", "0"));
        }
        command.addAll(List.of(javaBinary(), "-cp",
                System.getProperty("java.class.path"), "Benchmark"));
        command.addAll(List.of(args));
        return new ProcessBuilder(command).redirectErrorStream(true).start();
    }

    private static BufferedReader reader(Process process) {
        return new BufferedReader(new InputStreamReader(
                process.getInputStream(), StandardCharsets.UTF_8));
    }

    private static void awaitLine(BufferedReader out, String text) throws IOException {
        String line;
        while ((line = out.readLine()) != null) {
            if (line.contains(text)) {
                return;
            }
        }
        throw new IOException("Process ended before printing " + text);
    }

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
