package com.codencode.myfi.feature.receive.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.receive.data.IncomingFileRepository;
import com.codencode.myfi.feature.receive.domain.IncomingFile;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Method;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;
import fi.iki.elonen.NanoHTTPD.ResponseException;

/** Receives files sent as repeated multipart fields named {@code files}. */
public final class FileUploadEndpoint implements HttpEndpoint {
    private static final String FILE_FIELD = "files";
    private static final String JSON = "application/json; charset=utf-8";
    private static final long MAX_REQUEST_BYTES = 1024L * 1024L * 1024L;
    private static final Pattern CHARSET_PARAMETER = Pattern.compile(
            ";\\s*charset\\s*=", Pattern.CASE_INSENSITIVE);

    private final IncomingFileRepository incomingFiles;

    public FileUploadEndpoint(IncomingFileRepository incomingFiles) {
        this.incomingFiles = incomingFiles;
    }

    @Override
    public Response handle(IHTTPSession session) {
        if (session.getMethod() != Method.POST) {
            Response response = error(Status.METHOD_NOT_ALLOWED, "Uploads require a POST request");
            response.addHeader("Allow", "POST");
            return response;
        }

        Map<String, String> headers = session.getHeaders();
        String contentType = headers.get("content-type");
        if (contentType == null || !"multipart/form-data".equalsIgnoreCase(
                contentType.split(";", 2)[0].trim())) {
            return error(Status.UNSUPPORTED_MEDIA_TYPE, "Uploads must use multipart/form-data");
        }
        if (headers.containsKey("transfer-encoding") || !headers.containsKey("content-length")) {
            return error(Status.LENGTH_REQUIRED, "Uploads require a Content-Length header");
        }

        long requestSize;
        try {
            requestSize = Long.parseLong(headers.get("content-length"));
        } catch (NumberFormatException exception) {
            return error(Status.BAD_REQUEST, "Invalid Content-Length");
        }
        if (requestSize <= 0 || !session.getParameters().isEmpty()) {
            return error(Status.BAD_REQUEST, "Send files in the request body without query parameters");
        }
        if (requestSize > MAX_REQUEST_BYTES) {
            return error(Status.PAYLOAD_TOO_LARGE, "The multipart request must be 1 GiB or smaller");
        }

        // NanoHTTPD defaults to ASCII, while browser multipart filenames are normally UTF-8.
        if (!CHARSET_PARAMETER.matcher(contentType).find()) {
            headers.put("content-type", contentType + "; charset=UTF-8");
        }

        Map<String, String> temporaryFiles = new HashMap<>();
        try {
            session.parseBody(temporaryFiles);
        } catch (IOException | ResponseException exception) {
            return error(Status.BAD_REQUEST, "Could not read the multipart request");
        }
        if (temporaryFiles.isEmpty()) {
            return error(Status.BAD_REQUEST, "Select at least one file to upload");
        }

        List<String> fileNames = new ArrayList<>();
        List<String> paths = new ArrayList<>();
        for (int index = 0; index < temporaryFiles.size(); index++) {
            // NanoHTTPD stores repeated file fields as files, files1, files2, and so on.
            String key = index == 0 ? FILE_FIELD : FILE_FIELD + index;
            String path = temporaryFiles.get(key);
            List<String> names = session.getParameters().get(key);
            if (path == null || names == null || names.size() != 1
                    || names.get(0) == null || names.get(0).isEmpty()) {
                return error(Status.BAD_REQUEST, "Upload each file in a multipart field named files");
            }
            fileNames.add(names.get(0));
            paths.add(path);
        }

        JsonWriter uploads = new JsonWriter().beginArray();
        for (int index = 0; index < fileNames.size(); index++) {
            ReceiveResult result = save(fileNames.get(index), paths.get(index));
            uploads.beginObject()
                    .field("originalFileName", result.getOriginalFileName())
                    .field("success", result.isSuccess());
            if (result.isSuccess()) {
                uploads.field("savedFileName", result.getSavedFileName());
            } else {
                uploads.field("error", result.getErrorMessage());
            }
            uploads.endObject();
        }
        return newFixedLengthResponse(Status.OK, JSON, "{\"uploads\":" + uploads.endArray() + "}");
    }

    private ReceiveResult save(String fileName, String path) {
        // NanoHTTPD returns an empty path for a named file with zero bytes.
        File file = path.isEmpty() ? null : new File(path);
        try (InputStream input = file == null
                ? new ByteArrayInputStream(new byte[0])
                : new FileInputStream(file)) {
            long size = file == null ? 0 : file.length();
            return incomingFiles.save(new IncomingFile(fileName, null, size, input));
        } catch (IOException exception) {
            return ReceiveResult.failure(IncomingFile.sanitizeFileName(fileName), "Could not read the uploaded file");
        }
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        Response response = newFixedLengthResponse(status, JSON, body);
        response.closeConnection(true);
        return response;
    }
}
