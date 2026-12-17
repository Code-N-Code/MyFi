package com.codencode.myfi.feature.chat.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;

import java.util.List;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Method;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;

/**
 * Long-polling endpoint serving real-time chat and transfer events since a given sequence number.
 */
public final class ChatEventsEndpoint implements HttpEndpoint {

    private static final String JSON = "application/json; charset=utf-8";
    private static final long DEFAULT_WAIT_MS = 15_000L;
    private static final long MAX_WAIT_MS = 25_000L;

    private final ChatEventChannel channel;

    public ChatEventsEndpoint(ChatEventChannel channel) {
        this.channel = channel;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.GET) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Use GET to read chat events");
            response.addHeader("Allow", "GET");
            return response;
        }

        Map<String, List<String>> params = session.getParameters();
        long since;
        long waitMs;
        try {
            since = parseLongParam(params, "since", 0L);
            waitMs = parseLongParam(params, "waitMs", DEFAULT_WAIT_MS);
        } catch (NumberFormatException exception) {
            return error(Status.BAD_REQUEST, "Query parameters since and waitMs must be numbers");
        }

        if (since < 0L) {
            since = 0L;
        }
        waitMs = Math.max(0L, Math.min(MAX_WAIT_MS, waitMs));

        try {
            ChatEventChannel.EventsBatch batch = channel.getEventsSince(since, waitMs);
            return newFixedLengthResponse(Status.OK, JSON, serializeBatch(batch));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            ChatEventChannel.EventsBatch empty = new ChatEventChannel.EventsBatch(channel.getLatestSeq(), List.of());
            return newFixedLengthResponse(Status.OK, JSON, serializeBatch(empty));
        }
    }

    private static String serializeBatch(ChatEventChannel.EventsBatch batch) {
        StringBuilder builder = new StringBuilder();
        builder.append("{\"latestSeq\":").append(batch.latestSeq).append(",\"events\":");
        JsonWriter eventsJson = new JsonWriter().beginArray();
        for (ChatEvent event : batch.events) {
            event.writeJson(eventsJson);
        }
        builder.append(eventsJson.endArray().toString()).append('}');
        return builder.toString();
    }

    private static long parseLongParam(Map<String, List<String>> params, String key, long defaultValue) {
        List<String> values = params != null ? params.get(key) : null;
        if (values == null || values.isEmpty()) {
            return defaultValue;
        }
        String raw = values.get(0);
        if (raw == null || raw.trim().isEmpty()) {
            return defaultValue;
        }
        return Long.parseLong(raw.trim());
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        return newFixedLengthResponse(status, JSON, body);
    }
}
