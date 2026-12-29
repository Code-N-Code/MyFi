package com.codencode.myfi.feature.send.ui;

import android.app.Application;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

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
import com.codencode.myfi.feature.pair.WebPairingManager;
import com.codencode.myfi.feature.send.ShareSessionManager;
import com.codencode.myfi.feature.send.domain.ShareSession;
import com.codencode.myfi.feature.send.domain.SharedFile;
import com.codencode.myfi.feature.send.domain.TransferProgress;
import com.codencode.myfi.feature.send.server.ShareServerEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    public static final class IncomingUploadUpdate {
        public enum Stage {
            STARTED,
            PROGRESS,
            COMPLETED,
            CANCELLED
        }

        public final Stage stage;
        public final String uploadId;
        public final String peerName;
        public final String fileName;
        public final long totalBytes;
        public final String mimeType;
        public final int percentage;
        public final String speed;
        public final boolean success;

        public IncomingUploadUpdate(
                Stage stage,
                String uploadId,
                String peerName,
                String fileName,
                long totalBytes,
                String mimeType,
                int percentage,
                String speed,
                boolean success
        ) {
            this.stage = stage;
            this.uploadId = uploadId;
            this.peerName = peerName;
            this.fileName = fileName;
            this.totalBytes = totalBytes;
            this.mimeType = mimeType;
            this.percentage = percentage;
            this.speed = speed;
            this.success = success;
        }
    }

    public static final class WebPairingRequestEvent {
        public final String requestId;
        public final String clientName;

        public WebPairingRequestEvent(String requestId, String clientName) {
            this.requestId = requestId;
            this.clientName = clientName;
        }
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ShareSessionManager sessionManager;
    private final MyFiPreferences preferences;
    private final TransferHistoryStore historyStore;
    private final MutableLiveData<SendUiState> uiState = new MutableLiveData<>();
    private final MutableLiveData<FileTransferUpdate> fileTransferUpdates = new MutableLiveData<>();
    private final MutableLiveData<IncomingUploadUpdate> incomingUploadUpdates = new MutableLiveData<>();
    private final MutableLiveData<WebPairingRequestEvent> webPairingRequests = new MutableLiveData<>();
    private final MutableLiveData<Long> historyUpdatedAt = new MutableLiveData<>();
    private final Map<String, IncomingUploadUpdate> activeIncomingUploads = new LinkedHashMap<>();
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

            @Override
            public void onUploadStarted(String uploadId, String peerName, String fileName, long totalBytes, String mimeType) {
                mainHandler.post(() -> {
                    IncomingUploadUpdate update = new IncomingUploadUpdate(
                            IncomingUploadUpdate.Stage.STARTED,
                            uploadId,
                            peerName,
                            fileName,
                            totalBytes,
                            mimeType,
                            0,
                            "",
                            false
                    );
                    activeIncomingUploads.put(uploadId, update);
                    incomingUploadUpdates.setValue(update);
                    transferProgress = new TransferProgress(0, "Receiving...");
                    statusMessage = TRANSFER_IN_PROGRESS_STATUS;
                    publishState();
                });
            }

            @Override
            public void onUploadProgress(String uploadId, int percentage, long bytesRead, long totalBytes, String speed) {
                mainHandler.post(() -> {
                    IncomingUploadUpdate prev = activeIncomingUploads.get(uploadId);
                    IncomingUploadUpdate update = new IncomingUploadUpdate(
                            IncomingUploadUpdate.Stage.PROGRESS,
                            uploadId,
                            prev != null ? prev.peerName : "Desktop",
                            prev != null ? prev.fileName : "",
                            totalBytes,
                            prev != null ? prev.mimeType : "",
                            percentage,
                            speed,
                            false
                    );
                    activeIncomingUploads.put(uploadId, update);
                    incomingUploadUpdates.setValue(update);
                    transferProgress = new TransferProgress(percentage, speed);
                    statusMessage = TRANSFER_IN_PROGRESS_STATUS;
                    publishState();
                });
            }

            @Override
            public void onUploadCompleted(String uploadId, String fileName, long sizeBytes, String mimeType, boolean success) {
                mainHandler.post(() -> {
                    IncomingUploadUpdate prev = activeIncomingUploads.remove(uploadId);
                    IncomingUploadUpdate update = new IncomingUploadUpdate(
                            IncomingUploadUpdate.Stage.COMPLETED,
                            uploadId,
                            prev != null ? prev.peerName : "Desktop",
                            fileName,
                            sizeBytes,
                            mimeType,
                            100,
                            "",
                            success
                    );
                    incomingUploadUpdates.setValue(update);
                    transferProgress = null;
                    statusMessage = TRANSFER_COMPLETE_STATUS;
                    publishState();
                });
            }
        });
        sessionManager.getChatEventChannel().addListener(chatListener);
        sessionManager.getWebPairingManager().setRequestListener((requestId, clientName) ->
                mainHandler.post(() -> {
                    if (!preferences.isRequireApprovalEnabled()) {
                        sessionManager.getWebPairingManager().approveRequest(requestId);
                    }
                    webPairingRequests.setValue(new WebPairingRequestEvent(requestId, clientName));
                })
        );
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
    public LiveData<IncomingUploadUpdate> getIncomingUploadUpdates() {
        return incomingUploadUpdates;
    }

    @NonNull
    public List<IncomingUploadUpdate> getActiveIncomingUploads() {
        return new ArrayList<>(activeIncomingUploads.values());
    }

    @NonNull
    public LiveData<Long> getHistoryUpdatedAt() {
        return historyUpdatedAt;
    }

    @NonNull
    public LiveData<WebPairingRequestEvent> getWebPairingRequests() {
        return webPairingRequests;
    }

    public void clearPendingWebPairingRequest() {
        webPairingRequests.setValue(null);
    }

    @Nullable
    public WebPairingManager.PairingRequest approveWebPairing(@NonNull String requestId) {
        return sessionManager.getWebPairingManager().approveRequest(requestId);
    }

    @Nullable
    public WebPairingManager.PairingRequest declineWebPairing(@NonNull String requestId) {
        return sessionManager.getWebPairingManager().declineRequest(requestId);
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

    public void cancelOutgoingFile(int fileId, @NonNull String peerName, @NonNull String fileName) {
        sessionManager.cancelOutgoingFile(fileId, peerName, fileName);
        transferProgress = null;
        statusMessage = READY_STATUS;
        publishState();
    }

    public void cancelIncomingUpload(@NonNull String uploadId, @NonNull String peerName, @NonNull String fileName) {
        activeIncomingUploads.remove(uploadId);
        sessionManager.cancelIncomingUpload(uploadId, peerName, fileName);
        transferProgress = null;
        statusMessage = READY_STATUS;
        publishState();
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
        } else if (event.type == ChatEvent.Type.TRANSFER_CANCELLED) {
            mainHandler.post(() -> {
                if (event.uploadId != null && !event.uploadId.isEmpty()) {
                    IncomingUploadUpdate prev = activeIncomingUploads.remove(event.uploadId);
                    if (prev != null) {
                        incomingUploadUpdates.setValue(new IncomingUploadUpdate(
                                IncomingUploadUpdate.Stage.CANCELLED,
                                event.uploadId,
                                prev.peerName,
                                prev.fileName,
                                prev.totalBytes,
                                prev.mimeType,
                                prev.percentage,
                                "",
                                false
                        ));
                    }
                }
                transferProgress = null;
                statusMessage = READY_STATUS;
                publishState();
            });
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
