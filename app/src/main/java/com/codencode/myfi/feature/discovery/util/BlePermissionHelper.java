package com.codencode.myfi.feature.discovery.util;

import android.Manifest;
import android.content.Context;
import android.os.Build;

import com.codencode.myfi.core.permission.PermissionRequester;

public class BlePermissionHelper {
    public static String[] getRequiredDiscoveryPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[] {
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT
            };
        }
        return new String[0];
    }

    public static boolean hasAdvertisePermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return PermissionRequester.hasAllPermissions(context, Manifest.permission.BLUETOOTH_ADVERTISE);
        }
        return true;
    }

    public static boolean hasConnectPermission(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return PermissionRequester.hasAllPermissions(context, Manifest.permission.BLUETOOTH_CONNECT);
        }
        return true;
    }
}
