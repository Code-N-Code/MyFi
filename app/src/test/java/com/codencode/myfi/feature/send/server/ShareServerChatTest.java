package com.codencode.myfi.feature.send.server;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.codencode.myfi.feature.chat.server.ChatEvent;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class ShareServerChatTest {

    private ShareServer server;

    @Before
    public void startServer() throws IOException {
        server = new ShareServer(0, null, file -> ReceiveResult.success(file.getOriginalFileName(), file.getOriginalFileName()));
        server.start();
    }

    @After
    public void stopServer() {
        server.stop();
    }

    @Test
    public void postMessage_publishesToChannelAndReturnsViaEventsEndpoint() throws Exception {
        String payload = "{\"sender\":\"DESKTOP\",\"peerName\":\"Danis-PC\",\"text\":\"Hello \\\"MyFi\\\"!\"}";
        String postResponse = request("POST", "/api/chat/message", "application/json; charset=utf-8", payload, 200);

        assertTrue(postResponse.contains("\"seq\":1"));
        assertTrue(postResponse.contains("\"sender\":\"DESKTOP\""));
        assertTrue(postResponse.contains("\"text\":\"Hello \\\"MyFi\\\"!\""));

        String eventsResponse = request("GET", "/api/chat/events?since=0&waitMs=0", null, null, 200);
        assertTrue(eventsResponse.startsWith("{\"latestSeq\":1,\"events\":["));
        assertTrue(eventsResponse.contains("\"type\":\"TEXT\""));
        assertTrue(eventsResponse.contains("\"peerName\":\"Danis-PC\""));
    }

    @Test
    public void postMessage_rejectsBlankTextWithBadRequest() throws Exception {
        String payload = "{\"sender\":\"DESKTOP\",\"text\":\"   \"}";
        String response = request("POST", "/api/chat/message", "application/json", payload, 400);
        assertTrue(response.contains("\"error\""));
    }

    @Test
    public void getEvents_longPollWakesWhenPhonePublishesText() throws Exception {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<String> pollResponse = new AtomicReference<>();

        Thread poller = new Thread(() -> {
            try {
                pollResponse.set(request("GET", "/api/chat/events?since=0&waitMs=5000", null, null, 200));
            } catch (Exception e) {
                throw new AssertionError(e);
            } finally {
                finished.countDown();
            }
        });
        poller.start();

        Thread.sleep(80);
        ChatEvent published = server.getChatEventChannel().publishText("PHONE", "Danis-PC", "From phone");
        assertEquals(1L, published.seq);

        assertTrue(finished.await(2, TimeUnit.SECONDS));
        assertTrue(pollResponse.get().contains("\"text\":\"From phone\""));
    }

    @Test
    public void getEvents_includesPublishedFileOfferMetadata() throws Exception {
        ChatEvent offer = server.getChatEventChannel().publishFileOffer(
                "PHONE",
                "Danis-PC",
                "report.pdf",
                4096,
                "application/pdf",
                "/get-file?id=3"
        );
        assertEquals(1L, offer.seq);

        String response = request("GET", "/api/chat/events?since=0&waitMs=0", null, null, 200);
        assertTrue(response.contains("\"type\":\"FILE_OFFER\""));
        assertTrue(response.contains("\"fileName\":\"report.pdf\""));
        assertTrue(response.contains("\"sizeBytes\":4096"));
        assertTrue(response.contains("\"downloadPath\":\"/get-file?id=3\""));
    }

    @Test
    public void postCancel_emitsTransferCancelledAndBlocksCancelledFileDownload() throws Exception {
        server.setSharedFiles(java.util.List.of(
                new com.codencode.myfi.feature.send.domain.SharedFile("clip.mp4", null, "video/mp4", 1024, false, 0)
        ));

        String payload = "{\"sender\":\"DESKTOP\",\"peerName\":\"Danis-PC\",\"transferId\":\"offer-0\",\"downloadPath\":\"/get-file?id=0\",\"fileName\":\"clip.mp4\"}";
        String cancelResponse = request("POST", "/api/chat/cancel", "application/json", payload, 200);
        assertTrue(cancelResponse.contains("\"type\":\"TRANSFER_CANCELLED\""));
        assertTrue(cancelResponse.contains("\"fileName\":\"clip.mp4\""));

        String eventsResponse = request("GET", "/api/chat/events?since=0&waitMs=0", null, null, 200);
        assertTrue(eventsResponse.contains("\"type\":\"TRANSFER_CANCELLED\""));
        assertTrue(eventsResponse.contains("\"uploadId\":\"offer-0\""));

        request("GET", "/get-file?id=0", null, null, 409);
    }

    private String request(String method, String path, String contentType, String body, int expectedStatus) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(
                "http://localhost:" + server.getListeningPort() + path
        ).openConnection();
        conn.setRequestMethod(method);
        if (body != null) {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            conn.setDoOutput(true);
            if (contentType != null) {
                conn.setRequestProperty("Content-Type", contentType);
            }
            conn.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = conn.getOutputStream()) {
                out.write(bytes);
            }
        }

        assertEquals(expectedStatus, conn.getResponseCode());
        InputStream stream = expectedStatus >= 400 ? conn.getErrorStream() : conn.getInputStream();
        try (InputStream responseStream = stream) {
            return new String(responseStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
