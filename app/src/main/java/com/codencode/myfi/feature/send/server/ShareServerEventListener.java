package com.codencode.myfi.feature.send.server;

public interface ShareServerEventListener {
    void onDownloadProgress(int percentage, String speed);

    default void onFileDownloadProgress(int fileId, int percentage, String speed) {
        onDownloadProgress(percentage, speed);
    }

    default void onUploadStarted(
            String uploadId,
            String peerName,
            String fileName,
            long totalBytes,
            String mimeType
    ) {
    }

    default void onUploadProgress(
            String uploadId,
            int percentage,
            long bytesRead,
            long totalBytes,
            String speed
    ) {
    }

    default void onUploadCompleted(
            String uploadId,
            String fileName,
            long sizeBytes,
            String mimeType,
            boolean success
    ) {
    }
}
