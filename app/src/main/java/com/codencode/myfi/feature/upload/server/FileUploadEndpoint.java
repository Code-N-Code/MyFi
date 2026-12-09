package com.codencode.myfi.feature.upload.server;

import androidx.annotation.NonNull;

import com.codencode.myfi.feature.upload.data.IncomingFileRepository;
import com.codencode.myfi.feature.upload.domain.IncomingFile;
import com.codencode.myfi.feature.upload.domain.UploadResult;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

/** Accepts multipart browser uploads and saves every selected file independently. */
public final class FileUploadEndpoint implements com.codencode.myfi.core.http.HttpEndpoint {
    private static final String FILE_FIELD_NAME = "files";
    private static final long MAX_FILE_SIZE_BYTES = 1024L * 1024L * 1024L;

    private final IncomingFileRepository incomingFileRepository;

    public FileUploadEndpoint(@NonNull IncomingFileRepository incomingFileRepository) {
        this.incomingFileRepository = incomingFileRepository;
    }

    @NonNull
    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session) {
        if (session.getMethod() != NanoHTTPD.Method.POST) {
            return UploadResponseFactory.error(
                    NanoHTTPD.Response.Status.METHOD_NOT_ALLOWED,
                    "Uploads require a POST request"
            );
        }

        String contentType = session.getHeaders().get("content-type");
        if (contentType == null
                || !contentType.toLowerCase(Locale.US).startsWith("multipart/form-data")) {
            return UploadResponseFactory.error(
                    NanoHTTPD.Response.Status.UNSUPPORTED_MEDIA_TYPE,
                    "Uploads must use multipart/form-data"
            );
        }

        Map<String, String> temporaryFiles = new HashMap<>();
        try {
            session.parseBody(temporaryFiles);
        } catch (IOException | NanoHTTPD.ResponseException exception) {
            return UploadResponseFactory.error(
                    NanoHTTPD.Response.Status.BAD_REQUEST,
                    "Could not read the uploaded files"
            );
        }

        List<String> filePaths = getFilePaths(temporaryFiles);
        List<String> originalFileNames = session.getParameters().get(FILE_FIELD_NAME);
        if (filePaths.isEmpty() || originalFileNames == null || originalFileNames.size() != filePaths.size()) {
            return UploadResponseFactory.error(
                    NanoHTTPD.Response.Status.BAD_REQUEST,
                    "Select at least one file to upload"
            );
        }

        List<UploadResult> results = new ArrayList<>();
        for (int index = 0; index < filePaths.size(); index++) {
            File temporaryFile = new File(filePaths.get(index));
            String originalFileName = originalFileNames.get(index);
            if (temporaryFile.length() > MAX_FILE_SIZE_BYTES) {
                return UploadResponseFactory.error(
                        NanoHTTPD.Response.Status.PAYLOAD_TOO_LARGE,
                        "Each uploaded file must be 1 GB or smaller"
                );
            }

            try (FileInputStream inputStream = new FileInputStream(temporaryFile)) {
                results.add(incomingFileRepository.save(new IncomingFile(
                        originalFileName,
                        null,
                        temporaryFile.length(),
                        inputStream
                )));
            } catch (IOException exception) {
                results.add(UploadResult.failure(
                        IncomingFile.sanitizeFileName(originalFileName),
                        "Could not read the uploaded file"
                ));
            }
        }

        return UploadResponseFactory.results(results);
    }

    @NonNull
    private List<String> getFilePaths(@NonNull Map<String, String> temporaryFiles) {
        List<String> paths = new ArrayList<>();
        int fileNumber = 1;
        while (true) {
            String fieldName = fileNumber == 1 ? FILE_FIELD_NAME : FILE_FIELD_NAME + fileNumber;
            String path = temporaryFiles.get(fieldName);
            if (path == null) {
                return paths;
            }
            paths.add(path);
            fileNumber++;
        }
    }
}
