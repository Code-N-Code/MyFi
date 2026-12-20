package com.codencode.myfi.feature.chat.ui;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.documentfile.provider.DocumentFile;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.codencode.myfi.R;
import com.codencode.myfi.core.format.FileSizeFormatter;
import com.codencode.myfi.feature.chat.server.ChatEvent;
import com.codencode.myfi.feature.chat.server.ChatEventChannel;
import com.codencode.myfi.feature.history.data.TransferHistoryStore;
import com.codencode.myfi.feature.history.data.TransferRecord;
import com.codencode.myfi.feature.send.domain.SharedFile;
import com.codencode.myfi.feature.send.ui.SendViewModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TransferChatFragment extends Fragment {

    private static final String ARG_DEVICE_NAME = "device_name";

    private final Handler progressHandler = new Handler(Looper.getMainLooper());
    private final Map<Integer, OutgoingFileEntry> activeOutgoingFiles = new HashMap<>();
    private final Map<String, FileCardEntry> activeIncomingUploads = new HashMap<>();
    private final Set<String> completedUploadIds = new HashSet<>();

    private TransferHistoryStore historyStore;
    private SendViewModel sendViewModel;
    private ChatEventChannel chatEventChannel;
    private ChatEventChannel.EventListener chatEventListener;
    private RecyclerView chatRecycler;
    private TransferChatAdapter adapter;
    private EditText chatInput;
    private String deviceName = "Danis-PC";

    private static final class OutgoingFileEntry {
        final ChatMessage message;
        final String formattedSize;

        OutgoingFileEntry(ChatMessage message, String formattedSize) {
            this.message = message;
            this.formattedSize = formattedSize;
        }
    }

    private static final class FileCardEntry {
        final ChatMessage message;
        final String formattedSize;

        FileCardEntry(ChatMessage message, String formattedSize) {
            this.message = message;
            this.formattedSize = formattedSize;
        }
    }

    private ActivityResultLauncher<String[]> multiFilePicker;
    private ActivityResultLauncher<Uri> folderPicker;

    public TransferChatFragment() {
        super(R.layout.fragment_transfer_chat);
    }

    public static TransferChatFragment newInstance(@NonNull String deviceName) {
        TransferChatFragment fragment = new TransferChatFragment();
        Bundle args = new Bundle();
        args.putString(ARG_DEVICE_NAME, deviceName);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            deviceName = getArguments().getString(ARG_DEVICE_NAME, "Danis-PC");
        }

        multiFilePicker = registerForActivityResult(
                new ActivityResultContracts.OpenMultipleDocuments(),
                this::onFilesPicked
        );

        folderPicker = registerForActivityResult(
                new ActivityResultContracts.OpenDocumentTree(),
                this::onFolderPicked
        );
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        TextView deviceNameText = view.findViewById(R.id.tv_chat_device_name);
        deviceNameText.setText(deviceName);

        historyStore = new TransferHistoryStore(requireContext());
        sendViewModel = new ViewModelProvider(requireActivity()).get(SendViewModel.class);
        chatEventChannel = sendViewModel.getChatEventChannel();
        chatRecycler = view.findViewById(R.id.rv_chat_messages);
        chatInput = view.findViewById(R.id.et_chat_input);

        applyBottomDockInsets(view.findViewById(R.id.chat_bottom_dock));
        setupRecyclerView();
        long initialSeq = chatEventChannel.getLatestSeq();
        loadPersistedMessages();
        seedActiveIncomingUploads();
        subscribeToLiveEvents(initialSeq);
        observeFileTransferProgress();
        observeIncomingUploadProgress();
        configureActions(view);
    }

    private void applyBottomDockInsets(View bottomDock) {
        int baseBottom = bottomDock.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(bottomDock, (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.ime() | WindowInsetsCompat.Type.systemBars()
            );
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), baseBottom + insets.bottom);
            return windowInsets;
        });
    }

    private void setupRecyclerView() {
        LinearLayoutManager layoutManager = new LinearLayoutManager(requireContext());
        layoutManager.setStackFromEnd(true);
        chatRecycler.setLayoutManager(layoutManager);

        adapter = new TransferChatAdapter(
                msg -> Toast.makeText(requireContext(), "Opening " + msg.title + "...", Toast.LENGTH_SHORT).show(),
                this::cancelTransferFromCard
        );
        chatRecycler.setAdapter(adapter);
    }

    private void loadPersistedMessages() {
        List<TransferRecord> records = historyStore.getRecordsForPeer(deviceName);
        List<ChatMessage> loaded = new ArrayList<>();
        for (TransferRecord record : records) {
            if (record.kind == TransferRecord.Kind.LINK) {
                if (record.direction == TransferRecord.Direction.RECEIVED) {
                    loaded.add(ChatMessage.incomingText(record.title, "Received"));
                } else {
                    loaded.add(ChatMessage.outgoingText(record.title, "Sent ✓✓"));
                }
            } else if (record.direction == TransferRecord.Direction.RECEIVED) {
                loaded.add(ChatMessage.incomingFile(
                        record.title,
                        FileSizeFormatter.format(record.sizeBytes) + " · Received",
                        record.getIconRes()
                ));
            } else {
                loaded.add(ChatMessage.outgoingFile(
                        record.title,
                        FileSizeFormatter.format(record.sizeBytes) + " · Sent ✓✓",
                        record.getIconRes(),
                        100,
                        true
                ));
            }
        }
        adapter.setInitialMessages(loaded);
    }

    private void configureActions(View view) {
        View.OnClickListener closeChat = v -> getParentFragmentManager().popBackStack();
        view.findViewById(R.id.btn_chat_back).setOnClickListener(closeChat);
        view.findViewById(R.id.btn_chat_disconnect).setOnClickListener(closeChat);

        view.findViewById(R.id.chip_pick_photos).setOnClickListener(v -> multiFilePicker.launch(new String[]{"image/*"}));
        view.findViewById(R.id.chip_pick_videos).setOnClickListener(v -> multiFilePicker.launch(new String[]{"video/*"}));
        view.findViewById(R.id.chip_pick_audio).setOnClickListener(v -> multiFilePicker.launch(new String[]{"audio/*"}));
        view.findViewById(R.id.chip_pick_files).setOnClickListener(v -> multiFilePicker.launch(new String[]{"*/*"}));
        view.findViewById(R.id.btn_chat_attach).setOnClickListener(v -> multiFilePicker.launch(new String[]{"*/*"}));
        view.findViewById(R.id.chip_pick_folder).setOnClickListener(v -> folderPicker.launch(null));

        view.findViewById(R.id.btn_chat_send).setOnClickListener(v -> sendTextMessage());
        chatInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendTextMessage();
                return true;
            }
            return false;
        });
    }

    private void subscribeToLiveEvents(long initialSeq) {
        chatEventListener = event -> {
            if (!isEventForThisChat(event)) {
                return;
            }
            if (event.seq <= initialSeq) {
                return;
            }
            progressHandler.post(() -> {
                if (!isAdded() || "PHONE".equalsIgnoreCase(event.sender)) {
                    return;
                }
                if (event.type == ChatEvent.Type.TEXT) {
                    adapter.addMessage(ChatMessage.incomingText(event.text, "Received"));
                    scrollToBottom();
                } else if (event.type == ChatEvent.Type.FILE_RECEIVED) {
                    if (!event.uploadId.isEmpty()
                            && (activeIncomingUploads.containsKey(event.uploadId)
                            || completedUploadIds.contains(event.uploadId))) {
                        return;
                    }
                    adapter.addMessage(ChatMessage.incomingFile(
                            event.fileName,
                            FileSizeFormatter.format(event.sizeBytes) + " · Received",
                            resolveIconForMime(event.mimeType)
                    ));
                    scrollToBottom();
                } else if (event.type == ChatEvent.Type.TRANSFER_CANCELLED) {
                    handleRemoteCancellation(event);
                }
            });
        };
        chatEventChannel.addListener(chatEventListener);
    }

    private boolean isPeerMatch(@Nullable String peerName) {
        if (peerName == null || peerName.trim().isEmpty()) {
            return true;
        }
        String peer = peerName.trim();
        return peer.equalsIgnoreCase(deviceName)
                || "Desktop".equalsIgnoreCase(peer)
                || "All".equalsIgnoreCase(peer);
    }

    private boolean isEventForThisChat(@NonNull ChatEvent event) {
        return isPeerMatch(event.peerName);
    }

    private void sendTextMessage() {
        String text = chatInput.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        chatInput.setText("");
        historyStore.addRecord(
                text,
                deviceName,
                0L,
                TransferRecord.Direction.SENT,
                TransferRecord.Kind.LINK,
                null
        );
        if (chatEventChannel != null) {
            chatEventChannel.publishText("PHONE", deviceName, text);
        }
        adapter.addMessage(ChatMessage.outgoingText(text, "Sent ✓✓"));
        scrollToBottom();
    }

    private void observeFileTransferProgress() {
        sendViewModel.getFileTransferUpdates().observe(getViewLifecycleOwner(), update -> {
            if (update == null) {
                return;
            }
            OutgoingFileEntry entry = activeOutgoingFiles.get(update.fileId);
            if (entry == null) {
                return;
            }
            int idx = adapter.indexOf(entry.message);
            if (idx < 0) {
                return;
            }
            entry.message.progress = update.percentage;
            if (update.percentage >= 100) {
                entry.message.completed = true;
                entry.message.subtitle = entry.formattedSize + " · Sent ✓✓";
                activeOutgoingFiles.remove(update.fileId);
            } else {
                entry.message.subtitle = entry.formattedSize + " · " + update.percentage + "% · " + update.speed;
            }
            adapter.notifyItemChanged(idx);
        });
    }

    private void seedActiveIncomingUploads() {
        for (SendViewModel.IncomingUploadUpdate active : sendViewModel.getActiveIncomingUploads()) {
            if (!isPeerMatch(active.peerName) || activeIncomingUploads.containsKey(active.uploadId)) {
                continue;
            }
            String formattedSize = FileSizeFormatter.format(Math.max(0L, active.totalBytes));
            String status = active.percentage > 0
                    ? formattedSize + " · " + active.percentage + "%"
                    : formattedSize + " · Receiving...";
            ChatMessage msg = ChatMessage.incomingFile(
                    active.fileName,
                    status,
                    resolveIconForMime(active.mimeType),
                    active.percentage,
                    false
            );
            msg.uploadId = active.uploadId;
            msg.canOpen = false;
            activeIncomingUploads.put(active.uploadId, new FileCardEntry(msg, formattedSize));
            adapter.addMessage(msg);
        }
    }

    private void observeIncomingUploadProgress() {
        sendViewModel.getIncomingUploadUpdates().observe(getViewLifecycleOwner(), update -> {
            if (update != null) {
                handleIncomingUploadUpdate(update);
            }
        });
    }

    private void handleIncomingUploadUpdate(@NonNull SendViewModel.IncomingUploadUpdate update) {
        if (!isPeerMatch(update.peerName)) {
            return;
        }

        if (update.stage == SendViewModel.IncomingUploadUpdate.Stage.STARTED) {
            if (activeIncomingUploads.containsKey(update.uploadId)) {
                return;
            }
            String formattedSize = FileSizeFormatter.format(Math.max(0L, update.totalBytes));
            ChatMessage msg = ChatMessage.incomingFile(
                    update.fileName,
                    formattedSize + " · Receiving...",
                    resolveIconForMime(update.mimeType),
                    update.percentage,
                    false
            );
            msg.uploadId = update.uploadId;
            msg.canOpen = false;
            activeIncomingUploads.put(update.uploadId, new FileCardEntry(msg, formattedSize));
            adapter.addMessage(msg);
            scrollToBottom();
            return;
        }

        FileCardEntry entry = activeIncomingUploads.get(update.uploadId);
        if (update.stage == SendViewModel.IncomingUploadUpdate.Stage.PROGRESS) {
            if (entry == null) {
                return;
            }
            int idx = adapter.indexOf(entry.message);
            if (idx < 0) {
                return;
            }
            entry.message.progress = update.percentage;
            entry.message.subtitle = update.speed != null && !update.speed.isEmpty()
                    ? entry.formattedSize + " · " + update.percentage + "% · " + update.speed
                    : entry.formattedSize + " · " + update.percentage + "%";
            adapter.notifyItemChanged(idx);
            return;
        }

        if (update.stage == SendViewModel.IncomingUploadUpdate.Stage.COMPLETED
                || update.stage == SendViewModel.IncomingUploadUpdate.Stage.CANCELLED) {
            completedUploadIds.add(update.uploadId);
            activeIncomingUploads.remove(update.uploadId);
            if (entry == null) {
                return;
            }
            int idx = adapter.indexOf(entry.message);
            if (idx < 0) {
                return;
            }
            String finalSize = update.totalBytes > 0L
                    ? FileSizeFormatter.format(update.totalBytes)
                    : entry.formattedSize;
            boolean cancelled = update.stage == SendViewModel.IncomingUploadUpdate.Stage.CANCELLED;
            entry.message.progress = cancelled ? entry.message.progress : 100;
            entry.message.completed = true;
            entry.message.cancelled = cancelled;
            entry.message.canOpen = !cancelled && update.success;
            entry.message.subtitle = cancelled
                    ? finalSize + " · Cancelled"
                    : (update.success ? finalSize + " · Received" : finalSize + " · Failed");
            adapter.notifyItemChanged(idx);
        }
    }

    private void cancelTransferFromCard(@NonNull ChatMessage msg) {
        int idx = adapter.indexOf(msg);
        if (msg.type == ChatMessage.Type.OUTGOING_FILE && msg.fileId >= 0) {
            int fileId = msg.fileId;
            OutgoingFileEntry entry = activeOutgoingFiles.remove(fileId);
            msg.cancelled = true;
            msg.completed = true;
            msg.subtitle = (entry != null ? entry.formattedSize + " · " : "") + "Cancelled";
            if (idx >= 0) {
                adapter.notifyItemChanged(idx);
            }
            sendViewModel.cancelOutgoingFile(fileId, deviceName, msg.title);
            return;
        }

        if (msg.type == ChatMessage.Type.INCOMING_FILE && msg.uploadId != null) {
            String uploadId = msg.uploadId;
            FileCardEntry entry = activeIncomingUploads.remove(uploadId);
            completedUploadIds.add(uploadId);
            msg.cancelled = true;
            msg.completed = true;
            msg.canOpen = false;
            msg.subtitle = (entry != null ? entry.formattedSize + " · " : "") + "Cancelled";
            if (idx >= 0) {
                adapter.notifyItemChanged(idx);
            }
            sendViewModel.cancelIncomingUpload(uploadId, deviceName, msg.title);
        }
    }

    private void handleRemoteCancellation(@NonNull ChatEvent event) {
        int targetFileId = extractOfferFileId(event.downloadPath, event.uploadId);
        if (targetFileId >= 0) {
            OutgoingFileEntry entry = activeOutgoingFiles.remove(targetFileId);
            if (entry != null) {
                entry.message.cancelled = true;
                entry.message.completed = true;
                entry.message.subtitle = entry.formattedSize + " · Cancelled";
                int idx = adapter.indexOf(entry.message);
                if (idx >= 0) {
                    adapter.notifyItemChanged(idx);
                }
            }
        }
    }

    private static int extractOfferFileId(@Nullable String downloadPath, @Nullable String transferId) {
        if (transferId != null && transferId.startsWith("offer-")) {
            try {
                return Integer.parseInt(transferId.substring("offer-".length()));
            } catch (NumberFormatException ignored) {
            }
        }
        if (downloadPath != null) {
            int idx = downloadPath.indexOf("id=");
            if (idx >= 0) {
                String raw = downloadPath.substring(idx + 3);
                int amp = raw.indexOf('&');
                if (amp >= 0) {
                    raw = raw.substring(0, amp);
                }
                try {
                    return Integer.parseInt(raw.trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return -1;
    }

    private void onFilesPicked(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }

        for (Uri uri : uris) {
            DocumentFile doc = DocumentFile.fromSingleUri(requireContext(), uri);
            if (doc != null) {
                offerDocumentFile(doc);
            }
        }
        scrollToBottom();
    }

    private void onFolderPicked(@Nullable Uri folderUri) {
        if (folderUri == null) {
            return;
        }
        DocumentFile folder = DocumentFile.fromTreeUri(requireContext(), folderUri);
        if (folder == null) {
            return;
        }

        int offeredCount = 0;
        for (DocumentFile child : folder.listFiles()) {
            if (!child.isDirectory() && child.getName() != null) {
                offerDocumentFile(child);
                offeredCount++;
            }
        }

        if (offeredCount == 0) {
            Toast.makeText(requireContext(), "Selected folder has no files", Toast.LENGTH_SHORT).show();
            return;
        }
        scrollToBottom();
    }

    private void offerDocumentFile(@NonNull DocumentFile doc) {
        String name = doc.getName() != null ? doc.getName() : "Selected file";
        long sizeBytes = Math.max(0L, doc.length());
        String mimeType = doc.getType();
        String formattedSize = FileSizeFormatter.format(sizeBytes);
        TransferRecord.Kind kind = TransferRecord.kindForMime(mimeType);
        Uri uri = doc.getUri();

        historyStore.addRecord(
                name,
                deviceName,
                sizeBytes,
                TransferRecord.Direction.SENT,
                kind,
                uri.toString()
        );

        SharedFile offered = sendViewModel.offerChatFile(deviceName, name, uri, mimeType, sizeBytes);
        String initialStatus = sendViewModel.isServerRunning()
                ? formattedSize + " · Sending..."
                : formattedSize + " · Server offline";

        ChatMessage msg = ChatMessage.outgoingFile(
                name,
                initialStatus,
                resolveIconForMime(mimeType),
                0,
                false
        );
        msg.fileId = offered.getId();
        activeOutgoingFiles.put(offered.getId(), new OutgoingFileEntry(msg, formattedSize));
        adapter.addMessage(msg);
    }

    @DrawableRes
    private static int resolveIconForMime(@Nullable String mimeType) {
        if (mimeType != null) {
            if (mimeType.startsWith("image/")) {
                return R.drawable.ic_3d_image;
            }
            if (mimeType.startsWith("video/")) {
                return R.drawable.ic_3d_video;
            }
            if (mimeType.startsWith("audio/")) {
                return R.drawable.ic_3d_audio;
            }
        }
        return R.drawable.ic_3d_pdf;
    }

    private void scrollToBottom() {
        int count = adapter.getItemCount();
        if (count > 0) {
            chatRecycler.smoothScrollToPosition(count - 1);
        }
    }

    @Override
    public void onDestroyView() {
        if (chatEventChannel != null && chatEventListener != null) {
            chatEventChannel.removeListener(chatEventListener);
            chatEventListener = null;
        }
        activeOutgoingFiles.clear();
        activeIncomingUploads.clear();
        completedUploadIds.clear();
        progressHandler.removeCallbacksAndMessages(null);
        super.onDestroyView();
    }
}
