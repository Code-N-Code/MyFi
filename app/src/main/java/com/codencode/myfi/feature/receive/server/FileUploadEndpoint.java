package com.codencode.myfi.feature.receive.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import com.codencode.myfi.core.format.JsonWriter;
import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.receive.data.IncomingFileRepository;
import com.codencode.myfi.feature.receive.domain.IncomingFile;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import org.apache.commons.fileupload2.core.MultipartInput;
import org.apache.commons.fileupload2.core.ParameterParser;
import org.apache.commons.io.input.BoundedInputStream;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Method;
import fi.iki.elonen.NanoHTTPD.Response;
import fi.iki.elonen.NanoHTTPD.Response.Status;

/** Receives files sent as repeated multipart fields named {@code files}. */
public final class FileUploadEndpoint implements HttpEndpoint {
    public static final long MAX_UPLOAD_BYTES = 3_000_000_000L;

    private static final String FILE_FIELD = "files";
    private static final String JSON = "application/json; charset=utf-8";
    private static final long MAX_REQUEST_BYTES = MAX_UPLOAD_BYTES + 1024 * 1024;
    private static final Pattern BOUNDARY = Pattern.compile("[0-9A-Za-z'()+_,./:=? -]{1,70}");
    private static final Logger LOGGER = Logger.getLogger(FileUploadEndpoint.class.getName());

    private final IncomingFileRepository incomingFiles;
    private final ChatEventChannel chatEventChannel;

    public FileUploadEndpoint(IncomingFileRepository incomingFiles) {
        this(incomingFiles, null);
    }

    public FileUploadEndpoint(IncomingFileRepository incomingFiles, ChatEventChannel chatEventChannel) {
        this.incomingFiles = incomingFiles;
        this.chatEventChannel = chatEventChannel;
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
        String[] contentTypeParts = contentType == null ? new String[0] : contentType.split(";", 2);
        if (contentTypeParts.length == 0 || !"multipart/form-data".equalsIgnoreCase(contentTypeParts[0].trim())) {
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
            return uploadTooLarge();
        }

        ParameterParser parameters = new ParameterParser();
        parameters.setLowerCaseNames(true);
        String boundary = contentTypeParts.length == 2
                ? parameters.parse(contentTypeParts[1], ';').get("boundary") : null;
        if (boundary == null || !BOUNDARY.matcher(boundary).matches() || boundary.endsWith(" ")) {
            return error(Status.BAD_REQUEST, "Missing or invalid multipart boundary");
        }

        List<StagedFile> stagedFiles = new ArrayList<>();
        try {
            // NanoHTTPD's multipart parser maps the whole request into a ByteBuffer, which
            // cannot handle uploads above 2 GiB. Read the body in bounded chunks instead.
            BoundedInputStream body = BoundedInputStream.builder()
                    .setInputStream(session.getInputStream())
                    .setMaxCount(requestSize)
                    .setPropagateClose(false)
                    .get();
            MultipartInput multipart = MultipartInput.builder()
                    .setInputStream(body)
                    .setBoundary(boundary.getBytes(StandardCharsets.US_ASCII))
                    .setBufferSize(64 * 1024)
                    .setMaxPartHeaderSize(8 * 1024)
                    .get();
            multipart.setHeaderCharset(StandardCharsets.UTF_8);

            long fileBytes = 0;
            for (boolean hasPart = multipart.skipPreamble(); hasPart; hasPart = multipart.readBoundary()) {
                String fileName = readFileName(multipart.readHeaders(), parameters);
                if (fileName == null) {
                    return error(Status.BAD_REQUEST, "Upload each file in a multipart field named files");
                }

                File temporaryFile = File.createTempFile("myfi-upload-", ".tmp");
                stagedFiles.add(new StagedFile(fileName, temporaryFile));
                try (OutputStream output = new FileOutputStream(temporaryFile)) {
                    fileBytes += multipart.readBodyData(output);
                }
                if (fileBytes > MAX_UPLOAD_BYTES) {
                    return uploadTooLarge();
                }
            }
            if (stagedFiles.isEmpty()) {
                return error(Status.BAD_REQUEST, "Select at least one file to upload");
            }
            if (body.getCount() < requestSize) {
                byte[] remainder = new byte[8192];
                while (body.read(remainder) != -1) {
                    // Consume any multipart epilogue before the next HTTP request.
                }
                if (body.getCount() < requestSize) {
                    return error(Status.BAD_REQUEST, "The upload ended before the request was complete");
                }
            }
            String peerHeader = headers.get("x-myfi-peer");
            String peerName = peerHeader != null && !peerHeader.trim().isEmpty()
                    ? peerHeader.trim() : "Desktop";
            return results(stagedFiles, peerName);
        } catch (IOException exception) {
            return error(Status.BAD_REQUEST, "Could not read or stage the multipart upload");
        } finally {
            for (StagedFile file : stagedFiles) {
                if (!file.data.delete()) {
                    LOGGER.warning("Could not remove a temporary upload file");
                }
            }
        }
    }

    private static String readFileName(String headers, ParameterParser parameters) {
        for (String header : headers.split("\r\n")) {
            int separator = header.indexOf(':');
            if (separator < 0 || !"Content-Disposition".equalsIgnoreCase(header.substring(0, separator).trim())) {
                continue;
            }
            String[] parts = header.substring(separator + 1).split(";", 2);
            if (parts.length != 2 || !"form-data".equalsIgnoreCase(parts[0].trim())) {
                return null;
            }
            Map<String, String> fields = parameters.parse(parts[1], ';');
            String fileName = fields.get("filename");
            return FILE_FIELD.equals(fields.get("name")) && fileName != null && !fileName.isEmpty()
                    ? fileName : null;
        }
        return null;
    }

    private Response results(List<StagedFile> stagedFiles, String peerName) {
        JsonWriter uploads = new JsonWriter().beginArray();
        for (StagedFile file : stagedFiles) {
            long sizeBytes = file.data.length();
            ReceiveResult result = save(file);
            uploads.beginObject()
                    .field("originalFileName", result.getOriginalFileName())
                    .field("success", result.isSuccess());
            if (result.isSuccess()) {
                uploads.field("savedFileName", result.getSavedFileName());
                if (chatEventChannel != null) {
                    String savedName = result.getSavedFileName();
                    chatEventChannel.publishFileReceived(
                            "DESKTOP",
                            peerName,
                            savedName,
                            sizeBytes,
                            inferMimeType(savedName),
                            result.getSavedUri()
                    );
                }
            } else {
                uploads.field("error", result.getErrorMessage());
            }
            uploads.endObject();
        }
        return newFixedLengthResponse(Status.OK, JSON, "{\"uploads\":" + uploads.endArray() + "}");
    }

    private static String inferMimeType(String fileName) {
        if (fileName == null) {
            return "application/octet-stream";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "application/octet-stream";
        }
        String ext = fileName.substring(dot + 1).toLowerCase();
        switch (ext) {
            case "jpg":
            case "jpeg":
                return "image/jpeg";
            case "png":
                return "image/png";
            case "gif":
                return "image/gif";
            case "webp":
                return "image/webp";
            case "heic":
                return "image/heic";
            case "mp4":
            case "m4v":
                return "video/mp4";
            case "mkv":
                return "video/x-matroska";
            case "mov":
                return "video/quicktime";
            case "webm":
                return "video/webm";
            case "avi":
                return "video/x-msvideo";
            case "mp3":
                return "audio/mpeg";
            case "wav":
                return "audio/wav";
            case "m4a":
                return "audio/mp4";
            case "aac":
                return "audio/aac";
            case "ogg":
                return "audio/ogg";
            case "flac":
                return "audio/flac";
            case "pdf":
                return "application/pdf";
            default:
                return "application/octet-stream";
        }
    }

    private ReceiveResult save(StagedFile file) {
        try (InputStream input = new FileInputStream(file.data)) {
            return incomingFiles.save(new IncomingFile(file.name, null, file.data.length(), input));
        } catch (IOException exception) {
            return ReceiveResult.failure(IncomingFile.sanitizeFileName(file.name), "Could not read the uploaded file");
        }
    }

    private static Response uploadTooLarge() {
        return error(Status.PAYLOAD_TOO_LARGE, "The total file size must be 3 GB or less");
    }

    private static Response error(Status status, String message) {
        String body = new JsonWriter().beginObject().field("error", message).endObject().toString();
        Response response = newFixedLengthResponse(status, JSON, body);
        response.closeConnection(true);
        return response;
    }

    private static final class StagedFile {
        private final String name;
        private final File data;

        private StagedFile(String name, File data) {
            this.name = name;
            this.data = data;
        }
    }
}
