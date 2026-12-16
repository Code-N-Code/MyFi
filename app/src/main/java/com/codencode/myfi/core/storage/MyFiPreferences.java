package com.codencode.myfi.core.storage;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.NonNull;

import com.codencode.myfi.feature.discovery.util.BlePermissionHelper;

public final class MyFiPreferences {

    public static final int DEFAULT_PORT = 8080;

    private static final String PREFS_NAME = "myfi_settings";
    private static final String KEY_DEVICE_NAME = "device_name";
    private static final String KEY_REQUIRE_APPROVAL = "require_approval";
    private static final String KEY_AUTO_START = "auto_start_broadcast";
    private static final String KEY_SERVER_PORT = "server_port";

    private final Context appContext;
    private final SharedPreferences prefs;

    public MyFiPreferences(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    public String getDeviceName() {
        String saved = prefs.getString(KEY_DEVICE_NAME, null);
        if (saved != null && !saved.trim().isEmpty()) {
            return saved.trim();
        }
        return resolveDefaultDeviceName();
    }

    public void setDeviceName(@NonNull String name) {
        String trimmed = name.trim();
        if (!trimmed.isEmpty()) {
            prefs.edit().putString(KEY_DEVICE_NAME, trimmed).apply();
        }
    }

    public boolean isRequireApprovalEnabled() {
        return prefs.getBoolean(KEY_REQUIRE_APPROVAL, true);
    }

    public void setRequireApprovalEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_REQUIRE_APPROVAL, enabled).apply();
    }

    public boolean isAutoStartEnabled() {
        return prefs.getBoolean(KEY_AUTO_START, true);
    }

    public void setAutoStartEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_START, enabled).apply();
    }

    public int getServerPort() {
        int port = prefs.getInt(KEY_SERVER_PORT, DEFAULT_PORT);
        return (port >= 1024 && port <= 65535) ? port : DEFAULT_PORT;
    }

    public void setServerPort(int port) {
        if (port >= 1024 && port <= 65535) {
            prefs.edit().putInt(KEY_SERVER_PORT, port).apply();
        }
    }

    @NonNull
    private String resolveDefaultDeviceName() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null && BlePermissionHelper.hasConnectPermission(appContext)) {
            try {
                String btName = adapter.getName();
                if (btName != null && !btName.trim().isEmpty()) {
                    return btName.trim();
                }
            } catch (SecurityException ignored) {
            }
        }
        return Build.MODEL != null ? Build.MODEL : "Android Device";
    }
}
