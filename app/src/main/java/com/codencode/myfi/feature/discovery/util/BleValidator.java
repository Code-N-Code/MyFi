package com.codencode.myfi.feature.discovery.util;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.util.Log;

public class BleValidator {

    private static final String TAG = "BleValidator";

    public static boolean isReadyToBroadcast(Context context, BluetoothAdapter adapter) {
        if (!isBluetoothEnabled(adapter)) {
            return false;
        }

        if (!BlePermissionHelper.hasAdvertisePermission(context)) {
            Log.e(TAG, "Missing BLUETOOTH_ADVERTISE permission.");
            return false;
        }

        if (adapter.getBluetoothLeAdvertiser() == null) {
            Log.e(TAG, "BLE Advertising is not supported on this device's hardware.");
            return false;
        }

        return true;
    }

    public static boolean isReadyForGattServer(Context context, BluetoothAdapter adapter) {
        if (!isBluetoothEnabled(adapter)) {
            return false;
        }

        if (!BlePermissionHelper.hasConnectPermission(context)) {
            Log.e(TAG, "Missing BLUETOOTH_CONNECT permission.");
            return false;
        }

        return true;
    }

    private static boolean isBluetoothEnabled(BluetoothAdapter adapter) {
        if (adapter == null || !adapter.isEnabled()) {
            Log.e(TAG, "Bluetooth is not enabled or not supported.");
            return false;
        }
        return true;
    }
}
