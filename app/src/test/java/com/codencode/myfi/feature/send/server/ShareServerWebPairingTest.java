package com.codencode.myfi.feature.send.server;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.codencode.myfi.core.format.JsonObjectParser;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public class ShareServerWebPairingTest {

    private ShareServer server;

    @Before
    public void startServer() throws IOException {
        server = new ShareServer(0, null, file ->
                ReceiveResult.failure(file.getOriginalFileName(), "unused"));
        server.start();
    }

    @After
    public void stopServer() {
        server.stop();
    }

    @Test
    public void requestApproveAndSession_issuesHttpOnlyCookieAndAuthenticates() throws Exception {
        AtomicReference<String> notifiedId = new AtomicReference<>();
        AtomicReference<String> notifiedName = new AtomicReference<>();
        server.getWebPairingManager().setRequestListener((id, name) -> {
            notifiedId.set(id);
            notifiedName.set(name);
        });

        HttpResponse createResp = request(
                "POST",
                "/api/pair/request",
                "{\"clientName\":\"Chrome on Windows\"}",
                null
        );
        assertEquals(200, createResp.code);
        Map<String, String> created = JsonObjectParser.parseFlatObject(createResp.body);
        String requestId = created.get("requestId");
        assertNotNull(requestId);
        assertEquals("Chrome on Windows", created.get("clientName"));
        assertEquals("PENDING", created.get("status"));
        assertEquals(requestId, notifiedId.get());
        assertEquals("Chrome on Windows", notifiedName.get());

        // Before approval: status is PENDING and no cookie is issued
        HttpResponse pendingStatus = request("GET", "/api/pair/status?id=" + requestId, null, null);
        assertEquals(200, pendingStatus.code);
        assertEquals("PENDING", JsonObjectParser.parseFlatObject(pendingStatus.body).get("status"));
        assertNull(pendingStatus.setCookie);

        // Session without cookie is unauthenticated
        HttpResponse noSession = request("GET", "/api/pair/session", null, null);
        assertEquals(200, noSession.code);
        assertTrue(noSession.body.contains("\"authenticated\":false"));

        // Approve on Android
        server.getWebPairingManager().approveRequest(requestId);

        HttpResponse approvedStatus = request("GET", "/api/pair/status?id=" + requestId, null, null);
        assertEquals(200, approvedStatus.code);
        assertEquals("APPROVED", JsonObjectParser.parseFlatObject(approvedStatus.body).get("status"));
        assertNotNull(approvedStatus.setCookie);
        assertTrue(approvedStatus.setCookie.startsWith("myfi_session="));
        assertTrue(approvedStatus.setCookie.contains("HttpOnly"));
        assertTrue(approvedStatus.setCookie.contains("SameSite=Lax"));

        String cookiePair = approvedStatus.setCookie.split(";", 2)[0];
        HttpResponse validSession = request("GET", "/api/pair/session", null, cookiePair);
        assertEquals(200, validSession.code);
        assertTrue(validSession.body.contains("\"authenticated\":true"));
        assertTrue(validSession.body.contains("\"clientName\":\"Chrome on Windows\""));
    }

    @Test
    public void declineRequest_marksDeclinedAndDoesNotIssueCookie() throws Exception {
        HttpResponse createResp = request("POST", "/api/pair/request", "{\"clientName\":\"Safari on Mac\"}", null);
        assertEquals(200, createResp.code);
        String requestId = JsonObjectParser.parseFlatObject(createResp.body).get("requestId");

        server.getWebPairingManager().declineRequest(requestId);

        HttpResponse declinedStatus = request("GET", "/api/pair/status?id=" + requestId, null, null);
        assertEquals(200, declinedStatus.code);
        assertEquals("DECLINED", JsonObjectParser.parseFlatObject(declinedStatus.body).get("status"));
        assertNull(declinedStatus.setCookie);
    }

    @Test
    public void invalidRequests_returnExpectedErrorCodes() throws Exception {
        assertEquals(405, request("GET", "/api/pair/request", null, null).code);
        assertEquals(405, request("POST", "/api/pair/status?id=abc", "{}", null).code);
        assertEquals(400, request("GET", "/api/pair/status", null, null).code);
        assertEquals(404, request("GET", "/api/pair/status?id=missing", null, null).code);
    }

    private HttpResponse request(String method, String path, String jsonBody, String cookie) throws IOException {
        URL url = new URL("http://127.0.0.1:" + server.getListeningPort() + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setReadTimeout(3000);
        conn.setRequestMethod(method);
        if (cookie != null) {
            conn.setRequestProperty("Cookie", cookie);
        }
        try {
            if (jsonBody != null) {
                byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setFixedLengthStreamingMode(bytes.length);
                conn.setDoOutput(true);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int code = conn.getResponseCode();
            String setCookie = conn.getHeaderField("Set-Cookie");
            InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = stream != null ? new String(stream.readAllBytes(), StandardCharsets.UTF_8) : "";
            return new HttpResponse(code, body, setCookie);
        } finally {
            conn.disconnect();
        }
    }

    private static final class HttpResponse {
        final int code;
        final String body;
        final String setCookie;

        HttpResponse(int code, String body, String setCookie) {
            this.code = code;
            this.body = body;
            this.setCookie = setCookie;
        }
    }
}
