package com.codencode.myfi.feature.send.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.codencode.myfi.core.network.QrCodeGenerator;
import com.codencode.myfi.core.storage.MyFiPreferences;
import com.codencode.myfi.feature.chat.server.ChatEvent;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.history.data.TransferHistoryStore;
import com.codencode.myfi.feature.history.data.TransferRecord;
import com.codencode.myfi.feature.send.ShareSessionManager;
import com.codencode.myfi.feature.send.domain.ShareSession;
import com.codencode.myfi.feature.send.domain.SharedFile;
import com.codencode.myfi.feature.send.domain.TransferProgress;
import com.codencode.myfi.feature.send.server.ShareServerEventListener;

import java.io.IOException;

public class SendViewModel extends AndroidViewModel {
    private static final String READY_STATUS = "Server: Online (Ready to Share)";
    private static final String TRANSFER_IN_PROGRESS_STATUS = "Online (Transfer in Progress)";
    private static final String TRANSFER_COMPLETE_STATUS = "Online (Transfer Complete)";

    public static final class FileTransferUpdate {
        public final int fileId;
        public final int percentage;
        public final String speed;

        public FileTransferUpdate(int fileId, int percentage, String speed) {
            this.fileId = fileId;
            this.percentage = percentage;
            this.speed = speed;
        }
    }

    private final ShareSessionManager sessionManager;
    private final MyFiPreferences preferences;
    private final TransferHistoryStore historyStore;
    private final MutableLiveData<SendUiState> uiState = new MutableLiveData<>();
    private final MutableLiveData<FileTransferUpdate> fileTransferUpdates = new MutableLiveData<>();
    private final MutableLiveData<Long> historyUpdatedAt = new MutableLiveData<>();
    private final ChatEventChannel.EventListener chatListener = this::onChatEventReceived;

    private ShareSession shareSession;
    private Bitmap qrCode;
    private String statusMessage = READY_STATUS;
    private TransferProgress transferProgress;

    public SendViewModel(@NonNull Application application) {
        super(application);
        preferences = new MyFiPreferences(application);
        historyStore = new TransferHistoryStore(application);
        sessionManager = new ShareSessionManager(application);
        sessionManager.setDownloadProgressListener(new ShareServerEventListener() {
            @Override
            public void onDownloadProgress(int percentage, String speed) {
                SendViewModel.this.onDownloadProgress(percentage, speed);
            }

            @Override
            public void onFileDownloadProgress(int fileId, int percentage, String speed) {
                fileTransferUpdates.setValue(new FileTransferUpdate(fileId, percentage, speed));
                SendViewModel.this.onDownloadProgress(percentage, speed);
            }
        });
        sessionManager.getChatEventChannel().addListener(chatListener);
        shareSession = sessionManager.stopSharing();
        publishState();
    }

    @NonNull
    public ChatEventChannel getChatEventChannel() {
        return sessionManager.getChatEventChannel();
    }

    @NonNull
    public LiveData<FileTransferUpdate> getFileTransferUpdates() {
        return fileTransferUpdates;
    }

    @NonNull
    public LiveData<Long> getHistoryUpdatedAt() {
        return historyUpdatedAt;
    }

    public boolean isServerRunning() {
        return shareSession != null && shareSession.isServerRunning();
    }

    @NonNull
    public SharedFile offerChatFile(
            @NonNull String peerName,
            @NonNull String name,
            @NonNull Uri uri,
            @Nullable String mimeType,
            long sizeBytes
    ) {
        return sessionManager.offerChatFile(peerName, name, uri, mimeType, sizeBytes);
    }

    @NonNull
    public LiveData<SendUiState> getUiState() {
        return uiState;
    }

    public void onScreenStarted() {
        if (preferences.isAutoStartEnabled() && !shareSession.isServerRunning()) {
            startServer();
        }
    }

    public void onServerToggleClicked() {
        if (shareSession.isServerRunning()) {
            shareSession = sessionManager.stopSharing();
            publishState();
        } else {
            startServer();
        }
    }

    private void startServer() {
        try {
            shareSession = sessionManager.startSharing();
            qrCode = QrCodeGenerator.generate(shareSession.getServerUrl());
            publishState();
        } catch (IOException exception) {
            throw new RuntimeException(exception);
        }
    }

    public void onFolderSelected(Uri folderUri) {
        shareSession = sessionManager.shareFolder(folderUri);
        publishState();
    }

    public void onScreenDestroyed() {
        shareSession = sessionManager.endSession();
        qrCode = null;
        transferProgress = null;
        statusMessage = READY_STATUS;
        publishState();
    }

    @Override
    protected void onCleared() {
        sessionManager.getChatEventChannel().removeListener(chatListener);
        sessionManager.endSession();
        super.onCleared();
    }

    private void onChatEventReceived(ChatEvent event) {
        if ("PHONE".equalsIgnoreCase(event.sender)) {
            return;
        }
        String peer = event.peerName != null && !event.peerName.trim().isEmpty()
                ? event.peerName.trim()
                : "Desktop";

        if (event.type == ChatEvent.Type.TEXT) {
            historyStore.addRecord(
                    event.text,
                    peer,
                    0L,
                    TransferRecord.Direction.RECEIVED,
                    TransferRecord.Kind.LINK,
                    null
            );
            historyUpdatedAt.postValue(System.currentTimeMillis());
        } else if (event.type == ChatEvent.Type.FILE_RECEIVED) {
            String localUri = event.localUri != null && !event.localUri.isEmpty()
                    ? event.localUri
                    : null;
            historyStore.addRecord(
                    event.fileName,
                    peer,
                    event.sizeBytes,
                    TransferRecord.Direction.RECEIVED,
                    TransferRecord.kindForMime(event.mimeType),
                    localUri
            );
            historyUpdatedAt.postValue(System.currentTimeMillis());
        }
    }

    private void onDownloadProgress(int percentage, String speed) {
        if (percentage == 100) {
            transferProgress = null;
            statusMessage = TRANSFER_COMPLETE_STATUS;
        } else {
            transferProgress = new TransferProgress(percentage, speed);
            statusMessage = TRANSFER_IN_PROGRESS_STATUS;
        }

        publishState();
    }

    private void publishState() {
        uiState.setValue(new SendUiState(shareSession, statusMessage, qrCode, transferProgress));
    }
}
