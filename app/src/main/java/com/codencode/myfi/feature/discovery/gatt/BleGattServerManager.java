package com.codencode.myfi.feature.discovery.gatt;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.codencode.myfi.feature.discovery.config.DiscoveryConstants;
import com.codencode.myfi.feature.discovery.util.BlePermissionHelper;
import com.codencode.myfi.feature.discovery.util.BleValidator;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class BleGattServerManager implements GattServerManager {

    private enum PairingState {
        PENDING,
        APPROVED,
        DECLINED
    }

    private static final String TAG = "BleGattServer";
    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_DECLINED = "DECLINED";
    private static final String PREFIX_APPROVED = "APPROVED|";

    private final Context context;
    private final BluetoothManager bluetoothManager;
    private final BluetoothAdapter bluetoothAdapter;
    private final Map<String, PairingState> pairingStates = new ConcurrentHashMap<>();
    private final Map<String, String> clientNames = new ConcurrentHashMap<>();

    private BluetoothGattServer gattServer;
    private ConnectionInfoProvider connectionInfoProvider;
    private ApprovalPolicy approvalPolicy;
    private ClientConnectedListener clientConnectedListener;
    private PairingRequestListener pairingRequestListener;

    public BleGattServerManager(Context context) {
        this.context = context.getApplicationContext();
        this.bluetoothManager = (BluetoothManager) this.context.getSystemService(Context.BLUETOOTH_SERVICE);
        this.bluetoothAdapter = this.bluetoothManager != null ? this.bluetoothManager.getAdapter() : null;
    }

    @Override
    public void setApprovalPolicy(ApprovalPolicy policy) {
        this.approvalPolicy = policy;
    }

    @Override
    public void setClientConnectedListener(ClientConnectedListener listener) {
        this.clientConnectedListener = listener;
    }

    @Override
    public void setPairingRequestListener(PairingRequestListener listener) {
        this.pairingRequestListener = listener;
    }

    @Override
    public void approveClient(@NonNull String deviceId) {
        pairingStates.put(deviceId, PairingState.APPROVED);
        String name = clientNames.getOrDefault(deviceId, "MyFi Desktop");
        if (clientConnectedListener != null) {
            clientConnectedListener.onClientConnected(deviceId, name);
        }
    }

    @Override
    public void declineClient(@NonNull String deviceId) {
        pairingStates.put(deviceId, PairingState.DECLINED);
    }

    @SuppressLint("MissingPermission") // Permission is verified by BleValidator.isReadyForGattServer
    @Override
    public void startServer(ConnectionInfoProvider connectionInfoProvider) {
        if (gattServer != null) {
            return;
        }

        if (bluetoothManager == null || !BleValidator.isReadyForGattServer(context, bluetoothAdapter)) {
            return;
        }

        this.connectionInfoProvider = connectionInfoProvider;
        gattServer = bluetoothManager.openGattServer(context, gattServerCallback);
        if (gattServer == null) {
            Log.e(TAG, "Failed to open BluetoothGattServer.");
            return;
        }

        BluetoothGattService service = new BluetoothGattService(
                DiscoveryConstants.MYFI_UUID,
                BluetoothGattService.SERVICE_TYPE_PRIMARY
        );

        BluetoothGattCharacteristic connectionInfoChar = new BluetoothGattCharacteristic(
                DiscoveryConstants.CONNECTION_INFO_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
        );

        BluetoothGattCharacteristic connectionRequestChar = new BluetoothGattCharacteristic(
                DiscoveryConstants.CONNECTION_REQUEST_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_WRITE
        );

        service.addCharacteristic(connectionInfoChar);
        service.addCharacteristic(connectionRequestChar);
        gattServer.addService(service);
        Log.d(TAG, "MyFi GATT Server started.");
    }

    @SuppressLint("MissingPermission") // Permission is verified by BlePermissionHelper.hasConnectPermission
    @Override
    public void stopServer() {
        if (gattServer != null) {
            if (BlePermissionHelper.hasConnectPermission(context)) {
                gattServer.clearServices();
                gattServer.close();
            }
            gattServer = null;
            connectionInfoProvider = null;
            pairingStates.clear();
            clientNames.clear();
            Log.d(TAG, "MyFi GATT Server stopped.");
        }
    }

    private final BluetoothGattServerCallback gattServerCallback = new BluetoothGattServerCallback() {
        @Override
        public void onConnectionStateChange(BluetoothDevice device, int status, int newState) {
            if (device == null) {
                return;
            }
            String deviceId = device.getAddress();
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.d(TAG, "Desktop connected via GATT: " + deviceId);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.d(TAG, "Desktop disconnected from GATT: " + deviceId);
                if (deviceId != null) {
                    pairingStates.remove(deviceId);
                    clientNames.remove(deviceId);
                }
            }
        }

        @SuppressLint("MissingPermission") // Permission is verified before opening the GATT server
        @Override
        public void onCharacteristicWriteRequest(
                BluetoothDevice device,
                int requestId,
                BluetoothGattCharacteristic characteristic,
                boolean preparedWrite,
                boolean responseNeeded,
                int offset,
                byte[] value
        ) {
            if (gattServer == null) {
                return;
            }

            if (!DiscoveryConstants.CONNECTION_REQUEST_CHAR_UUID.equals(characteristic.getUuid())) {
                if (responseNeeded) {
                    gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_WRITE_NOT_PERMITTED, offset, null);
                }
                return;
            }

            String deviceId = device != null && device.getAddress() != null
                    ? device.getAddress()
                    : "unknown";
            String rawName = value != null ? new String(value, StandardCharsets.UTF_8).trim() : "";
            String clientName = !rawName.isEmpty() ? rawName : resolveClientName(device);
            clientNames.put(deviceId, clientName);

            if (responseNeeded) {
                gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null);
            }

            boolean requiresApproval = approvalPolicy == null || approvalPolicy.isApprovalRequired();
            if (requiresApproval) {
                pairingStates.put(deviceId, PairingState.PENDING);
                if (pairingRequestListener != null) {
                    pairingRequestListener.onPairingRequested(deviceId, clientName);
                }
            } else {
                approveClient(deviceId);
            }
        }

        @SuppressLint("MissingPermission") // Permission is verified before opening the GATT server
        @Override
        public void onCharacteristicReadRequest(
                BluetoothDevice device,
                int requestId,
                int offset,
                BluetoothGattCharacteristic characteristic
        ) {
            if (gattServer == null) {
                return;
            }

            if (!DiscoveryConstants.CONNECTION_INFO_CHAR_UUID.equals(characteristic.getUuid())) {
                gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, offset, null);
                return;
            }

            String deviceId = device != null && device.getAddress() != null
                    ? device.getAddress()
                    : "unknown";
            String payload = buildConnectionResponse(device, deviceId);

            byte[] fullBytes = payload.getBytes(StandardCharsets.UTF_8);
            byte[] responseBytes = offset >= fullBytes.length
                    ? new byte[0]
                    : Arrays.copyOfRange(fullBytes, offset, fullBytes.length);

            gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, responseBytes);
        }
    };

    private String buildConnectionResponse(BluetoothDevice device, String deviceId) {
        PairingState state = pairingStates.get(deviceId);
        if (state == null) {
            boolean requiresApproval = approvalPolicy == null || approvalPolicy.isApprovalRequired();
            if (requiresApproval) {
                return STATUS_PENDING;
            }
            String clientName = resolveClientName(device);
            clientNames.put(deviceId, clientName);
            approveClient(deviceId);
            state = PairingState.APPROVED;
        }

        if (state == PairingState.PENDING) {
            return STATUS_PENDING;
        }
        if (state == PairingState.DECLINED) {
            return STATUS_DECLINED;
        }

        String info = connectionInfoProvider != null ? connectionInfoProvider.getConnectionInfo() : "";
        return PREFIX_APPROVED + (info != null ? info : "");
    }

    @SuppressLint("MissingPermission") // Permission is verified before opening the GATT server
    private String resolveClientName(BluetoothDevice device) {
        if (device != null) {
            try {
                String btName = device.getName();
                if (btName != null && !btName.trim().isEmpty()) {
                    return btName.trim();
                }
            } catch (SecurityException ignored) {
            }
        }
        return "MyFi Desktop";
    }
}
