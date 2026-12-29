package com.codencode.myfi.feature.send;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.codencode.myfi.core.network.LocalAddressProvider;
import com.codencode.myfi.core.storage.MyFiPreferences;
import com.codencode.myfi.feature.chat.server.ActiveTransferRegistry;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.chat.server.TransferCancelEndpoint;
import com.codencode.myfi.feature.pair.WebPairingManager;
import com.codencode.myfi.feature.send.data.SafShareFolderRepository;
import com.codencode.myfi.feature.send.data.ShareFolderRepository;
import com.codencode.myfi.feature.send.domain.ShareSession;
import com.codencode.myfi.feature.send.domain.SharedFile;
import com.codencode.myfi.feature.send.server.ShareServer;
import com.codencode.myfi.feature.send.server.ShareServerEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class ShareSessionManager {
    private final Context appContext;
    private final MyFiPreferences preferences;
    private final ShareFolderRepository folderRepository;
    private final ChatEventChannel chatEventChannel = new ChatEventChannel();
    private final ActiveTransferRegistry activeTransfers = new ActiveTransferRegistry();
    private final WebPairingManager webPairingManager = new WebPairingManager();
    private final List<SharedFile> sharedFiles = new ArrayList<>();

    private ShareServer shareServer;
    private ShareServerEventListener progressListener;
    private int activePort;
    private int nextFileId;
    private boolean serverRunning;
    private String serverUrl;

    public ShareSessionManager(@NonNull Context context) {
        appContext = context.getApplicationContext();
        preferences = new MyFiPreferences(appContext);
        folderRepository = new SafShareFolderRepository(appContext);
        activePort = preferences.getServerPort();
        shareServer = new ShareServer(activePort, appContext, chatEventChannel, activeTransfers, webPairingManager);
    }

    @NonNull
    public ChatEventChannel getChatEventChannel() {
        return chatEventChannel;
    }

    @NonNull
    public WebPairingManager getWebPairingManager() {
        return webPairingManager;
    }

    public ShareSession startSharing() throws IOException {
        if (!serverRunning) {
            int configuredPort = preferences.getServerPort();
            if (shareServer == null || activePort != configuredPort) {
                activePort = configuredPort;
                shareServer = new ShareServer(activePort, appContext, chatEventChannel, activeTransfers, webPairingManager);
                if (progressListener != null) {
                    shareServer.setDownloadProgressListener(progressListener);
                }
                if (!sharedFiles.isEmpty()) {
                    shareServer.setSharedFiles(sharedFiles);
                }
            }
            shareServer.start();
            serverRunning = true;
            serverUrl = "http://" + LocalAddressProvider.getHotspotIpv4Address() + ":" + activePort;
        }

        return currentSession();
    }

    public ShareSession stopSharing() {
        if (serverRunning) {
            shareServer.stop();
            serverRunning = false;
        }

        return currentSession();
    }

    public ShareSession shareFolder(Uri folderUri) {
        int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
        appContext.getContentResolver().takePersistableUriPermission(folderUri, takeFlags);

        List<SharedFile> selectedFiles = folderRepository.listSharedFiles(folderUri);
        if (!selectedFiles.isEmpty()) {
            sharedFiles.clear();
            sharedFiles.addAll(selectedFiles);
            nextFileId = Math.max(nextFileId, selectedFiles.size());
            shareServer.setSharedFiles(sharedFiles);
        }

        return currentSession();
    }

    @NonNull
    public SharedFile offerChatFile(
            @NonNull String peerName,
            @NonNull String name,
            @NonNull Uri uri,
            @Nullable String mimeType,
            long sizeBytes
    ) {
        int fileId = nextFileId++;
        SharedFile file = new SharedFile(name, uri, mimeType, Math.max(0L, sizeBytes), false, fileId);
        sharedFiles.add(file);
        shareServer.addSharedFile(file);
        chatEventChannel.publishFileOffer(
                "PHONE",
                peerName,
                name,
                file.getSizeBytes(),
                mimeType,
                "/get-file?id=" + fileId
        );
        return file;
    }

    public void cancelOutgoingFile(int fileId, @NonNull String peerName, @NonNull String fileName) {
        String transferId = TransferCancelEndpoint.offerTransferId(fileId);
        activeTransfers.cancel(transferId);
        chatEventChannel.publishTransferCancelled(
                "PHONE",
                peerName,
                fileName,
                "/get-file?id=" + fileId,
                transferId
        );
    }

    public void cancelIncomingUpload(@NonNull String uploadId, @NonNull String peerName, @NonNull String fileName) {
        activeTransfers.cancel(uploadId);
        chatEventChannel.publishTransferCancelled(
                "PHONE",
                peerName,
                fileName,
                "",
                uploadId
        );
    }

    public void setDownloadProgressListener(ShareServerEventListener listener) {
        progressListener = listener;
        shareServer.setDownloadProgressListener(listener);
    }

    public ShareSession endSession() {
        stopSharing();
        sharedFiles.clear();
        nextFileId = 0;
        shareServer.setSharedFiles(sharedFiles);
        serverUrl = null;
        return currentSession();
    }

    private ShareSession currentSession() {
        return new ShareSession(serverRunning, serverUrl, sharedFiles.size());
    }
}
