package com.codencode.myfi.feature.send.server;

import static org.junit.Assert.assertEquals;

import com.codencode.myfi.feature.send.domain.SharedFile;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import fi.iki.elonen.NanoHTTPD;

public class FileListJsonEndpointTest {

    @Test
    public void handle_returnsEmptyJsonArrayWhenNoFilesShared() throws Exception {
        FileListJsonEndpoint endpoint = new FileListJsonEndpoint(Collections.emptyList());

        NanoHTTPD.Response response = endpoint.handle(null);

        assertEquals(NanoHTTPD.Response.Status.OK, response.getStatus());
        assertEquals("application/json", response.getMimeType());
        assertEquals("[]", readBody(response));
    }

    @Test
    public void handle_serializesSharedFilesWithEscapedCharactersAndMetadata() throws Exception {
        List<SharedFile> files = Arrays.asList(
                new SharedFile("photo.jpg", null, "image/jpeg", 1536, false, 0),
                new SharedFile("notes \"draft\"\\v1", null, null, 0, true, 1)
        );
        FileListJsonEndpoint endpoint = new FileListJsonEndpoint(files);

        NanoHTTPD.Response response = endpoint.handle(null);

        assertEquals(NanoHTTPD.Response.Status.OK, response.getStatus());
        assertEquals("application/json", response.getMimeType());

        String expected = "["
                + "{\"id\":0,\"name\":\"photo.jpg\",\"size\":\"1.50 KB\",\"sizeBytes\":1536,\"mimeType\":\"image/jpeg\",\"directory\":false,\"downloadPath\":\"/get-file?id=0\"},"
                + "{\"id\":1,\"name\":\"notes \\\"draft\\\"\\\\v1\",\"size\":\"0 B\",\"sizeBytes\":0,\"mimeType\":\"\",\"directory\":true,\"downloadPath\":\"/get-file?id=1\"}"
                + "]";
        assertEquals(expected, readBody(response));
    }

    private static String readBody(NanoHTTPD.Response response) throws Exception {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(response.getData(), StandardCharsets.UTF_8))) {
            return reader.lines().collect(Collectors.joining("\n"));
        }
    }
}
