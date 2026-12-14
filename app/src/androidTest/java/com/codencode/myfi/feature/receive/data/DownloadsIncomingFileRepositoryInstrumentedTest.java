package com.codencode.myfi.feature.receive.data;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.codencode.myfi.feature.receive.domain.IncomingFile;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
public class DownloadsIncomingFileRepositoryInstrumentedTest {
    private ContentResolver resolver;
    private DownloadsIncomingFileRepository repository;
    private String fileNamePrefix;

    @Before
    public void setUp() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        resolver = context.getContentResolver();
        repository = new DownloadsIncomingFileRepository(context);
        fileNamePrefix = "myfi-receive-" + UUID.randomUUID();
    }

    @Test
    public void save_keepsBothFilesWithTheSameName() throws IOException {
        byte[] firstBytes = {1, 2, 3};
        byte[] secondBytes = {4, 5, 6};
        try {
            ReceiveResult first = save(firstBytes, firstBytes.length);
            ReceiveResult second = save(secondBytes, secondBytes.length);

            assertTrue(first.getErrorMessage(), first.isSuccess());
            assertTrue(second.getErrorMessage(), second.isSuccess());
            assertNotEquals(first.getSavedFileName(), second.getSavedFileName());

            Map<String, Uri> downloads = findDownloads();
            assertEquals(2, downloads.size());
            assertContents(downloads.get(first.getSavedFileName()), firstBytes);
            assertContents(downloads.get(second.getSavedFileName()), secondBytes);
        } finally {
            deleteTestDownloads();
        }
    }

    @Test
    public void save_removesIncompleteDownloadWhenTheFileEndsEarly() {
        try {
            ReceiveResult result = save(new byte[]{1, 2}, 3);

            assertFalse(result.isSuccess());
            assertTrue(findDownloads().isEmpty());
        } finally {
            deleteTestDownloads();
        }
    }

    private ReceiveResult save(byte[] bytes, long expectedSize) {
        return repository.save(new IncomingFile(fileNamePrefix + ".bin",
                "application/octet-stream", expectedSize, new ByteArrayInputStream(bytes)));
    }

    @SuppressWarnings("deprecation") // Include pending rows on Android 10 as well.
    private Map<String, Uri> findDownloads() {
        Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        String[] projection = {MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME};
        String selection = MediaStore.Downloads.RELATIVE_PATH + " = ? AND "
                + MediaStore.Downloads.DISPLAY_NAME + " LIKE ?";
        String[] args = {Environment.DIRECTORY_DOWNLOADS + "/MyFi/", fileNamePrefix + "%"};
        Map<String, Uri> downloads = new HashMap<>();
        try (Cursor cursor = resolver.query(MediaStore.setIncludePending(collection),
                projection, selection, args, null)) {
            assertNotNull(cursor);
            while (cursor.moveToNext()) {
                downloads.put(cursor.getString(1), ContentUris.withAppendedId(collection, cursor.getLong(0)));
            }
        }
        return downloads;
    }

    private void assertContents(Uri uri, byte[] expected) throws IOException {
        assertNotNull(uri);
        try (InputStream input = resolver.openInputStream(uri)) {
            assertNotNull(input);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[64];
            int count;
            while ((count = input.read(buffer)) != -1) {
                bytes.write(buffer, 0, count);
            }
            assertArrayEquals(expected, bytes.toByteArray());
        }
    }

    private void deleteTestDownloads() {
        for (Uri uri : findDownloads().values()) {
            resolver.delete(uri, null, null);
        }
    }
}
