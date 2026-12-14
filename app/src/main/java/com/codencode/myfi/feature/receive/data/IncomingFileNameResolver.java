package com.codencode.myfi.feature.receive.data;

import androidx.annotation.NonNull;

final class IncomingFileNameResolver {
    private IncomingFileNameResolver() {
    }

    @NonNull
    static String withCollisionSuffix(@NonNull String fileName, int sequence) {
        if (sequence < 1) {
            throw new IllegalArgumentException("sequence must be at least one");
        }

        int extensionStart = fileName.lastIndexOf('.');
        if (extensionStart <= 0 || extensionStart == fileName.length() - 1) {
            return fileName + " (" + sequence + ")";
        }

        return fileName.substring(0, extensionStart)
                + " (" + sequence + ")"
                + fileName.substring(extensionStart);
    }
}
