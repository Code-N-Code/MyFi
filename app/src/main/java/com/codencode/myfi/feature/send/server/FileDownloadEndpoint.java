package com.codencode.myfi.feature.send.server;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;

import android.content.Context;

import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.chat.server.ActiveTransferRegistry;
import com.codencode.myfi.feature.chat.server.TransferCancelEndpoint;
import com.codencode.myfi.feature.send.domain.SharedFile;

import java.util.List;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

public class FileDownloadEndpoint implements HttpEndpoint {
    private final Context context;
    private final List<SharedFile> sharedFiles;
    private final ShareServerEventListener progressListener;
    private final ActiveTransferRegistry activeTransfers;

    public FileDownloadEndpoint(
            Context context,
            List<SharedFile> sharedFiles,
            ShareServerEventListener progressListener
    ) {
        this(context, sharedFiles, progressListener, null);
    }

    public FileDownloadEndpoint(
            Context context,
            List<SharedFile> sharedFiles,
            ShareServerEventListener progressListener,
            ActiveTransferRegistry activeTransfers
    ) {
        this.context = context;
        this.sharedFiles = sharedFiles;
        this.progressListener = progressListener;
        this.activeTransfers = activeTransfers;
    }

    @Override
    public NanoHTTPD.Response handle(NanoHTTPD.IHTTPSession session) {
        Map<String, List<String>> parameters = session.getParameters();
        List<String> idParameters = parameters.get("id");

        if (idParameters != null && !idParameters.isEmpty()) {
            try {
                int targetId = Integer.parseInt(idParameters.get(0));
                String transferId = TransferCancelEndpoint.offerTransferId(targetId);
                if (activeTransfers != null && activeTransfers.isCancelled(transferId)) {
                    return newFixedLengthResponse(
                            NanoHTTPD.Response.Status.CONFLICT,
                            "text/plain",
                            "Transfer cancelled"
                    );
                }
                for (SharedFile file : sharedFiles) {
                    if (file.getId() == targetId) {
                        return FileDownloadResponseFactory.create(context, file, progressListener, activeTransfers);
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        }

        return newFixedLengthResponse(
                NanoHTTPD.Response.Status.NOT_FOUND,
                "text/plain",
                "404 - File Not Found"
        );
    }
}
