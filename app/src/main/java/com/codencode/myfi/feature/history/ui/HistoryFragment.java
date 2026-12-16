package com.codencode.myfi.feature.history.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.codencode.myfi.R;
import com.codencode.myfi.core.format.FileSizeFormatter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HistoryFragment extends Fragment {

    private enum FilterMode {
        ALL,
        SENT,
        RECEIVED
    }

    private final List<HistoryItem> allItems = new ArrayList<>();
    private HistoryAdapter adapter;
    private FilterMode activeFilter = FilterMode.ALL;
    private String searchQuery = "";

    private View searchBox;
    private EditText searchInput;
    private TextView filterAll;
    private TextView filterSent;
    private TextView filterReceived;
    private TextView summaryText;
    private TextView syncText;
    private TextView emptyText;

    public HistoryFragment() {
        super(R.layout.fragment_history);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        bindViews(view);
        seedPlaceholderItems();
        setupRecyclerView(view);
        configureActions(view);
        applyFilter();
    }

    private void bindViews(View view) {
        searchBox = view.findViewById(R.id.history_search_box);
        searchInput = view.findViewById(R.id.et_history_search);
        filterAll = view.findViewById(R.id.filter_all);
        filterSent = view.findViewById(R.id.filter_sent);
        filterReceived = view.findViewById(R.id.filter_received);
        summaryText = view.findViewById(R.id.tv_history_summary);
        syncText = view.findViewById(R.id.tv_history_sync);
        emptyText = view.findViewById(R.id.tv_history_empty);
    }

    private void seedPlaceholderItems() {
        allItems.clear();
        allItems.add(new HistoryItem(
                "vacation_photo.jpg",
                "4.2 MB · Sent to Danis-PC · 9:14 PM",
                "TODAY",
                4_404_019L,
                HistoryItem.Direction.SENT,
                HistoryItem.Kind.IMAGE,
                R.drawable.ic_3d_image
        ));
        allItems.add(new HistoryItem(
                "project_brief.pdf",
                "1.8 MB · Received · Danis-PC · 8:40 PM",
                "TODAY",
                1_887_436L,
                HistoryItem.Direction.RECEIVED,
                HistoryItem.Kind.PDF,
                R.drawable.ic_3d_pdf
        ));
        allItems.add(new HistoryItem(
                "demo_clip.mp4",
                "24.00 MB · Sent to Work-Laptop · 5:12 PM",
                "TODAY",
                25_165_824L,
                HistoryItem.Direction.SENT,
                HistoryItem.Kind.VIDEO,
                R.drawable.ic_3d_video
        ));
        allItems.add(new HistoryItem(
                "https://localhost:3000/test",
                "Text Snippet · Browser QR · Yesterday",
                "YESTERDAY",
                0L,
                HistoryItem.Direction.SENT,
                HistoryItem.Kind.LINK,
                R.drawable.ic_3d_link
        ));
    }

    private void setupRecyclerView(View view) {
        RecyclerView recyclerView = view.findViewById(R.id.rv_history_list);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new HistoryAdapter(this::handleItemAction);
        recyclerView.setAdapter(adapter);
    }

    private void configureActions(View view) {
        view.findViewById(R.id.btn_history_search).setOnClickListener(v -> toggleSearch());
        view.findViewById(R.id.btn_history_clear).setOnClickListener(v -> confirmClearHistory());

        filterAll.setOnClickListener(v -> selectFilter(FilterMode.ALL));
        filterSent.setOnClickListener(v -> selectFilter(FilterMode.SENT));
        filterReceived.setOnClickListener(v -> selectFilter(FilterMode.RECEIVED));

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void toggleSearch() {
        boolean showing = searchBox.getVisibility() == View.VISIBLE;
        if (showing) {
            searchBox.setVisibility(View.GONE);
            searchInput.setText("");
        } else {
            searchBox.setVisibility(View.VISIBLE);
            searchInput.requestFocus();
        }
    }

    private void selectFilter(FilterMode mode) {
        activeFilter = mode;
        styleFilterPill(filterAll, mode == FilterMode.ALL);
        styleFilterPill(filterSent, mode == FilterMode.SENT);
        styleFilterPill(filterReceived, mode == FilterMode.RECEIVED);
        applyFilter();
    }

    private void styleFilterPill(TextView pill, boolean selected) {
        pill.setBackgroundResource(selected ? R.drawable.bg_pill_orange_solid : R.drawable.bg_bento_card);
        pill.setTextColor(ContextCompat.getColor(
                requireContext(),
                selected ? R.color.white : R.color.myfi_text_primary
        ));
    }

    private void applyFilter() {
        List<HistoryItem> filtered = new ArrayList<>();
        long totalBytes = 0;

        for (HistoryItem item : allItems) {
            if (activeFilter == FilterMode.SENT && item.direction != HistoryItem.Direction.SENT) {
                continue;
            }
            if (activeFilter == FilterMode.RECEIVED && item.direction != HistoryItem.Direction.RECEIVED) {
                continue;
            }
            if (!searchQuery.isEmpty()
                    && !item.title.toLowerCase(Locale.ROOT).contains(searchQuery)
                    && !item.subtitle.toLowerCase(Locale.ROOT).contains(searchQuery)) {
                continue;
            }
            filtered.add(item);
            totalBytes += item.sizeBytes;
        }

        adapter.submitItems(filtered);
        emptyText.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);

        String formattedSize = FileSizeFormatter.format(totalBytes);
        summaryText.setText(filtered.size() + " Items · " + formattedSize + " Total");
        syncText.setText(allItems.isEmpty()
                ? "History cleared"
                : "Last sync with Danis-PC · Today");
    }

    private void handleItemAction(@NonNull HistoryItem item) {
        if (item.kind == HistoryItem.Kind.LINK) {
            ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("MyFi Link", item.title));
                Toast.makeText(requireContext(), "Copied: " + item.title, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (item.direction == HistoryItem.Direction.RECEIVED) {
            Toast.makeText(requireContext(), "Opening " + item.title + "...", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(requireContext(), item.title + " already sent", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClearHistory() {
        if (allItems.isEmpty()) {
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Clear History")
                .setMessage("Remove all transfer history entries?")
                .setPositiveButton("Clear", (dialog, which) -> {
                    allItems.clear();
                    applyFilter();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
