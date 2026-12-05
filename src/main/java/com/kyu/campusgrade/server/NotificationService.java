package com.kyu.campusgrade.server;

import com.kyu.campusgrade.common.FailureLog;
import com.kyu.campusgrade.common.GradeConstants;
import com.kyu.campusgrade.interfaces.StudentListener;

import java.rmi.RemoteException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

// Holds leased subscriptions and delivers callbacks on its own thread pool.
// No lock is held while a remote callback runs.
public class NotificationService implements AutoCloseable {

    private record Subscription(StudentListener listener, Instant expiresAt) { }

    // Student ID -> that student's current subscription.
    private final ConcurrentHashMap<String, Subscription> subscriptions =
            new ConcurrentHashMap<>();

    private final ExecutorService pool;
    private final Duration lease;
    private final Clock clock;
    private final AtomicInteger pending = new AtomicInteger();

    public NotificationService() {
        this(GradeConstants.DEFAULT_NOTIFIER_THREADS,
                Duration.ofMillis(GradeConstants.DEFAULT_SUBSCRIPTION_LEASE_MS),
                Clock.systemUTC());
    }

    public NotificationService(int threads, Duration lease, Clock clock) {

        AtomicInteger number = new AtomicInteger();

        this.pool = Executors.newFixedThreadPool(threads, task -> {
            Thread thread = new Thread(task, "notifier-" + number.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.lease = lease;
        this.clock = clock;
    }

    // Subscribe a student, or renew that student's lease.
    public void subscribe(String studentId, StudentListener listener) {
        subscriptions.put(studentId,
                new Subscription(listener, clock.instant().plus(lease)));
    }

    public void unsubscribe(String studentId) {
        subscriptions.remove(studentId);
    }

    // Queue one callback per subscriber and return immediately.
    public int publish(String unitCode) {

        purgeExpired();
        int queued = 0;

        for (Map.Entry<String, Subscription> entry : subscriptions.entrySet()) {
            String studentId = entry.getKey();
            StudentListener listener = entry.getValue().listener();
            pending.incrementAndGet();
            pool.execute(() -> deliver(studentId, unitCode, listener));
            queued++;
        }

        return queued;
    }

    private void deliver(String studentId, String unitCode, StudentListener listener) {
        try {
            listener.markPublished(unitCode);
            FailureLog.info("Notified student " + studentId + " about " + unitCode);

        } catch (RemoteException | RuntimeException e) {
            // An unreachable listener is removed; other deliveries continue.
            FailureLog.warn("Callback to student " + studentId + " failed ("
                    + e.getClass().getSimpleName() + "); subscription removed.");
            removeListener(studentId, listener);

        } finally {
            if (pending.decrementAndGet() == 0) {
                synchronized (pending) {
                    pending.notifyAll();
                }
            }
        }
    }

    // Remove only this listener, so a newer re-subscription survives.
    private void removeListener(String studentId, StudentListener listener) {
        subscriptions.computeIfPresent(studentId, (id, old) ->
                old.listener().equals(listener) ? null : old);
    }

    private void purgeExpired() {

        Instant now = clock.instant();

        for (String studentId : subscriptions.keySet()) {
            subscriptions.computeIfPresent(studentId, (id, old) -> {
                if (now.isBefore(old.expiresAt())) {
                    return old;
                }
                FailureLog.info("Lease expired for student " + id);
                return null;
            });
        }
    }

    public int getSubscriptionCount() {
        purgeExpired();
        return subscriptions.size();
    }

    // Wait until every queued callback has finished.
    public boolean awaitIdle(Duration timeout) throws InterruptedException {

        long deadline = System.nanoTime() + timeout.toNanos();

        synchronized (pending) {
            while (pending.get() > 0) {
                long remaining = (deadline - System.nanoTime()) / 1_000_000;

                if (remaining <= 0) {
                    return false;
                }
                pending.wait(remaining);
            }
        }

        return true;
    }

    @Override
    public void close() {
        pool.shutdownNow();
    }
}
