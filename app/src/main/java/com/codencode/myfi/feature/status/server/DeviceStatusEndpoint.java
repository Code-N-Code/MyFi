package com.codencode.myfi.feature.status.server;

import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.status.data.DeviceStatusProvider;
import com.codencode.myfi.feature.status.data.DeviceStatusSnapshot;

import fi.iki.elonen.NanoHTTPD;

/**
 * Serves live device telemetry JSON at {@code GET /api/device/status}.
 */
public final class DeviceStatusEndpoint implements HttpEndpoint {
    private final DeviceStatusProvider statusProvider;

    public DeviceStatusEndpoint(DeviceStatusProvider statusProvider) {
        this.statusProvider = statusProvider;
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session) {
        if (session.getMethod() != NanoHTTPD.Method.GET) {
            return NanoHTTPD.newFixedLengthResponse(
                    NanoHTTPD.Response.Status.METHOD_NOT_ALLOWED,
                    "application/json",
                    "{\"error\":\"Method not allowed\"}"
            );
        }

        DeviceStatusSnapshot snapshot = statusProvider.getCurrentStatus();
        JsonWriter json = new JsonWriter()
                .beginObject()
                .field("deviceKind", snapshot.getDeviceKind())
                .field("platform", snapshot.getPlatform())
                .field("deviceModel", snapshot.getDeviceModel());

        if (snapshot.getBatteryPercent() >= 0) {
            json.field("batteryPercent", snapshot.getBatteryPercent());
        }

        json.field("isCharging", snapshot.isCharging())
                .field("freeStorageBytes", snapshot.getFreeStorageBytes())
                .field("totalStorageBytes", snapshot.getTotalStorageBytes())
                .field("ringerMode", snapshot.getRingerMode())
                .endObject();

        NanoHTTPD.Response response = NanoHTTPD.newFixedLengthResponse(
                NanoHTTPD.Response.Status.OK,
                "application/json",
                json.toString()
        );
        response.addHeader("Cache-Control", "no-store");
        return response;
    }
}
