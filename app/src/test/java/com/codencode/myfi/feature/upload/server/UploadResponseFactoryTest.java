package com.codencode.myfi.feature.upload.server;

import static org.junit.Assert.assertEquals;

import com.codencode.myfi.feature.upload.domain.UploadResult;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import fi.iki.elonen.NanoHTTPD;
import org.junit.Test;

public class UploadResponseFactoryTest {

    @Test
    public void results_returnsEscapedJsonForSuccessfulAndFailedFiles() throws Exception {
        NanoHTTPD.Response response = UploadResponseFactory.results(Arrays.asList(
                UploadResult.success("photo\"1.jpg", "photo (1).jpg"),
                UploadResult.failure("notes.txt", "Storage is full")
        ));

        assertEquals(NanoHTTPD.Response.Status.OK, response.getStatus());
        assertEquals(
                "{\"uploads\":[{\"originalFileName\":\"photo\\\"1.jpg\",\"success\":true,"
                        + "\"savedFileName\":\"photo (1).jpg\"},{\"originalFileName\":\"notes.txt\","
                        + "\"success\":false,\"error\":\"Storage is full\"}]}",
                readResponse(response)
        );
    }

    @Test
    public void error_returnsRequestedStatusAndMessage() throws Exception {
        NanoHTTPD.Response response = UploadResponseFactory.error(
                NanoHTTPD.Response.Status.BAD_REQUEST,
                "Select a file"
        );

        assertEquals(NanoHTTPD.Response.Status.BAD_REQUEST, response.getStatus());
        assertEquals("{\"error\":\"Select a file\"}", readResponse(response));
    }

    private String readResponse(NanoHTTPD.Response response) throws IOException {
        try (InputStream inputStream = response.getData();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[256];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
            }
            return outputStream.toString("UTF-8");
        }
    }
}
