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

import java.util.Arrays;
import java.util.List;

public class TransferChatFragment extends Fragment {

    private static final String ARG_DEVICE_NAME = "device_name";

    private final Handler progressHandler = new Handler(Looper.getMainLooper());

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

        chatRecycler = view.findViewById(R.id.rv_chat_messages);
        chatInput = view.findViewById(R.id.et_chat_input);

        applyBottomDockInsets(view.findViewById(R.id.chat_bottom_dock));
        setupRecyclerView();
        seedInitialMessages();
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

    private void seedInitialMessages() {
        // Sample conversation until live two-way WebSocket/HTTP push is wired
        adapter.setInitialMessages(Arrays.asList(
                ChatMessage.outgoingFile(
                        "vacation_photo.jpg",
                        "4.2 MB · Sent ✓✓",
                        R.drawable.ic_3d_image,
                        100,
                        true
                ),
                ChatMessage.outgoingFile(
                        "demo_clip.mp4",
                        "18.4 / 24.0 MB · 42 MB/s",
                        R.drawable.ic_3d_video,
                        76,
                        false
                ),
                ChatMessage.incomingFile(
                        "project_brief.pdf",
                        "1.8 MB · Received from PC",
                        R.drawable.ic_3d_pdf
                ),
                ChatMessage.outgoingText("https://localhost:3000/test", "Copied")
        ));
    }

    private void configureActions(View view) {
        View.OnClickListener closeChat = v -> getParentFragmentManager().popBackStack();
        view.findViewById(R.id.btn_chat_back).setOnClickListener(closeChat);
        view.findViewById(R.id.btn_chat_disconnect).setOnClickListener(closeChat);

        view.findViewById(R.id.chip_pick_photos).setOnClickListener(v -> multiFilePicker.launch("image/*"));
        view.findViewById(R.id.chip_pick_videos).setOnClickListener(v -> multiFilePicker.launch("video/*"));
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

    @DrawableRes
    private static int resolveIconForMime(@Nullable String mimeType) {
        if (mimeType != null) {
            if (mimeType.startsWith("image/")) {
                return R.drawable.ic_3d_image;
            }
            if (mimeType.startsWith("video/")) {
                return R.drawable.ic_3d_video;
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
