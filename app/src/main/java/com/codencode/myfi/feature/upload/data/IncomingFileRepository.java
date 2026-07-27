package com.codencode.myfi.feature.upload.data;

import androidx.annotation.NonNull;

import com.codencode.myfi.feature.upload.domain.IncomingFile;
import com.codencode.myfi.feature.upload.domain.UploadResult;

/** Persists browser-supplied files according to the application's upload destination policy. */
public interface IncomingFileRepository {
    /**
     * Saves an incoming file and returns a result for that individual file.
     *
     * <p>Implementations must resolve duplicate names without overwriting an existing file.</p>
     */
    @NonNull
    UploadResult save(@NonNull IncomingFile incomingFile);
}
