package com.kyu.campusgrade.integration;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

// A TCP relay that injects network delay between a client and the server.
final class DelayProxy implements AutoCloseable {

    private final ServerSocket listener;
    final AtomicLong delayMillis = new AtomicLong();
    private final AtomicLong nextReplyDelay = new AtomicLong();
    private final AtomicLong nextRequestDelay = new AtomicLong();

    private final Set<Socket> open = ConcurrentHashMap.newKeySet();

    // The port the relay listens on.
    int port() {
        return listener.getLocalPort();
    }

    DelayProxy(int targetPort) throws IOException {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        listener = new ServerSocket(0, 100, loopback);
        daemon(() -> {
            while (!listener.isClosed()) {
                try {
                    Socket client = listener.accept();
                    Socket server;
                    try {
                        server = new Socket(loopback, targetPort);
                    } catch (IOException e) {
                        client.close();
                        continue;
                    }
                    open.add(client);
                    open.add(server);
                    daemon(() -> pump(client, server, nextRequestDelay));
                    daemon(() -> pump(server, client, nextReplyDelay));
                } catch (IOException e) {
                    return;
                }
            }
        });
    }

    // Hold back only the next message travelling from server to client.
    void holdNextReply(long millis) {
        nextReplyDelay.set(millis);
    }

    // Hold back only the next message travelling from client to server.
    void holdNextRequest(long millis) {
        nextRequestDelay.set(millis);
    }

    // Break every connection, losing any bytes still being delayed.
    void cut() throws IOException {
        for (Socket socket : open) {
            socket.close();
            open.remove(socket);
        }
    }

    private void pump(Socket from, Socket to, AtomicLong oneShot) {
        byte[] buffer = new byte[8192];

        try (from; to) {
            InputStream in = from.getInputStream();
            OutputStream out = to.getOutputStream();
            int read;

            while ((read = in.read(buffer)) >= 0) {
                // RMI's one-byte ping must not use up a one-off delay.
                long wait = delayMillis.get() + (read > 1 ? oneShot.getAndSet(0) : 0);
                if (wait > 0) {
                    Thread.sleep(wait);
                }
                out.write(buffer, 0, read);
                out.flush();
            }
        } catch (IOException e) {
            // Either side closing ends the relay.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void daemon(Runnable task) {
        Thread thread = new Thread(task, "delay-proxy");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void close() throws IOException {
        listener.close();
    }
}
