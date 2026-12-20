package com.codencode.myfi.feature.status.data;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;

import java.util.Locale;

/**
 * Reads current device telemetry without requiring any extra runtime permissions.
 */
public final class DeviceStatusProvider {
    private final Context appContext;

    public DeviceStatusProvider(Context context) {
        this.appContext = context != null ? context.getApplicationContext() : null;
    }

    public DeviceStatusSnapshot getCurrentStatus() {
        int batteryPercent = -1;
        boolean isCharging = false;

        if (appContext != null) {
            try {
                Intent batteryIntent = appContext.registerReceiver(
                        null,
                        new IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                );
                if (batteryIntent != null) {
                    int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                    if (level >= 0 && scale > 0) {
                        batteryPercent = Math.max(0, Math.min(100, Math.round((level * 100f) / scale)));
                    }
                    int status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING
                            || status == BatteryManager.BATTERY_STATUS_FULL;
                }
            } catch (RuntimeException ignored) {
                // Leave battery as unknown if unavailable.
            }
        }

        long freeStorageBytes = 0L;
        long totalStorageBytes = 0L;
        try {
            StatFs statFs = new StatFs(Environment.getDataDirectory().getPath());
            freeStorageBytes = statFs.getAvailableBytes();
            totalStorageBytes = statFs.getTotalBytes();
        } catch (RuntimeException ignored) {
            // Leave storage as 0 if unavailable.
        }

        String ringerMode = readRingerMode();
        String deviceModel = formatDeviceModel(Build.MANUFACTURER, Build.MODEL);

        return new DeviceStatusSnapshot(
                "Mobile",
                "Android",
                deviceModel,
                batteryPercent,
                isCharging,
                freeStorageBytes,
                totalStorageBytes,
                ringerMode
        );
    }

    private String readRingerMode() {
        if (appContext == null) {
            return "Unknown";
        }
        try {
            AudioManager audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
            if (audioManager == null) {
                return "Unknown";
            }
            switch (audioManager.getRingerMode()) {
                case AudioManager.RINGER_MODE_NORMAL:
                    return "Ring";
                case AudioManager.RINGER_MODE_VIBRATE:
                    return "Vibrate";
                case AudioManager.RINGER_MODE_SILENT:
                    return "Silent";
                default:
                    return "Unknown";
            }
        } catch (RuntimeException ignored) {
            return "Unknown";
        }
    }

    static String formatDeviceModel(String manufacturer, String model) {
        String cleanManufacturer = manufacturer != null ? manufacturer.trim() : "";
        String cleanModel = model != null ? model.trim() : "";

        if (cleanModel.isEmpty()) {
            return cleanManufacturer.isEmpty() ? "Android Phone" : capitalize(cleanManufacturer);
        }
        if (cleanManufacturer.isEmpty()) {
            return cleanModel;
        }
        if (cleanModel.toLowerCase(Locale.US).startsWith(cleanManufacturer.toLowerCase(Locale.US))) {
            return cleanModel;
        }
        return capitalize(cleanManufacturer) + " " + cleanModel;
    }

    private static String capitalize(String value) {
        if (value.isEmpty()) {
            return value;
        }
        return value.substring(0, 1).toUpperCase(Locale.US) + value.substring(1);
    }
}
