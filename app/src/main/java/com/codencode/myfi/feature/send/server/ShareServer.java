package com.codencode.myfi.feature.send.server;

import android.content.Context;

import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.chat.server.ActiveTransferRegistry;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.pair.WebPairingManager;
import com.codencode.myfi.feature.receive.data.DownloadsIncomingFileRepository;
import com.codencode.myfi.feature.receive.data.IncomingFileRepository;
import com.codencode.myfi.feature.send.domain.SharedFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import fi.iki.elonen.NanoHTTPD;

public class ShareServer extends NanoHTTPD {
    private final List<SharedFile> sharedFiles = new CopyOnWriteArrayList<>();
    private final ChatEventChannel chatEventChannel;
    private final ActiveTransferRegistry activeTransfers;
    private final WebPairingManager webPairingManager;
    private final Map<String, HttpEndpoint> routes;
    private ShareServerEventListener eventListener;

    public ShareServer(int port, Context context) {
        this(port, context, new DownloadsIncomingFileRepository(context), new ChatEventChannel(), new ActiveTransferRegistry(), new WebPairingManager());
    }

    public ShareServer(int port, Context context, ChatEventChannel chatEventChannel, ActiveTransferRegistry activeTransfers) {
        this(port, context, new DownloadsIncomingFileRepository(context), chatEventChannel, activeTransfers, new WebPairingManager());
    }

    public ShareServer(
            int port,
            Context context,
            ChatEventChannel chatEventChannel,
            ActiveTransferRegistry activeTransfers,
            WebPairingManager webPairingManager
    ) {
        this(port, context, new DownloadsIncomingFileRepository(context), chatEventChannel, activeTransfers, webPairingManager);
    }

    ShareServer(int port, Context context, IncomingFileRepository incomingFiles) {
        this(port, context, incomingFiles, new ChatEventChannel(), new ActiveTransferRegistry(), new WebPairingManager());
    }

    ShareServer(
            int port,
            Context context,
            IncomingFileRepository incomingFiles,
            ChatEventChannel chatEventChannel,
            ActiveTransferRegistry activeTransfers
    ) {
        this(port, context, incomingFiles, chatEventChannel, activeTransfers, new WebPairingManager());
    }

    ShareServer(
            int port,
            Context context,
            IncomingFileRepository incomingFiles,
            ChatEventChannel chatEventChannel,
            ActiveTransferRegistry activeTransfers,
            WebPairingManager webPairingManager
    ) {
        super(port);
        this.chatEventChannel = chatEventChannel;
        this.activeTransfers = activeTransfers;
        this.webPairingManager = webPairingManager;
        routes = ShareRouteRegistry.create(
                context,
                sharedFiles,
                new ShareServerEventListener() {
                    @Override
                    public void onDownloadProgress(int percentage, String speed) {
                        notifyDownloadProgress(percentage, speed);
                    }

                    @Override
                    public void onFileDownloadProgress(int fileId, int percentage, String speed) {
                        notifyFileDownloadProgress(fileId, percentage, speed);
                    }

                    @Override
                    public void onUploadStarted(String uploadId, String peerName, String fileName, long totalBytes, String mimeType) {
                        ShareServerEventListener listener = eventListener;
                        if (listener != null) {
                            listener.onUploadStarted(uploadId, peerName, fileName, totalBytes, mimeType);
                        }
                    }

                    @Override
                    public void onUploadProgress(String uploadId, int percentage, long bytesRead, long totalBytes, String speed) {
                        ShareServerEventListener listener = eventListener;
                        if (listener != null) {
                            listener.onUploadProgress(uploadId, percentage, bytesRead, totalBytes, speed);
                        }
                    }

                    @Override
                    public void onUploadCompleted(String uploadId, String fileName, long sizeBytes, String mimeType, boolean success) {
                        ShareServerEventListener listener = eventListener;
                        if (listener != null) {
                            listener.onUploadCompleted(uploadId, fileName, sizeBytes, mimeType, success);
                        }
                    }
                },
                incomingFiles,
                chatEventChannel,
                activeTransfers,
                webPairingManager
        );
    }

    @Override
    public void start() throws IOException {
        chatEventChannel.open();
        super.start();
    }

    @Override
    public void stop() {
        activeTransfers.clear();
        chatEventChannel.closeWaiters();
        super.stop();
    }

    public ChatEventChannel getChatEventChannel() {
        return chatEventChannel;
    }

    public ActiveTransferRegistry getActiveTransfers() {
        return activeTransfers;
    }

    public WebPairingManager getWebPairingManager() {
        return webPairingManager;
    }

    @Override
    public Response serve(IHTTPSession session) {
        HttpEndpoint endpoint = routes.get(session.getUri());
        if (endpoint != null) {
            return endpoint.handle(session);
        }

        return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "404 - Page Not Found");
    }

    public void setSharedFiles(List<SharedFile> files) {
        sharedFiles.clear();
        sharedFiles.addAll(files);
    }

    public void addSharedFile(SharedFile file) {
        sharedFiles.add(file);
    }

    public void setDownloadProgressListener(ShareServerEventListener listener) {
        eventListener = listener;
    }

    private void notifyDownloadProgress(int percentage, String speed) {
        if (eventListener != null) {
            eventListener.onDownloadProgress(percentage, speed);
        }
    }

    private void notifyFileDownloadProgress(int fileId, int percentage, String speed) {
        if (eventListener != null) {
            eventListener.onFileDownloadProgress(fileId, percentage, speed);
        }
    }
}
