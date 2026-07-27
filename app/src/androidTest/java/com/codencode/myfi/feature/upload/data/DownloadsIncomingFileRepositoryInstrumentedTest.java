package com.codencode.myfi.feature.upload.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.codencode.myfi.feature.upload.domain.IncomingFile;
import com.codencode.myfi.feature.upload.domain.UploadResult;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.Q)
public class DownloadsIncomingFileRepositoryInstrumentedTest {

    @Test
    public void save_writesTheIncomingFileToDownloadsMyFi() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String fileName = "myfi-upload-" + System.currentTimeMillis() + ".txt";
        DownloadsIncomingFileRepository repository = new DownloadsIncomingFileRepository(context);

        UploadResult result = repository.save(new IncomingFile(
                fileName,
                "text/plain",
                5,
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8))
        ));

        assertTrue(result.isSuccess());
        assertEquals(fileName, result.getSavedFileName());

        Uri savedFileUri = findSavedFile(context, fileName);
        assertNotNull(savedFileUri);
        context.getContentResolver().delete(savedFileUri, null, null);
    }

    private Uri findSavedFile(Context context, String fileName) {
        String selection = MediaStore.Downloads.DISPLAY_NAME + " = ? AND "
                + MediaStore.Downloads.RELATIVE_PATH + " = ?";
        String[] selectionArgs = {fileName, "Download/MyFi/"};

        try (Cursor cursor = context.getContentResolver().query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Downloads._ID},
                selection,
                selectionArgs,
                null
        )) {
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID));
                return Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, Long.toString(id));
            }
        }

        return null;
    }
}
