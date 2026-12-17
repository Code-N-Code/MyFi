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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.codencode.myfi.R;
import com.codencode.myfi.core.format.FileSizeFormatter;
import com.codencode.myfi.feature.history.data.TransferHistoryStore;
import com.codencode.myfi.feature.history.data.TransferRecord;

import java.util.ArrayList;
import java.util.List;

public class TransferChatFragment extends Fragment {

    private static final String ARG_DEVICE_NAME = "device_name";

    private final Handler progressHandler = new Handler(Looper.getMainLooper());

    private TransferHistoryStore historyStore;
    private RecyclerView chatRecycler;
    private TransferChatAdapter adapter;
    private EditText chatInput;
    private String deviceName = "Danis-PC";

    private ActivityResultLauncher<String> multiFilePicker;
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
                new ActivityResultContracts.GetMultipleContents(),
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
        chatRecycler = view.findViewById(R.id.rv_chat_messages);
        chatInput = view.findViewById(R.id.et_chat_input);

        applyBottomDockInsets(view.findViewById(R.id.chat_bottom_dock));
        setupRecyclerView();
        loadPersistedMessages();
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

        adapter = new TransferChatAdapter(msg ->
                Toast.makeText(requireContext(), "Opening " + msg.title + "...", Toast.LENGTH_SHORT).show()
        );
        chatRecycler.setAdapter(adapter);
    }

    private void loadPersistedMessages() {
        List<TransferRecord> records = historyStore.getRecordsForPeer(deviceName);
        List<ChatMessage> loaded = new ArrayList<>();
        for (TransferRecord record : records) {
            if (record.kind == TransferRecord.Kind.LINK) {
                loaded.add(ChatMessage.outgoingText(record.title, "Sent ✓✓"));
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

        view.findViewById(R.id.chip_pick_photos).setOnClickListener(v -> multiFilePicker.launch("image/*"));
        view.findViewById(R.id.chip_pick_videos).setOnClickListener(v -> multiFilePicker.launch("video/*"));
        view.findViewById(R.id.chip_pick_audio).setOnClickListener(v -> multiFilePicker.launch("audio/*"));
        view.findViewById(R.id.chip_pick_files).setOnClickListener(v -> multiFilePicker.launch("*/*"));
        view.findViewById(R.id.btn_chat_attach).setOnClickListener(v -> multiFilePicker.launch("*/*"));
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
        adapter.addMessage(ChatMessage.outgoingText(text, "Sent ✓✓"));
        scrollToBottom();
    }

    private void onFilesPicked(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }

        for (Uri uri : uris) {
            DocumentFile doc = DocumentFile.fromSingleUri(requireContext(), uri);
            String name = doc != null && doc.getName() != null ? doc.getName() : "Selected file";
            long sizeBytes = doc != null ? doc.length() : 0L;
            String mimeType = doc != null ? doc.getType() : null;
            String formattedSize = FileSizeFormatter.format(Math.max(0L, sizeBytes));
            TransferRecord.Kind kind = resolveKindForMime(mimeType);

            historyStore.addRecord(
                    name,
                    deviceName,
                    sizeBytes,
                    TransferRecord.Direction.SENT,
                    kind,
                    uri.toString()
            );

            ChatMessage msg = ChatMessage.outgoingFile(
                    name,
                    formattedSize + " · Sending...",
                    resolveIconForMime(mimeType),
                    15,
                    false
            );
            adapter.addMessage(msg);
            animateTransfer(msg, formattedSize);
        }
        scrollToBottom();
    }

    private void onFolderPicked(@Nullable Uri folderUri) {
        if (folderUri == null) {
            return;
        }
        DocumentFile folder = DocumentFile.fromTreeUri(requireContext(), folderUri);
        String folderName = folder != null && folder.getName() != null ? folder.getName() : "Shared Folder";
        int itemCount = folder != null ? folder.listFiles().length : 0;

        historyStore.addRecord(
                folderName,
                deviceName,
                0L,
                TransferRecord.Direction.SENT,
                TransferRecord.Kind.FILE,
                folderUri.toString()
        );

        ChatMessage msg = ChatMessage.outgoingFile(
                folderName,
                itemCount + " items · Sending...",
                R.drawable.ic_3d_folder,
                20,
                false
        );
        adapter.addMessage(msg);
        scrollToBottom();
        animateTransfer(msg, itemCount + " items");
    }

    private void animateTransfer(ChatMessage msg, String labelPrefix) {
        Runnable step = new Runnable() {
            @Override
            public void run() {
                if (!isAdded()) {
                    return;
                }
                int idx = adapter.indexOf(msg);
                if (idx < 0) {
                    return;
                }
                if (msg.progress >= 100) {
                    msg.completed = true;
                    msg.subtitle = labelPrefix + " · Sent ✓✓";
                    adapter.notifyItemChanged(idx);
                    return;
                }
                msg.progress = Math.min(100, msg.progress + 25);
                msg.subtitle = labelPrefix + " · " + msg.progress + "%";
                adapter.notifyItemChanged(idx);
                progressHandler.postDelayed(this, 220);
            }
        };
        progressHandler.postDelayed(step, 220);
    }

    private static TransferRecord.Kind resolveKindForMime(@Nullable String mimeType) {
        if (mimeType != null) {
            if (mimeType.startsWith("image/")) {
                return TransferRecord.Kind.IMAGE;
            }
            if (mimeType.startsWith("video/")) {
                return TransferRecord.Kind.VIDEO;
            }
            if (mimeType.startsWith("audio/")) {
                return TransferRecord.Kind.AUDIO;
            }
            if (mimeType.equals("application/pdf")) {
                return TransferRecord.Kind.PDF;
            }
        }
        return TransferRecord.Kind.FILE;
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
        progressHandler.removeCallbacksAndMessages(null);
        super.onDestroyView();
    }
}
