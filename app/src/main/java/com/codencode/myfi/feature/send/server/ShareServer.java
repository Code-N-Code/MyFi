package com.codencode.myfi.feature.send.server;

import android.content.Context;

import com.codencode.myfi.core.http.HttpEndpoint;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.receive.data.DownloadsIncomingFileRepository;
import com.codencode.myfi.feature.receive.data.IncomingFileRepository;
import com.codencode.myfi.feature.send.domain.SharedFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import fi.iki.elonen.NanoHTTPD;

public class ShareServer extends NanoHTTPD {
    private final List<SharedFile> sharedFiles = new ArrayList<>();
    private final ChatEventChannel chatEventChannel;
    private final Map<String, HttpEndpoint> routes;
    private ShareServerEventListener eventListener;

    public ShareServer(int port, Context context) {
        this(port, context, new DownloadsIncomingFileRepository(context), new ChatEventChannel());
    }

    public ShareServer(int port, Context context, ChatEventChannel chatEventChannel) {
        this(port, context, new DownloadsIncomingFileRepository(context), chatEventChannel);
    }

    ShareServer(int port, Context context, IncomingFileRepository incomingFiles) {
        this(port, context, incomingFiles, new ChatEventChannel());
    }

    ShareServer(
            int port,
            Context context,
            IncomingFileRepository incomingFiles,
            ChatEventChannel chatEventChannel
    ) {
        super(port);
        this.chatEventChannel = chatEventChannel;
        routes = ShareRouteRegistry.create(
                context,
                sharedFiles,
                this::notifyDownloadProgress,
                incomingFiles,
                chatEventChannel
        );
    }

    @Override
    public void start() throws IOException {
        chatEventChannel.open();
        super.start();
    }

    @Override
    public void stop() {
        chatEventChannel.closeWaiters();
        super.stop();
    }

    public ChatEventChannel getChatEventChannel() {
        return chatEventChannel;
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

    public void setDownloadProgressListener(ShareServerEventListener listener) {
        eventListener = listener;
    }

    private void notifyDownloadProgress(int percentage, String speed) {
        if (eventListener != null) {
            eventListener.onDownloadProgress(percentage, speed);
        }
    }
}
