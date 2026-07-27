package com.codencode.myfi.feature.upload.data;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;

import com.codencode.myfi.core.format.MimeTypeResolver;
import com.codencode.myfi.feature.upload.domain.IncomingFile;
import com.codencode.myfi.feature.upload.domain.UploadResult;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Saves browser uploads in the device's public Downloads/MyFi folder. */
public final class DownloadsIncomingFileRepository implements IncomingFileRepository {
    private static final String DIRECTORY_NAME = "MyFi";
    private static final String RELATIVE_DOWNLOADS_PATH = Environment.DIRECTORY_DOWNLOADS
            + "/" + DIRECTORY_NAME + "/";

    private final Context appContext;

    public DownloadsIncomingFileRepository(@NonNull Context context) {
        appContext = context.getApplicationContext();
    }

    @NonNull
    @Override
    public synchronized UploadResult save(@NonNull IncomingFile incomingFile) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return saveWithMediaStore(incomingFile);
        }

        return saveToLegacyDownloads(incomingFile);
    }

    @NonNull
    @RequiresApi(Build.VERSION_CODES.Q)
    private UploadResult saveWithMediaStore(@NonNull IncomingFile incomingFile) {
        ContentResolver resolver = appContext.getContentResolver();
        Uri itemUri = null;
        try {
            String fileName = findAvailableMediaStoreName(resolver, incomingFile.getOriginalFileName());
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, resolveMimeType(incomingFile));
            values.put(MediaStore.Downloads.RELATIVE_PATH, RELATIVE_DOWNLOADS_PATH);
            values.put(MediaStore.Downloads.IS_PENDING, 1);

            itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (itemUri == null) {
                return UploadResult.failure(incomingFile.getOriginalFileName(), "Could not create the download file");
            }

            try (OutputStream outputStream = resolver.openOutputStream(itemUri)) {
                if (outputStream == null) {
                    throw new IOException("Could not open the download file");
                }
                copy(incomingFile.getInputStream(), outputStream);
            }

            ContentValues completedValues = new ContentValues();
            completedValues.put(MediaStore.Downloads.IS_PENDING, 0);
            if (resolver.update(itemUri, completedValues, null, null) != 1) {
                throw new IOException("Could not finalize the download file");
            }
            return UploadResult.success(incomingFile.getOriginalFileName(), fileName);
        } catch (IOException | SecurityException exception) {
            if (itemUri != null) {
                resolver.delete(itemUri, null, null);
            }
            return UploadResult.failure(incomingFile.getOriginalFileName(), errorMessage(exception));
        }
    }

    @NonNull
    @SuppressWarnings("deprecation")
    private UploadResult saveToLegacyDownloads(@NonNull IncomingFile incomingFile) {
        if (!Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState())) {
            return UploadResult.failure(incomingFile.getOriginalFileName(), "Downloads storage is unavailable");
        }

        File downloadsDirectory = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
        );
        File destinationDirectory = new File(downloadsDirectory, DIRECTORY_NAME);
        if (!destinationDirectory.exists() && !destinationDirectory.mkdirs()) {
            return UploadResult.failure(incomingFile.getOriginalFileName(), "Could not create Downloads/MyFi");
        }

        String fileName = findAvailableLegacyName(destinationDirectory, incomingFile.getOriginalFileName());
        File destinationFile = new File(destinationDirectory, fileName);
        try (OutputStream outputStream = new FileOutputStream(destinationFile)) {
            copy(incomingFile.getInputStream(), outputStream);
            MediaScannerConnection.scanFile(
                    appContext,
                    new String[]{destinationFile.getAbsolutePath()},
                    new String[]{resolveMimeType(incomingFile)},
                    null
            );
            return UploadResult.success(incomingFile.getOriginalFileName(), fileName);
        } catch (IOException | SecurityException exception) {
            if (destinationFile.exists() && !destinationFile.delete()) {
                // The failed partial file is not returned as a successful upload.
            }
            return UploadResult.failure(incomingFile.getOriginalFileName(), errorMessage(exception));
        }
    }

    @NonNull
    @RequiresApi(Build.VERSION_CODES.Q)
    private String findAvailableMediaStoreName(@NonNull ContentResolver resolver, @NonNull String fileName) {
        String candidate = fileName;
        int sequence = 1;
        while (mediaStoreFileExists(resolver, candidate)) {
            candidate = UploadFileNameResolver.withCollisionSuffix(fileName, sequence++);
        }
        return candidate;
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private boolean mediaStoreFileExists(@NonNull ContentResolver resolver, @NonNull String fileName) {
        String[] projection = {MediaStore.Downloads._ID};
        String selection = MediaStore.Downloads.DISPLAY_NAME + " = ? AND "
                + MediaStore.Downloads.RELATIVE_PATH + " = ?";
        String[] selectionArgs = {fileName, RELATIVE_DOWNLOADS_PATH};

        try (Cursor cursor = resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
        )) {
            return cursor != null && cursor.moveToFirst();
        }
    }

    @NonNull
    private String findAvailableLegacyName(@NonNull File directory, @NonNull String fileName) {
        String candidate = fileName;
        int sequence = 1;
        while (new File(directory, candidate).exists()) {
            candidate = UploadFileNameResolver.withCollisionSuffix(fileName, sequence++);
        }
        return candidate;
    }

    @NonNull
    private String resolveMimeType(@NonNull IncomingFile incomingFile) {
        String declaredMimeType = incomingFile.getMimeType();
        return declaredMimeType != null
                ? declaredMimeType
                : MimeTypeResolver.fromFileName(incomingFile.getOriginalFileName());
    }

    private void copy(@NonNull InputStream inputStream, @NonNull OutputStream outputStream)
            throws IOException {
        byte[] buffer = new byte[8 * 1024];
        int bytesRead;
        while ((bytesRead = inputStream.read(buffer)) != -1) {
            outputStream.write(buffer, 0, bytesRead);
        }
    }

    @NonNull
    private String errorMessage(@NonNull Exception exception) {
        String message = exception.getMessage();
        return message == null || message.trim().isEmpty()
                ? "Could not save the uploaded file"
                : message;
    }
}
