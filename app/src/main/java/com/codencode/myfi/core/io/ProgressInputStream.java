package com.codencode.myfi.core.io;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;

public class ProgressInputStream extends FilterInputStream {
    private long totalBytesRead = 0;
    private final long totalSize;
    private int lastNotifiedPercent = -1;
    private final ProgressListener listener;

    private long startTime = -1;
    private long lastTime = -1;
    private long lastBytes = 0;

    public interface ProgressListener {
        void onProgressUpdate(int percentage, long bytesRead, long totalSize, double speedBytesPerSec);
    }

    public ProgressInputStream(InputStream in, long totalSize, ProgressListener listener) {
        super(in);
        this.totalSize = totalSize;
        this.listener = listener;
    }

    @Override
    public int read() throws IOException {
        int b = super.read();
        if (b != -1) {
            updateProgress(1);
        } else {
            notifyCompletedIfNeeded();
        }
        return b;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        int bytesReadThisTime = super.read(b, off, len);
        if (bytesReadThisTime != -1) {
            updateProgress(bytesReadThisTime);
        } else {
            notifyCompletedIfNeeded();
        }
        return bytesReadThisTime;
    }

    @Override
    public void close() throws IOException {
        try {
            super.close();
        } finally {
            if (totalSize <= 0 || totalBytesRead >= totalSize) {
                notifyCompletedIfNeeded();
            }
        }
    }

    private void notifyCompletedIfNeeded() {
        if (listener == null || lastNotifiedPercent >= 100) {
            return;
        }
        long elapsedMs = startTime == -1 ? 1L : Math.max(1L, System.currentTimeMillis() - startTime);
        double speed = totalBytesRead / (elapsedMs / 1000.0);
        lastNotifiedPercent = 100;
        listener.onProgressUpdate(100, totalBytesRead, totalSize, speed);
    }

    private void updateProgress(int bytesReadNow) {
        long currentTime = System.currentTimeMillis();
        if (startTime == -1) {
            startTime = currentTime;
            lastTime = currentTime;
        }

        totalBytesRead += bytesReadNow;
        int currentPercent = (totalSize > 0)
                ? (int) Math.min(100L, (totalBytesRead * 100L) / totalSize)
                : 0;
        boolean completed = totalSize > 0 && totalBytesRead >= totalSize;

        long timeDiff = currentTime - lastTime;
        if (timeDiff >= 750 || (completed && lastNotifiedPercent < 100)) {
            long safeTimeDiff = Math.max(1L, timeDiff);
            double speed = (totalBytesRead - lastBytes) / (safeTimeDiff / 1000.0);

            lastNotifiedPercent = completed ? 100 : currentPercent;
            lastTime = currentTime;
            lastBytes = totalBytesRead;

            if (listener != null) {
                listener.onProgressUpdate(lastNotifiedPercent, totalBytesRead, totalSize, speed);
            }
        }
    }
}
