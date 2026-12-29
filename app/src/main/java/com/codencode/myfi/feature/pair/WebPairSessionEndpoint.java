package com.codencode.myfi.feature.pair;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Method;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;

/**
 * Handles {@code GET /api/pair/session} so the browser can check if it already has an approved session.
 */
public final class WebPairSessionEndpoint implements HttpEndpoint {

    private static final String JSON = "application/json; charset=utf-8";

    private final WebPairingManager pairingManager;

    public WebPairSessionEndpoint(WebPairingManager pairingManager) {
        this.pairingManager = pairingManager;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.GET) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Use GET to check session");
            response.addHeader("Allow", "GET");
            return response;
        }

        WebPairingManager.SessionInfo info = pairingManager.getSessionFromCookieHeader(
                session.getHeaders().get("cookie")
        );

        JsonWriter json = new JsonWriter()
                .beginObject()
                .field("authenticated", info != null);
        if (info != null) {
            json.field("clientName", info.clientName);
        }
        String body = json.endObject().toString();

        Response response = newFixedLengthResponse(Status.OK, JSON, body);
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        return newFixedLengthResponse(status, JSON, body);
    }
}
