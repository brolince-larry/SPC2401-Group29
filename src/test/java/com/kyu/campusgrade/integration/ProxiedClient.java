package com.kyu.campusgrade.integration;

import com.kyu.campusgrade.client.GradeClient;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.rmi.server.RMISocketFactory;

// Starts the lecturer client with its calls to the service port sent through a relay.
public final class ProxiedClient {

    private ProxiedClient() {
        // Prevent object creation.
    }

    public static void main(String[] args) throws IOException {

        int servicePort = Integer.parseInt(System.getenv("TEST_SERVICE_PORT"));
        int relayPort = Integer.parseInt(System.getenv("TEST_RELAY_PORT"));

        RMISocketFactory.setSocketFactory(new RMISocketFactory() {
            @Override
            public Socket createSocket(String host, int port) throws IOException {
                return new Socket(host, port == servicePort ? relayPort : port);
            }

            @Override
            public ServerSocket createServerSocket(int port) throws IOException {
                return new ServerSocket(port);
            }
        });

        GradeClient.main(args);
    }
}
