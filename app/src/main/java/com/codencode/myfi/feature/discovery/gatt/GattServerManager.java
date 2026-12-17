package com.codencode.myfi.feature.discovery.gatt;

import androidx.annotation.NonNull;

public interface GattServerManager {
    interface ConnectionInfoProvider {
        String getConnectionInfo();
    }

    interface ApprovalPolicy {
        boolean isApprovalRequired();
    }

    interface ClientConnectedListener {
        void onClientConnected(@NonNull String deviceId, @NonNull String deviceName);
    }

    interface PairingRequestListener {
        void onPairingRequested(@NonNull String deviceId, @NonNull String clientName);
    }

    void setApprovalPolicy(ApprovalPolicy policy);

    void setClientConnectedListener(ClientConnectedListener listener);

    void setPairingRequestListener(PairingRequestListener listener);

    void approveClient(@NonNull String deviceId);

    void declineClient(@NonNull String deviceId);

    void startServer(ConnectionInfoProvider connectionInfoProvider);

    void stopServer();
}
