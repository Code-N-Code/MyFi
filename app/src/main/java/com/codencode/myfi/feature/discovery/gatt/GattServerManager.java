package com.codencode.myfi.feature.discovery.gatt;

import androidx.annotation.NonNull;

public interface GattServerManager {
    interface ConnectionInfoProvider {
        String getConnectionInfo();
    }

    interface ClientConnectedListener {
        void onClientConnected(@NonNull String deviceId, @NonNull String deviceName);
    }

    void setClientConnectedListener(ClientConnectedListener listener);

    void startServer(ConnectionInfoProvider connectionInfoProvider);

    void stopServer();
}
