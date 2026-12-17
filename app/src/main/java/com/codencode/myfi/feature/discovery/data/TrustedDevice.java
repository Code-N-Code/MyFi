package com.codencode.myfi.feature.discovery.data;

import androidx.annotation.NonNull;

public final class TrustedDevice {
    public final String id;
    public final String name;
    public final long lastSeenMillis;

    public TrustedDevice(@NonNull String id, @NonNull String name, long lastSeenMillis) {
        this.id = id;
        this.name = name;
        this.lastSeenMillis = lastSeenMillis;
    }

    @NonNull
    public String formatLastSeen(long nowMillis) {
        long diffMs = Math.max(0L, nowMillis - lastSeenMillis);
        long minutes = diffMs / 60_000L;
        if (minutes < 1) {
            return "Just now";
        }
        if (minutes < 60) {
            return minutes + "m ago";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours + "h ago";
        }
        long days = hours / 24;
        return days + "d ago";
    }
}
