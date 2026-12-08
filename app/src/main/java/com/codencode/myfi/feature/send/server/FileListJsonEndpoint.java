package com.codencode.myfi.feature.send.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.send.domain.SharedFile;

import java.util.List;

import fi.iki.elonen.NanoHTTPD;

public class FileListJsonEndpoint implements HttpEndpoint {
    private final List<SharedFile> sharedFiles;

    public FileListJsonEndpoint(List<SharedFile> sharedFiles) {
        this.sharedFiles = sharedFiles;
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session) {
        return newFixedLengthResponse(
                NanoHTTPD.Response.Status.OK,
                "application/json",
                toJson(sharedFiles)
        );
    }

    static String toJson(List<SharedFile> files) {
        JsonWriter json = new JsonWriter().beginArray();
        for (SharedFile file : files) {
            json.beginObject()
                    .field("id", file.getId())
                    .field("name", file.getName())
                    .field("size", file.getSize())
                    .field("sizeBytes", file.getSizeBytes())
                    .field("mimeType", file.getMimeType())
                    .field("directory", file.isDirectory())
                    .field("downloadPath", "/get-file?id=" + file.getId())
                    .endObject();
        }
        return json.endArray().toString();
    }
}
