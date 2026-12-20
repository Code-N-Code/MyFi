package com.codencode.myfi.feature.status.data;

/**
 * Immutable telemetry snapshot sent to connected peers for live mini device preview.
 */
public final class DeviceStatusSnapshot {
    private final String deviceKind;
    private final String platform;
    private final String deviceModel;
    private final int batteryPercent;
    private final boolean isCharging;
    private final long freeStorageBytes;
    private final long totalStorageBytes;
    private final String ringerMode;

    public DeviceStatusSnapshot(
            String deviceKind,
            String platform,
            String deviceModel,
            int batteryPercent,
            boolean isCharging,
            long freeStorageBytes,
            long totalStorageBytes,
            String ringerMode
    ) {
        this.deviceKind = deviceKind != null ? deviceKind : "Mobile";
        this.platform = platform != null ? platform : "Android";
        this.deviceModel = deviceModel != null ? deviceModel : "Android Phone";
        this.batteryPercent = batteryPercent;
        this.isCharging = isCharging;
        this.freeStorageBytes = Math.max(0L, freeStorageBytes);
        this.totalStorageBytes = Math.max(0L, totalStorageBytes);
        this.ringerMode = ringerMode != null ? ringerMode : "Unknown";
    }

    public String getDeviceKind() {
        return deviceKind;
    }

    public String getPlatform() {
        return platform;
    }

    public String getDeviceModel() {
        return deviceModel;
    }

    public int getBatteryPercent() {
        return batteryPercent;
    }

    public boolean isCharging() {
        return isCharging;
    }

    public long getFreeStorageBytes() {
        return freeStorageBytes;
    }

    public long getTotalStorageBytes() {
        return totalStorageBytes;
    }

    public String getRingerMode() {
        return ringerMode;
    }
}
