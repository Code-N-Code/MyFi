package com.codencode.myfi.feature.receive.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.codencode.myfi.feature.receive.domain.IncomingFile;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Stores incoming files on this device. */
public interface IncomingFileRepository {
    /**
     * Handle for streaming an incoming file directly into its destination.
     *
     * <p>Callers must call either {@link #commit()} after all bytes have been written or
     * {@link #abort()} if the transfer fails or is cancelled.</p>
     */
    interface PendingIncomingFile extends Closeable {
        @NonNull
        OutputStream openOutputStream() throws IOException;

        long getBytesWritten();

        @NonNull
        ReceiveResult commit();

        void abort();

        @Override
        default void close() {
            abort();
        }
    }

    /**
     * Saves an incoming file and returns a result for that individual file.
     *
     * <p>Implementations must resolve duplicate names without overwriting an existing file.</p>
     */
    @NonNull
    ReceiveResult save(@NonNull IncomingFile incomingFile);

    /**
     * Returns {@code false} if the device definitely lacks space for an incoming transfer.
     */
    default boolean hasSufficientSpace(long requiredBytes) {
        return true;
    }

    /**
     * Opens a streaming destination for an incoming file.
     *
     * <p>The default implementation falls back to a temporary file and delegates to
     * {@link #save(IncomingFile)} so simple lambda-based test repositories keep working.</p>
     */
    @NonNull
    default PendingIncomingFile openForWrite(@NonNull String fileName, @Nullable String mimeType) throws IOException {
        File tempFile = File.createTempFile("myfi-upload-", ".tmp");
        String safeName = IncomingFile.sanitizeFileName(fileName);
        return new PendingIncomingFile() {
            private OutputStream output;
            private long bytesWritten;
            private boolean finalized;

            @NonNull
            @Override
            public OutputStream openOutputStream() throws IOException {
                FileOutputStream fileOut = new FileOutputStream(tempFile);
                output = new OutputStream() {
                    @Override
                    public void write(int b) throws IOException {
                        fileOut.write(b);
                        bytesWritten++;
                    }

                    @Override
                    public void write(@NonNull byte[] b, int off, int len) throws IOException {
                        fileOut.write(b, off, len);
                        bytesWritten += len;
                    }

                    @Override
                    public void flush() throws IOException {
                        fileOut.flush();
                    }

                    @Override
                    public void close() throws IOException {
                        fileOut.close();
                    }
                };
                return output;
            }

            @Override
            public long getBytesWritten() {
                return bytesWritten;
            }

            @NonNull
            @Override
            public ReceiveResult commit() {
                if (finalized) {
                    return ReceiveResult.failure(safeName, "Upload already finalized");
                }
                finalized = true;
                closeQuietly();
                try (InputStream input = new FileInputStream(tempFile)) {
                    return save(new IncomingFile(safeName, mimeType, tempFile.length(), input));
                } catch (IOException exception) {
                    return ReceiveResult.failure(safeName, "Could not read the uploaded file");
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tempFile.delete();
                }
            }

            @Override
            public void abort() {
                if (finalized) {
                    return;
                }
                finalized = true;
                closeQuietly();
                //noinspection ResultOfMethodCallIgnored
                tempFile.delete();
            }

            private void closeQuietly() {
                if (output != null) {
                    try {
                        output.close();
                    } catch (IOException ignored) {
                    }
                    output = null;
                }
            }
        };
    }
}
