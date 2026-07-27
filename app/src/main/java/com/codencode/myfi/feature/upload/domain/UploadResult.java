package com.codencode.myfi.feature.upload.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** The outcome of attempting to save one incoming file. */
public final class UploadResult {
    private final String originalFileName;
    private final String savedFileName;
    private final String errorMessage;

    private UploadResult(
            @NonNull String originalFileName,
            @Nullable String savedFileName,
            @Nullable String errorMessage
    ) {
        this.originalFileName = originalFileName;
        this.savedFileName = savedFileName;
        this.errorMessage = errorMessage;
    }

    @NonNull
    public static UploadResult success(@NonNull String originalFileName, @NonNull String savedFileName) {
        return new UploadResult(originalFileName, savedFileName, null);
    }

    @NonNull
    public static UploadResult failure(@NonNull String originalFileName, @NonNull String errorMessage) {
        return new UploadResult(originalFileName, null, errorMessage);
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
    public String getErrorMessage() {
        return errorMessage;
    }
}
