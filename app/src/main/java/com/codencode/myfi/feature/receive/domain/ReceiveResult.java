package com.codencode.myfi.feature.receive.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** The outcome of attempting to save one incoming file. */
public final class ReceiveResult {
    private final String originalFileName;
    private final String savedFileName;
    private final String errorMessage;

    private ReceiveResult(
            @NonNull String originalFileName,
            @Nullable String savedFileName,
            @Nullable String errorMessage
    ) {
        this.originalFileName = originalFileName;
        this.savedFileName = savedFileName;
        this.errorMessage = errorMessage;
    }

    @NonNull
    public static ReceiveResult success(@NonNull String originalFileName, @NonNull String savedFileName) {
        return new ReceiveResult(originalFileName, savedFileName, null);
    }

    @NonNull
    public static ReceiveResult failure(@NonNull String originalFileName, @NonNull String errorMessage) {
        return new ReceiveResult(originalFileName, null, errorMessage);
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
