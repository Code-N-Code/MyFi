package com.codencode.myfi.feature.discovery.gatt;

public interface GattServerManager {
    interface ConnectionInfoProvider {
        String getConnectionInfo();
    }

    void startServer(ConnectionInfoProvider connectionInfoProvider);

    void stopServer();
}
