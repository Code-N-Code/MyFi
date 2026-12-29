package com.codencode.myfi.feature.pair;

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
 * Handles {@code GET /api/pair/status?id=<requestId>} and sets the session cookie on approval.
 */
public final class WebPairStatusEndpoint implements HttpEndpoint {

    private static final String JSON = "application/json; charset=utf-8";

    private final WebPairingManager pairingManager;

    public WebPairStatusEndpoint(WebPairingManager pairingManager) {
        this.pairingManager = pairingManager;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.GET) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Use GET to check pairing status");
            response.addHeader("Allow", "GET");
            return response;
        }

        Map<String, List<String>> params = session.getParameters();
        List<String> idValues = params != null ? params.get("id") : null;
        if (idValues == null || idValues.isEmpty() || idValues.get(0).trim().isEmpty()) {
            return error(Status.BAD_REQUEST, "Query parameter id is required");
        }

        WebPairingManager.PairingRequest request = pairingManager.getRequest(idValues.get(0));
        if (request == null) {
            return error(Status.NOT_FOUND, "Pairing request not found");
        }

        String body = new JsonWriter()
                .beginObject()
                .field("requestId", request.requestId)
                .field("clientName", request.clientName)
                .field("status", request.getStatus().name())
                .endObject()
                .toString();

        Response response = newFixedLengthResponse(Status.OK, JSON, body);
        response.addHeader("Cache-Control", "no-store");

        if (request.getStatus() == WebPairingManager.Status.APPROVED && request.getSessionToken() != null) {
            response.addHeader(
                    "Set-Cookie",
                    WebPairingManager.SESSION_COOKIE_NAME + "=" + request.getSessionToken()
                            + "; Path=/; HttpOnly; SameSite=Lax"
            );
        }

        return response;
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        return newFixedLengthResponse(status, JSON, body);
    }
}
