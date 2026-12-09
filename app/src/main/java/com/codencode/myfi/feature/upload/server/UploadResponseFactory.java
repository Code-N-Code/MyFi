package com.codencode.myfi.feature.upload.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import androidx.annotation.NonNull;

import com.codencode.myfi.feature.upload.domain.UploadResult;

import java.util.List;

import fi.iki.elonen.NanoHTTPD;

/** Creates JSON responses for the browser upload API. */
public final class UploadResponseFactory {
    private static final String JSON_MIME_TYPE = "application/json; charset=utf-8";

    private UploadResponseFactory() {
    }

    @NonNull
    public static NanoHTTPD.Response results(@NonNull List<UploadResult> uploadResults) {
        StringBuilder body = new StringBuilder("{\"uploads\":[");
        for (int index = 0; index < uploadResults.size(); index++) {
            if (index > 0) {
                body.append(',');
            }

            UploadResult result = uploadResults.get(index);
            body.append("{\"originalFileName\":\"")
                    .append(escape(result.getOriginalFileName()))
                    .append("\",\"success\":")
                    .append(result.isSuccess());
            if (result.isSuccess()) {
                body.append(",\"savedFileName\":\"")
                        .append(escape(result.getSavedFileName()))
                        .append("\"");
            } else {
                body.append(",\"error\":\"")
                        .append(escape(result.getErrorMessage()))
                        .append("\"");
            }
            body.append('}');
        }
        body.append("]}");

        return newFixedLengthResponse(NanoHTTPD.Response.Status.OK, JSON_MIME_TYPE, body.toString());
    }

    @NonNull
    public static NanoHTTPD.Response error(
            @NonNull NanoHTTPD.Response.Status status,
            @NonNull String message
    ) {
        String body = "{\"error\":\"" + escape(message) + "\"}";
        return newFixedLengthResponse(status, JSON_MIME_TYPE, body);
    }

    @NonNull
    private static String escape(@NonNull String value) {
        StringBuilder escaped = new StringBuilder();
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"':
                    escaped.append("\\\"");
                    break;
                case '\\':
                    escaped.append("\\\\");
                    break;
                case '\b':
                    escaped.append("\\b");
                    break;
                case '\f':
                    escaped.append("\\f");
                    break;
                case '\n':
                    escaped.append("\\n");
                    break;
                case '\r':
                    escaped.append("\\r");
                    break;
                case '\t':
                    escaped.append("\\t");
                    break;
                default:
                    if (character < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) character));
                    } else {
                        escaped.append(character);
                    }
                    break;
            }
        }
        return escaped.toString();
    }
}
