package com.codencode.myfi.feature.receive.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** The outcome of attempting to save one incoming file. */
public final class ReceiveResult {
    private final String originalFileName;
    private final String savedFileName;
    private final String savedUri;
    private final String errorMessage;

    private ReceiveResult(
            @NonNull String originalFileName,
            @Nullable String savedFileName,
            @Nullable String savedUri,
            @Nullable String errorMessage
    ) {
        this.originalFileName = originalFileName;
        this.savedFileName = savedFileName;
        this.savedUri = savedUri;
        this.errorMessage = errorMessage;
    }

    @NonNull
    public static ReceiveResult success(@NonNull String originalFileName, @NonNull String savedFileName) {
        return success(originalFileName, savedFileName, null);
    }

    @NonNull
    public static ReceiveResult success(
            @NonNull String originalFileName,
            @NonNull String savedFileName,
            @Nullable String savedUri
    ) {
        return new ReceiveResult(originalFileName, savedFileName, savedUri, null);
    }

    @NonNull
    public static ReceiveResult failure(@NonNull String originalFileName, @NonNull String errorMessage) {
        return new ReceiveResult(originalFileName, null, null, errorMessage);
    }

    public boolean isSuccess() {
        return savedFileName != null;
    }

    @NonNull
    public String getOriginalFileName() {
        return originalFileName;
    }

    @Nullable
    public String getSavedFileName() {
        return savedFileName;
    }

    @Nullable
    public String getSavedUri() {
        return savedUri;
    }

    @Nullable
    public String getErrorMessage() {
        return errorMessage;
    }
}
