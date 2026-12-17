package com.codencode.myfi.feature.send.server;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.codencode.myfi.feature.chat.server.ChatEvent;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class ShareServerUploadTest {
    private static final String BOUNDARY = "myfi-test-boundary";
    private static final String MULTIPART = "multipart/form-data; boundary=" + BOUNDARY;

    private final List<String> receivedNames = new ArrayList<>();
    private final List<byte[]> receivedBytes = new ArrayList<>();
    private ShareServer server;

    @Before
    public void startServer() throws IOException {
        server = new ShareServer(0, null, file -> {
            String name = file.getOriginalFileName();
            try {
                byte[] bytes = file.getInputStream().readAllBytes();
                assertEquals(bytes.length, file.getSizeBytes());
                synchronized (receivedNames) {
                    receivedNames.add(name);
                    receivedBytes.add(bytes);
                }
            } catch (IOException exception) {
                throw new AssertionError(exception);
            }
        return "blocked.txt".equals(name)
                ? ReceiveResult.failure(name, "Storage is full")
                : ReceiveResult.success(name, name, "content://downloads/" + name);
        });
        server.start();
    }

    @After
    public void stopServer() {
        server.stop();
    }

    @Test
    public void upload_savesMultipleFilesAndReportsEachResult() throws IOException {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        byte[] binary = ("\u0000\u0001bytes-" + BOUNDARY).getBytes(StandardCharsets.UTF_8);
        addFile(body, "files", "café.bin", binary);
        addFile(body, "files", "empty.txt", new byte[0]);
        addFile(body, "files", "blocked.txt", new byte[]{9});

        String response = request("/upload", MULTIPART, finish(body), 200);

        synchronized (receivedNames) {
            assertEquals(List.of("café.bin", "empty.txt", "blocked.txt"), receivedNames);
            assertArrayEquals(binary, receivedBytes.get(0));
            assertArrayEquals(new byte[0], receivedBytes.get(1));
            assertArrayEquals(new byte[]{9}, receivedBytes.get(2));
        }
        assertEquals("{\"uploads\":[{\"originalFileName\":\"café.bin\",\"success\":true,"
                + "\"savedFileName\":\"café.bin\"},{\"originalFileName\":\"empty.txt\",\"success\":true,"
                + "\"savedFileName\":\"empty.txt\"},{\"originalFileName\":\"blocked.txt\","
                + "\"success\":false,\"error\":\"Storage is full\"}]}", response);
    }

    @Test
    public void upload_rejectsMalformedRequestsBeforeSavingAnyFiles() throws IOException {
        request("/upload", "text/plain", new byte[]{1}, 415);
        request("/upload", "multipart/form-data", new byte[]{1}, 400);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        addFile(body, "files", "valid.txt", new byte[]{1});
        addFile(body, "other", "invalid.txt", new byte[]{2});
        request("/upload", MULTIPART, finish(body), 400);
        ByteArrayOutputStream incomplete = new ByteArrayOutputStream();
        addFile(incomplete, "files", "unfinished.txt", new byte[]{1});
        request("/upload", MULTIPART, incomplete.toByteArray(), 400);

        synchronized (receivedNames) {
            assertTrue(receivedNames.isEmpty());
        }
    }

    @Test
    public void upload_rejectsOversizedRequestBeforeReadingBody() throws IOException {
        try (Socket socket = new Socket("127.0.0.1", server.getListeningPort())) {
            socket.setSoTimeout(3000);
            socket.getOutputStream().write(("POST /upload HTTP/1.1\r\nHost: localhost\r\n"
                    + "Content-Type: " + MULTIPART + "\r\nContent-Length: 3001048577\r\n"
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(response, response.startsWith("HTTP/1.1 413 "));
        }
    }

    @Test
    public void upload_requiresPostAndPreservesExistingRoutes() throws IOException {
        assertEquals("{\"error\":\"Uploads require a POST request\"}", request("/upload", null, null, 405));
        assertEquals("[]", request("/api/files", null, null, 200));
        request("/get-file?id=0", null, null, 404);
        request("/download", null, null, 404);
    }

    @Test
    public void upload_publishesFileReceivedEventsOnlyForSuccessfulUploads() throws Exception {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        addFile(body, "files", "photo.jpg", new byte[]{1, 2, 3, 4});
        addFile(body, "files", "blocked.txt", new byte[]{9});

        request("/upload", MULTIPART, finish(body), 200, "Danis-PC");

        List<ChatEvent> events = server.getChatEventChannel().getEventsSince(0L, 0L).events;
        assertEquals(1, events.size());
        ChatEvent event = events.get(0);
        assertEquals(ChatEvent.Type.FILE_RECEIVED, event.type);
        assertEquals("DESKTOP", event.sender);
        assertEquals("Danis-PC", event.peerName);
        assertEquals("photo.jpg", event.fileName);
        assertEquals(4L, event.sizeBytes);
        assertEquals("image/jpeg", event.mimeType);
        assertEquals("content://downloads/photo.jpg", event.localUri);
    }

    @Test
    public void upload_notifiesListenerWhenUploadStartsAndCompletes() throws Exception {
        List<String> lifecycle = new ArrayList<>();
        server.setDownloadProgressListener(new ShareServerEventListener() {
            @Override
            public void onDownloadProgress(int percentage, String speed) {
            }

            @Override
            public void onUploadStarted(String uploadId, String peerName, String fileName, long totalBytes, String mimeType) {
                lifecycle.add("START:" + peerName + ":" + fileName + ":" + totalBytes + ":" + mimeType);
            }

            @Override
            public void onUploadCompleted(String uploadId, String fileName, long sizeBytes, String mimeType, boolean success) {
                lifecycle.add("DONE:" + fileName + ":" + sizeBytes + ":" + success);
            }
        });

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        addFile(body, "files", "clip.mp4", new byte[]{1, 2, 3, 4, 5});

        request("/upload", MULTIPART, finish(body), 200, "Danis-PC", 5L);

        assertEquals(
                List.of(
                        "START:Danis-PC:clip.mp4:5:video/mp4",
                        "DONE:clip.mp4:5:true"
                ),
                lifecycle
        );
    }

    @Test
    public void upload_blocksUploadWhenCancelledBeforehand() throws Exception {
        server.getActiveTransfers().cancel("cancelled-up-1");

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        addFile(body, "files", "ignored.bin", new byte[]{1, 2, 3});
        request("/upload", MULTIPART, finish(body), 409, "Danis-PC", 3L, "cancelled-up-1");

        synchronized (receivedNames) {
            assertTrue(receivedNames.isEmpty());
        }
    }

    private String request(String path, String contentType, byte[] body, int status) throws IOException {
        return request(path, contentType, body, status, null, -1L, null);
    }

    private String request(String path, String contentType, byte[] body, int status, String peerName) throws IOException {
        return request(path, contentType, body, status, peerName, -1L, null);
    }

    private String request(String path, String contentType, byte[] body, int status, String peerName, long fileSize) throws IOException {
        return request(path, contentType, body, status, peerName, fileSize, null);
    }

    private String request(
            String path,
            String contentType,
            byte[] body,
            int status,
            String peerName,
            long fileSize,
            String uploadId
    ) throws IOException {
        URL url = new URL("http://127.0.0.1:" + server.getListeningPort() + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setReadTimeout(3000);
        try {
            if (body != null) {
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", contentType);
                if (peerName != null) {
                    connection.setRequestProperty("X-MyFi-Peer", peerName);
                }
                if (fileSize > 0) {
                    connection.setRequestProperty("X-MyFi-File-Size", String.valueOf(fileSize));
                }
                if (uploadId != null) {
                    connection.setRequestProperty("X-MyFi-Upload-Id", uploadId);
                }
                connection.setFixedLengthStreamingMode(body.length);
                connection.setDoOutput(true);
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body);
                }
            }
            assertEquals(status, connection.getResponseCode());
            try (InputStream response = status >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                return new String(response.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void addFile(ByteArrayOutputStream body, String field, String name, byte[] bytes) {
        append(body, "--" + BOUNDARY + "\r\nContent-Disposition: form-data; name=\""
                + field + "\"; filename=\"" + name + "\"\r\nContent-Type: application/octet-stream\r\n\r\n");
        body.write(bytes, 0, bytes.length);
        append(body, "\r\n");
    }

    private static byte[] finish(ByteArrayOutputStream body) {
        append(body, "--" + BOUNDARY + "--\r\n");
        return body.toByteArray();
    }

    private static void append(ByteArrayOutputStream body, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        body.write(bytes, 0, bytes.length);
    }
}
