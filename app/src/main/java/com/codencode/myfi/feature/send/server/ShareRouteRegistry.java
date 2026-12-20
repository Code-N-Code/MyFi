package com.codencode.myfi.feature.send.server;

import android.content.Context;

import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.chat.server.ActiveTransferRegistry;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.chat.server.ChatEventsEndpoint;
import com.codencode.myfi.feature.chat.server.ChatMessageEndpoint;
import com.codencode.myfi.feature.chat.server.TransferCancelEndpoint;
import com.codencode.myfi.feature.receive.data.IncomingFileRepository;
import com.codencode.myfi.feature.receive.server.FileUploadEndpoint;
import com.codencode.myfi.feature.send.domain.SharedFile;
import com.codencode.myfi.feature.status.data.DeviceStatusProvider;
import com.codencode.myfi.feature.status.server.DeviceStatusEndpoint;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ShareRouteRegistry {
    private ShareRouteRegistry() {
    }

    public static Map<String, HttpEndpoint> create(
            Context context,
            List<SharedFile> sharedFiles,
            ShareServerEventListener progressListener,
            IncomingFileRepository incomingFiles,
            ChatEventChannel chatEventChannel,
            ActiveTransferRegistry activeTransfers
    ) {
        Map<String, HttpEndpoint> routes = new HashMap<>();
        routes.put("/", new IndexPageEndpoint(context, sharedFiles));
        routes.put("/api/files", new FileListJsonEndpoint(sharedFiles));
        routes.put("/api/device/status", new DeviceStatusEndpoint(new DeviceStatusProvider(context)));
        routes.put("/api/chat/events", new ChatEventsEndpoint(chatEventChannel));
        routes.put("/api/chat/message", new ChatMessageEndpoint(chatEventChannel));
        routes.put("/api/chat/cancel", new TransferCancelEndpoint(chatEventChannel, activeTransfers));
        routes.put("/download", new LegacyDownloadEndpoint(context, sharedFiles));
        routes.put("/get-file", new FileDownloadEndpoint(context, sharedFiles, progressListener, activeTransfers));
        routes.put("/upload", new FileUploadEndpoint(incomingFiles, chatEventChannel, progressListener, activeTransfers));
        return routes;
    }
}
