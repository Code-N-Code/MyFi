package com.codencode.myfi.feature.receive.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.InputStream;

/**
 * A single file received from a connected client for storage on this device.
 *
 * <p>The caller retains ownership of {@link #getInputStream()} and must close it after the
 * repository has finished reading it.</p>
 */
public final class IncomingFile {
    private static final String FALLBACK_FILE_NAME = "received-file";

    private final String originalFileName;
    private final String mimeType;
    private final long sizeBytes;
    private final InputStream inputStream;

    public IncomingFile(
            @Nullable String originalFileName,
            @Nullable String mimeType,
            long sizeBytes,
            @NonNull InputStream inputStream
    ) {
        if (sizeBytes < 0) {
            throw new IllegalArgumentException("sizeBytes must not be negative");
        }

        this.originalFileName = sanitizeFileName(originalFileName);
        this.mimeType = normalizeMimeType(mimeType);
        this.sizeBytes = sizeBytes;
        this.inputStream = inputStream;
    }

    @NonNull
    public String getOriginalFileName() {
        return originalFileName;
    }

    @Nullable
    public String getMimeType() {
        return mimeType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    @NonNull
    public InputStream getInputStream() {
        return inputStream;
    }

    /**
     * Removes path components and filesystem-unsafe control characters while retaining a useful
     * display name. The storage implementation will apply its collision policy to this name.
     */
    @NonNull
    public static String sanitizeFileName(@Nullable String fileName) {
        if (fileName == null) {
            return FALLBACK_FILE_NAME;
        }

        String name = fileName.trim().replace('\\', '/');
        int lastPathSeparator = name.lastIndexOf('/');
        if (lastPathSeparator >= 0) {
            name = name.substring(lastPathSeparator + 1);
        }

        name = name.replaceAll("[\\p{Cntrl}/\\\\]", "").trim();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) {
            return FALLBACK_FILE_NAME;
        }

        return name;
    }

    @Nullable
    private static String normalizeMimeType(@Nullable String mimeType) {
        if (mimeType == null) {
            return null;
        }

        String normalized = mimeType.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
