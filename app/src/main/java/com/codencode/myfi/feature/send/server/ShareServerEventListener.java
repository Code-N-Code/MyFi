package com.codencode.myfi.feature.send.server;

public interface ShareServerEventListener {
    void onDownloadProgress(int percentage, String speed);

    default void onFileDownloadProgress(int fileId, int percentage, String speed) {
        onDownloadProgress(percentage, speed);
    }
}
