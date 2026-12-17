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

import com.codencode.myfi.feature.discovery.config.DiscoveryConstants;
import com.codencode.myfi.feature.discovery.util.BlePermissionHelper;
import com.codencode.myfi.feature.discovery.util.BleValidator;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public class BleGattServerManager implements GattServerManager {

    private static final String TAG = "BleGattServer";

    private final Context context;
    private final BluetoothManager bluetoothManager;
    private final BluetoothAdapter bluetoothAdapter;

    private BluetoothGattServer gattServer;
    private ConnectionInfoProvider connectionInfoProvider;
    private ClientConnectedListener clientConnectedListener;

    public BleGattServerManager(Context context) {
        this.context = context.getApplicationContext();
        this.bluetoothManager = (BluetoothManager) this.context.getSystemService(Context.BLUETOOTH_SERVICE);
        this.bluetoothAdapter = this.bluetoothManager != null ? this.bluetoothManager.getAdapter() : null;
    }

    @Override
    public void setClientConnectedListener(ClientConnectedListener listener) {
        this.clientConnectedListener = listener;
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

        service.addCharacteristic(connectionInfoChar);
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
            Log.d(TAG, "MyFi GATT Server stopped.");
        }
    }

    private final BluetoothGattServerCallback gattServerCallback = new BluetoothGattServerCallback() {
        @Override
        public void onConnectionStateChange(BluetoothDevice device, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.d(TAG, "Desktop connected via GATT: " + device.getAddress());
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.d(TAG, "Desktop disconnected from GATT: " + device.getAddress());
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

            String info = connectionInfoProvider != null ? connectionInfoProvider.getConnectionInfo() : "";
            byte[] fullBytes = (info != null ? info : "").getBytes(StandardCharsets.UTF_8);
            byte[] responseBytes = offset >= fullBytes.length
                    ? new byte[0]
                    : Arrays.copyOfRange(fullBytes, offset, fullBytes.length);

            gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, responseBytes);

            if (offset == 0 && clientConnectedListener != null && device != null) {
                String name = resolveClientName(device);
                String id = device.getAddress() != null ? device.getAddress() : name;
                clientConnectedListener.onClientConnected(id, name);
            }
        }
    };

    @SuppressLint("MissingPermission") // Permission is verified before opening the GATT server
    private String resolveClientName(BluetoothDevice device) {
        try {
            String btName = device.getName();
            if (btName != null && !btName.trim().isEmpty()) {
                return btName.trim();
            }
        } catch (SecurityException ignored) {
        }
        return "MyFi Desktop";
    }
}
