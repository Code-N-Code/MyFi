package com.codencode.myfi.feature.receive.data;

import androidx.annotation.NonNull;

import com.codencode.myfi.feature.receive.domain.IncomingFile;
import com.codencode.myfi.feature.receive.domain.ReceiveResult;

/** Stores incoming files on this device. */
public interface IncomingFileRepository {
    /**
     * Saves an incoming file and returns a result for that individual file.
     *
     * <p>Implementations must resolve duplicate names without overwriting an existing file.</p>
     */
    @NonNull
    ReceiveResult save(@NonNull IncomingFile incomingFile);
}
