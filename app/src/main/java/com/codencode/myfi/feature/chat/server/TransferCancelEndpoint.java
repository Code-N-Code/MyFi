package com.codencode.myfi.feature.chat.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonObjectParser;
import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Method;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;

/**
 * Cancels an active incoming or outgoing transfer and notifies listeners via {@link ChatEventChannel}.
 */
public final class TransferCancelEndpoint implements HttpEndpoint {

    private static final String JSON = "application/json; charset=utf-8";
    private static final int MAX_BODY_BYTES = 16 * 1024;

    private final ChatEventChannel channel;
    private final ActiveTransferRegistry activeTransfers;

    public TransferCancelEndpoint(ChatEventChannel channel, ActiveTransferRegistry activeTransfers) {
        this.channel = channel;
        this.activeTransfers = activeTransfers;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.POST) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Cancellation requires POST");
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
            return error(Status.BAD_REQUEST, "Cancel payload must be between 1 and 16384 bytes");
        }

        String rawBody;
        try {
            rawBody = readExactUtf8(session.getInputStream(), contentLength);
        } catch (IOException exception) {
            return error(Status.BAD_REQUEST, "Could not read cancel payload");
        }

        Map<String, String> fields;
        try {
            fields = JsonObjectParser.parseFlatObject(rawBody);
        } catch (IllegalArgumentException exception) {
            return error(Status.BAD_REQUEST, "Invalid JSON payload");
        }

        String transferId = normalize(fields.get("transferId"));
        String downloadPath = normalize(fields.get("downloadPath"));
        String fileName = normalize(fields.get("fileName"));
        if (transferId.isEmpty() && downloadPath.isEmpty()) {
            return error(Status.BAD_REQUEST, "transferId or downloadPath is required");
        }

        String sender = normalizeOrDefault(fields.get("sender"), "DESKTOP");
        String peerName = normalizeOrDefault(fields.get("peerName"), "Desktop");

        if (!transferId.isEmpty()) {
            activeTransfers.cancel(transferId);
        }
        if (!downloadPath.isEmpty()) {
            String offerId = offerIdFromPath(downloadPath);
            if (!offerId.isEmpty()) {
                activeTransfers.cancel(offerId);
            }
        }

        ChatEvent event = channel.publishTransferCancelled(sender, peerName, fileName, downloadPath, transferId);
        JsonWriter eventJson = new JsonWriter();
        event.writeJson(eventJson);
        return newFixedLengthResponse(Status.OK, JSON, "{\"event\":" + eventJson + "}");
    }

    public static String offerTransferId(int fileId) {
        return "offer-" + fileId;
    }

    private static String offerIdFromPath(String downloadPath) {
        int idx = downloadPath.indexOf("id=");
        if (idx < 0) {
            return "";
        }
        String raw = downloadPath.substring(idx + 3);
        int amp = raw.indexOf('&');
        if (amp >= 0) {
            raw = raw.substring(0, amp);
        }
        try {
            return offerTransferId(Integer.parseInt(raw.trim()));
        } catch (NumberFormatException ignored) {
            return "";
        }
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

    private static String normalize(String value) {
        return value != null ? value.trim() : "";
    }

    private static String normalizeOrDefault(String value, String fallback) {
        String trimmed = normalize(value);
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        return newFixedLengthResponse(status, JSON, body);
    }
}
