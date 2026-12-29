package com.codencode.myfi.feature.pair;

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
 * Handles {@code POST /api/pair/request} to initiate browser pairing with Android approval.
 */
public final class WebPairRequestEndpoint implements HttpEndpoint {

    private static final String JSON = "application/json; charset=utf-8";
    private static final int MAX_BODY_BYTES = 8 * 1024;

    private final WebPairingManager pairingManager;

    public WebPairRequestEndpoint(WebPairingManager pairingManager) {
        this.pairingManager = pairingManager;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.POST) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Pairing requests require POST");
            response.addHeader("Allow", "POST");
            return response;
        }

        String clientName = "Browser";
        String lengthHeader = session.getHeaders().get("content-length");
        if (lengthHeader != null) {
            int length;
            try {
                length = Integer.parseInt(lengthHeader.trim());
            } catch (NumberFormatException exception) {
                return error(Status.BAD_REQUEST, "Invalid Content-Length");
            }
            if (length < 0 || length > MAX_BODY_BYTES) {
                return error(Status.BAD_REQUEST, "Pairing request body is too large");
            }
            if (length > 0) {
                try {
                    String rawBody = readExactUtf8(session.getInputStream(), length);
                    Map<String, String> fields = JsonObjectParser.parseFlatObject(rawBody);
                    if (fields.containsKey("clientName")) {
                        clientName = fields.get("clientName");
                    }
                } catch (IOException | IllegalArgumentException exception) {
                    return error(Status.BAD_REQUEST, "Invalid pairing request payload");
                }
            }
        }

        WebPairingManager.PairingRequest request = pairingManager.createRequest(clientName);
        String body = new JsonWriter()
                .beginObject()
                .field("requestId", request.requestId)
                .field("clientName", request.clientName)
                .field("status", request.getStatus().name())
                .endObject()
                .toString();

        Response response = newFixedLengthResponse(Status.OK, JSON, body);
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private static String readExactUtf8(InputStream stream, int length) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(length);
        byte[] chunk = new byte[Math.min(2048, length)];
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

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        return newFixedLengthResponse(status, JSON, body);
    }
}
