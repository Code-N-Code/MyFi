package com.codencode.myfi.feature.receive.data;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.content.ContextCompat;

import com.codencode.myfi.core.format.MimeTypeResolver;
import com.codencode.myfi.feature.receive.domain.IncomingFile;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/** Saves incoming files in the device's public Downloads/MyFi folder. */
public final class DownloadsIncomingFileRepository implements IncomingFileRepository {
    private static final String TAG = "DownloadsIncomingFile";
    private static final String DIRECTORY_NAME = "MyFi";
    private static final String RELATIVE_PATH = Environment.DIRECTORY_DOWNLOADS
            + "/" + DIRECTORY_NAME + "/";
    private static final long MIN_FREE_SPACE_BUFFER_BYTES = 50L * 1024 * 1024;

    private final Context appContext;

    public DownloadsIncomingFileRepository(@NonNull Context context) {
        appContext = context.getApplicationContext();
    }

    @Override
    public boolean hasSufficientSpace(long requiredBytes) {
        if (requiredBytes <= 0L) {
            return true;
        }
        try {
            StatFs statFs = new StatFs(Environment.getDataDirectory().getPath());
            long available = statFs.getAvailableBytes();
            return available >= requiredBytes + MIN_FREE_SPACE_BUFFER_BYTES;
        } catch (RuntimeException exception) {
            Log.w(TAG, "Could not query available storage", exception);
            return true;
        }
    }

    @NonNull
    @Override
    public PendingIncomingFile openForWrite(@NonNull String fileName, @Nullable String mimeType) throws IOException {
        String safeName = IncomingFile.sanitizeFileName(fileName);
        String resolvedMime = mimeType != null && !mimeType.trim().isEmpty()
                ? mimeType.trim()
                : MimeTypeResolver.fromFileName(safeName);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return openMediaStoreForWrite(safeName, resolvedMime);
        }
        return openLegacyDownloadsForWrite(safeName, resolvedMime);
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private PendingIncomingFile openMediaStoreForWrite(String fileName, String mimeType) throws IOException {
        ContentResolver resolver = appContext.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
        values.put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_PATH);
        values.put(MediaStore.Downloads.IS_PENDING, 1);

        Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri item = resolver.insert(collection, values);
        if (item == null) {
            throw new IOException("Could not create the download");
        }

        return new PendingIncomingFile() {
            private OutputStream output;
            private long bytesWritten;
            private boolean finalized;

            @NonNull
            @Override
            public OutputStream openOutputStream() throws IOException {
                OutputStream raw = resolver.openOutputStream(item);
                if (raw == null) {
                    throw new IOException("Could not open the download");
                }
                output = wrapCounting(raw, delta -> bytesWritten += delta);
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
                    return ReceiveResult.failure(fileName, "Upload already finalized");
                }
                finalized = true;
                closeQuietly();
                try {
                    ContentValues completed = new ContentValues();
                    completed.put(MediaStore.Downloads.IS_PENDING, 0);
                    if (resolver.update(item, completed, null, null) != 1) {
                        throw new IOException("Could not publish the download");
                    }

                    String[] projection = {MediaStore.Downloads.DISPLAY_NAME};
                    try (Cursor cursor = resolver.query(item, projection, null, null, null)) {
                        if (cursor == null || !cursor.moveToFirst() || cursor.isNull(0)) {
                            throw new IOException("Could not read the saved filename");
                        }
                        String savedFileName = cursor.getString(0);
                        return ReceiveResult.success(fileName, savedFileName, item.toString());
                    }
                } catch (SecurityException exception) {
                    deleteItemQuietly(resolver, item);
                    Log.w(TAG, "Downloads access denied", exception);
                    return ReceiveResult.failure(fileName, "MyFi needs storage permission to save to Downloads");
                } catch (IOException | IllegalArgumentException | IllegalStateException exception) {
                    deleteItemQuietly(resolver, item);
                    Log.w(TAG, "Could not publish incoming file", exception);
                    return ReceiveResult.failure(fileName, "Could not save the file to Downloads/MyFi");
                }
            }

            @Override
            public void abort() {
                if (finalized) {
                    return;
                }
                finalized = true;
                closeQuietly();
                deleteItemQuietly(resolver, item);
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

    private PendingIncomingFile openLegacyDownloadsForWrite(String fileName, String mimeType) throws IOException {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("Missing WRITE_EXTERNAL_STORAGE");
        }
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            throw new IOException("Downloads storage is unavailable");
        }

        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File directory = new File(downloads, DIRECTORY_NAME);
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create Downloads/MyFi");
        }

        File partFile = new File(directory, ".myfi-" + UUID.randomUUID() + ".part");
        if (!partFile.createNewFile()) {
            throw new IOException("Could not create temporary download file");
        }

        return new PendingIncomingFile() {
            private OutputStream output;
            private long bytesWritten;
            private boolean finalized;

            @NonNull
            @Override
            public OutputStream openOutputStream() throws IOException {
                output = wrapCounting(new FileOutputStream(partFile), delta -> bytesWritten += delta);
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
                    return ReceiveResult.failure(fileName, "Upload already finalized");
                }
                finalized = true;
                closeQuietly();
                try {
                    File destination = new File(directory, fileName);
                    int sequence = 1;
                    while (destination.exists()) {
                        destination = new File(directory, IncomingFileNameResolver.withCollisionSuffix(fileName, sequence++));
                    }
                    if (!partFile.renameTo(destination)) {
                        throw new IOException("Could not finalize download file");
                    }
                    try {
                        MediaScannerConnection.scanFile(
                                appContext,
                                new String[]{destination.getAbsolutePath()},
                                new String[]{mimeType},
                                null
                        );
                    } catch (SecurityException | IllegalStateException exception) {
                        Log.w(TAG, "Saved the download but could not scan it", exception);
                    }
                    return ReceiveResult.success(fileName, destination.getName(), Uri.fromFile(destination).toString());
                } catch (IOException | SecurityException exception) {
                    deleteFileQuietly(partFile);
                    Log.w(TAG, "Could not finalize incoming file", exception);
                    return ReceiveResult.failure(fileName, "Could not save the file to Downloads/MyFi");
                }
            }

            @Override
            public void abort() {
                if (finalized) {
                    return;
                }
                finalized = true;
                closeQuietly();
                deleteFileQuietly(partFile);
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

    private interface ByteCounter {
        void add(long delta);
    }

    private static OutputStream wrapCounting(OutputStream delegate, ByteCounter counter) {
        return new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                delegate.write(b);
                counter.add(1L);
            }

            @Override
            public void write(@NonNull byte[] b, int off, int len) throws IOException {
                delegate.write(b, off, len);
                counter.add(len);
            }

            @Override
            public void flush() throws IOException {
                delegate.flush();
            }

            @Override
            public void close() throws IOException {
                delegate.close();
            }
        };
    }

    private static void deleteItemQuietly(ContentResolver resolver, Uri item) {
        try {
            resolver.delete(item, null, null);
        } catch (RuntimeException exception) {
            Log.w(TAG, "Could not remove incomplete download", exception);
        }
    }

    private static void deleteFileQuietly(File file) {
        try {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Could not remove incomplete download");
            }
        } catch (SecurityException exception) {
            Log.w(TAG, "Could not remove incomplete download", exception);
        }
    }

    @NonNull
    @Override
    public ReceiveResult save(@NonNull IncomingFile incomingFile) {
        String fileName = incomingFile.getOriginalFileName();
        String mimeType = incomingFile.getMimeType();
        if (mimeType == null) {
            mimeType = MimeTypeResolver.fromFileName(fileName);
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return saveWithMediaStore(incomingFile, mimeType);
            }
            return saveToLegacyDownloads(incomingFile, mimeType);
        } catch (SecurityException exception) {
            Log.w(TAG, "Downloads access denied", exception);
            return ReceiveResult.failure(fileName, "MyFi needs storage permission to save to Downloads");
        } catch (IOException | IllegalArgumentException | IllegalStateException exception) {
            Log.w(TAG, "Could not save incoming file", exception);
            return ReceiveResult.failure(fileName, "Could not save the file to Downloads/MyFi");
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private ReceiveResult saveWithMediaStore(IncomingFile incomingFile, String mimeType) throws IOException {
        ContentResolver resolver = appContext.getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, incomingFile.getOriginalFileName());
        values.put(MediaStore.Downloads.MIME_TYPE, mimeType);
        values.put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_PATH);
        values.put(MediaStore.Downloads.IS_PENDING, 1);

        // MediaStore reserves a unique path, including when another app owns the existing file.
        Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri item = resolver.insert(collection, values);
        if (item == null) {
            throw new IOException("Could not create the download");
        }

        boolean saved = false;
        try {
            try (OutputStream output = resolver.openOutputStream(item)) {
                if (output == null) {
                    throw new IOException("Could not open the download");
                }
                copy(incomingFile, output);
            }

            ContentValues completed = new ContentValues();
            completed.put(MediaStore.Downloads.IS_PENDING, 0);
            if (resolver.update(item, completed, null, null) != 1) {
                throw new IOException("Could not publish the download");
            }

            // Publishing can change the display name if the destination already exists.
            String[] projection = {MediaStore.Downloads.DISPLAY_NAME};
            try (Cursor cursor = resolver.query(item, projection, null, null, null)) {
                if (cursor == null || !cursor.moveToFirst() || cursor.isNull(0)) {
                    throw new IOException("Could not read the saved filename");
                }
                String savedFileName = cursor.getString(0);
                saved = true;
                return ReceiveResult.success(incomingFile.getOriginalFileName(), savedFileName, item.toString());
            }
        } finally {
            if (!saved) {
                try {
                    resolver.delete(item, null, null);
                } catch (RuntimeException exception) {
                    Log.w(TAG, "Could not remove incomplete download", exception);
                }
            }
        }
    }

    private ReceiveResult saveToLegacyDownloads(IncomingFile incomingFile, String mimeType) throws IOException {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("Missing WRITE_EXTERNAL_STORAGE");
        }
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            throw new IOException("Downloads storage is unavailable");
        }

        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File directory = new File(downloads, DIRECTORY_NAME);
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create Downloads/MyFi");
        }

        String fileName = incomingFile.getOriginalFileName();
        File destination = new File(directory, fileName);
        int sequence = 1;
        while (!destination.createNewFile()) {
            destination = new File(directory, IncomingFileNameResolver.withCollisionSuffix(fileName, sequence++));
        }

        boolean copied = false;
        try {
            try (OutputStream output = new FileOutputStream(destination)) {
                copy(incomingFile, output);
            }
            copied = true;
        } finally {
            if (!copied) {
                try {
                    if (!destination.delete()) {
                        Log.w(TAG, "Could not remove incomplete download");
                    }
                } catch (SecurityException exception) {
                    Log.w(TAG, "Could not remove incomplete download", exception);
                }
            }
        }

        try {
            MediaScannerConnection.scanFile(appContext, new String[]{destination.getAbsolutePath()},
                    new String[]{mimeType}, null);
        } catch (SecurityException | IllegalStateException exception) {
            Log.w(TAG, "Saved the download but could not scan it", exception);
        }
        return ReceiveResult.success(fileName, destination.getName(), Uri.fromFile(destination).toString());
    }

    private static void copy(IncomingFile incomingFile, OutputStream output) throws IOException {
        InputStream input = incomingFile.getInputStream();
        long remaining = incomingFile.getSizeBytes();
        byte[] buffer = new byte[8 * 1024];
        int bytesRead;
        while ((bytesRead = input.read(buffer)) != -1) {
            if (bytesRead > remaining) {
                throw new IOException("Incoming file exceeds its expected size");
            }
            output.write(buffer, 0, bytesRead);
            remaining -= bytesRead;
        }
        if (remaining != 0) {
            throw new IOException("Incoming file ended before its expected size");
        }
    }
}
