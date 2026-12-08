package com.codencode.myfi.feature.discovery.broadcast;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.ParcelUuid;
import android.util.Log;

import androidx.core.app.ActivityCompat;

import com.codencode.myfi.feature.discovery.config.DiscoveryConstants;
import com.codencode.myfi.feature.discovery.util.BlePermissionHelper;
import com.codencode.myfi.feature.discovery.util.BleValidator;

public class BleDeviceBroadcaster implements DeviceBroadcaster {

    private static final String TAG = "BleBroadcaster";

    private final Context context;
    private final BluetoothAdapter bluetoothAdapter;
    private BluetoothLeAdvertiser advertiser;
    private AdvertiseCallback advertiseCallback;

    // Constructor Injection
    public BleDeviceBroadcaster(Context context) {
        this.context = context.getApplicationContext(); // Prevents memory leaks
        this.bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
    }

    @Override
    public void startBroadcasting() {
        if (!BleValidator.isReadyToBroadcast(context, bluetoothAdapter)) {
            return;
        }

        advertiser = bluetoothAdapter.getBluetoothLeAdvertiser();

        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .setConnectable(true)
                .build();

        AdvertiseData data = new AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceUuid(new ParcelUuid(DiscoveryConstants.MYFI_UUID))
                .build();

        // Put the device name in the Scan Response (separate 31-byte packet)
        // so it doesn't overflow the 31-byte limit alongside the 128-bit UUID.
        AdvertiseData scanResponse = new AdvertiseData.Builder()
                .setIncludeDeviceName(true)
                .build();

        advertiseCallback = new AdvertiseCallback() {
            @Override
            public void onStartSuccess(AdvertiseSettings settingsInEffect) {
                Log.d(TAG, "MyFi BLE Advertising started successfully.");
            }

            @Override
            public void onStartFailure(int errorCode) {
                Log.e(TAG, "MyFi BLE Advertising failed with error code: " + errorCode);
            }
        };

        advertiser.startAdvertising(settings, data, scanResponse, advertiseCallback);
    }

    @Override
    public void stopBroadcasting() {
        if (advertiser != null && advertiseCallback != null) {
            if (!BlePermissionHelper.hasAdvertisePermission(context)) {
                return; // Cannot safely interact with BLE without permission
            }
            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED) {
                // TODO: Consider calling
                //    ActivityCompat#requestPermissions
                // here to request the missing permissions, and then overriding
                //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
                //                                          int[] grantResults)
                // to handle the case where the user grants the permission. See the documentation
                // for ActivityCompat#requestPermissions for more details.
                Log.d(TAG, "Missing BLUETOOTH_ADVERTISE permission.");
                return;
            }
            advertiser.stopAdvertising(advertiseCallback);
            Log.d(TAG, "MyFi BLE Advertising stopped.");

            // Clean up to prevent memory leaks
            advertiseCallback = null;
        }
    }
}
