package com.codencode.myfi.feature.discovery.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class TrustedDevicesStore {

    private static final String PREFS_NAME = "myfi_trusted_devices";
    private static final String KEY_DEVICES_JSON = "devices_json";

    private final SharedPreferences prefs;

    public TrustedDevicesStore(@NonNull Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    @NonNull
    public List<TrustedDevice> getDevices() {
        String raw = prefs.getString(KEY_DEVICES_JSON, "[]");
        List<TrustedDevice> devices = new ArrayList<>();

        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                String id = obj.optString("id", "").trim();
                String name = obj.optString("name", "").trim();
                long lastSeen = obj.optLong("lastSeenMillis", 0L);
                if (!id.isEmpty() && !name.isEmpty()) {
                    devices.add(new TrustedDevice(id, name, lastSeen));
                }
            }
        } catch (JSONException ignored) {
        }

        Collections.sort(devices, (a, b) -> Long.compare(b.lastSeenMillis, a.lastSeenMillis));
        return devices;
    }

    public void saveOrUpdateDevice(@NonNull String id, @NonNull String name) {
        String cleanId = id.trim();
        String cleanName = name.trim();
        if (cleanId.isEmpty() || cleanName.isEmpty()) {
            return;
        }

        List<TrustedDevice> devices = getDevices();
        devices.removeIf(device -> device.id.equals(cleanId));
        devices.add(0, new TrustedDevice(cleanId, cleanName, System.currentTimeMillis()));
        persistDevices(devices);
    }

    public void removeDevice(@NonNull String id) {
        List<TrustedDevice> devices = getDevices();
        if (devices.removeIf(device -> device.id.equals(id))) {
            persistDevices(devices);
        }
    }

    private void persistDevices(List<TrustedDevice> devices) {
        JSONArray array = new JSONArray();
        for (TrustedDevice device : devices) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", device.id);
                obj.put("name", device.name);
                obj.put("lastSeenMillis", device.lastSeenMillis);
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString(KEY_DEVICES_JSON, array.toString()).apply();
    }
}
