package com.codencode.myfi.feature.chat.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonObjectParser;
import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Method;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;

/**
 * Accepts live chat text/link messages from desktop clients and publishes them to {@link ChatEventChannel}.
 */
public final class ChatMessageEndpoint implements HttpEndpoint {

    private static final String JSON = "application/json; charset=utf-8";
    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final ChatEventChannel channel;

    public ChatMessageEndpoint(ChatEventChannel channel) {
        this.channel = channel;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.POST) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Chat messages require POST");
            response.addHeader("Allow", "POST");
            return response;
        }

        Map<String, String> headers = session.getHeaders();
        String contentLengthHeader = headers.get("content-length");
        if (contentLengthHeader == null) {
            return error(Status.LENGTH_REQUIRED, "Content-Length header is required");
        }

        int contentLength;
        try {
            contentLength = Integer.parseInt(contentLengthHeader.trim());
        } catch (NumberFormatException exception) {
            return error(Status.BAD_REQUEST, "Invalid Content-Length");
        }
        if (contentLength <= 0 || contentLength > MAX_BODY_BYTES) {
            return error(Status.BAD_REQUEST, "Chat message payload must be between 1 and 65536 bytes");
        }

        String rawBody;
        try {
            rawBody = readExactUtf8(session.getInputStream(), contentLength);
        } catch (IOException exception) {
            return error(Status.BAD_REQUEST, "Could not read chat message body");
        }

        Map<String, String> fields;
        try {
            fields = parsePayload(headers.get("content-type"), rawBody);
        } catch (IllegalArgumentException exception) {
            return error(Status.BAD_REQUEST, "Invalid message payload");
        }

        String text = fields.get("text");
        if (text == null || text.trim().isEmpty()) {
            return error(Status.BAD_REQUEST, "Message text is required");
        }

        String sender = normalizeOrDefault(fields.get("sender"), "DESKTOP");
        String peerName = normalizeOrDefault(fields.get("peerName"), "Desktop");
        ChatEvent event = channel.publishText(sender, peerName, text.trim());

        JsonWriter eventJson = new JsonWriter();
        event.writeJson(eventJson);
        return newFixedLengthResponse(Status.OK, JSON, "{\"event\":" + eventJson + "}");
    }

    private static Map<String, String> parsePayload(String contentType, String body) {
        String normalizedType = contentType != null ? contentType.toLowerCase() : "";
        if (normalizedType.startsWith("application/x-www-form-urlencoded")) {
            return parseFormUrlEncoded(body);
        }
        return JsonObjectParser.parseFlatObject(body);
    }

    private static Map<String, String> parseFormUrlEncoded(String body) {
        Map<String, String> result = new HashMap<>();
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String rawKey = eq >= 0 ? pair.substring(0, eq) : pair;
            String rawVal = eq >= 0 ? pair.substring(eq + 1) : "";
            try {
                String key = URLDecoder.decode(rawKey, "UTF-8");
                String val = URLDecoder.decode(rawVal, "UTF-8");
                result.put(key, val);
            } catch (UnsupportedEncodingException exception) {
                throw new IllegalArgumentException("UTF-8 unsupported", exception);
            }
        }
        return result;
    }

    private static String readExactUtf8(InputStream stream, int length) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(length);
        byte[] chunk = new byte[Math.min(4096, length)];
        int remaining = length;
        while (remaining > 0) {
            int read = stream.read(chunk, 0, Math.min(chunk.length, remaining));
            if (read < 0) {
                throw new IOException("Unexpected end of stream");
            }
            buffer.write(chunk, 0, read);
            remaining -= read;
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String normalizeOrDefault(String value, String fallback) {
        if (value == null) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        return newFixedLengthResponse(status, JSON, body);
    }
}
