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
import com.codencode.myfi.feature.history.data.TransferHistoryStore;
import com.codencode.myfi.feature.history.data.TransferRecord;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class HistoryFragment extends Fragment {

    private enum FilterMode {
        ALL,
        SENT,
        RECEIVED
    }

    private final List<TransferRecord> allRecords = new ArrayList<>();
    private TransferHistoryStore historyStore;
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

        historyStore = new TransferHistoryStore(requireContext());
        bindViews(view);
        setupRecyclerView(view);
        configureActions(view);
        reloadHistory();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && historyStore != null) {
            reloadHistory();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (historyStore != null) {
            reloadHistory();
        }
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

    private void reloadHistory() {
        allRecords.clear();
        allRecords.addAll(historyStore.getAllRecords());
        applyFilter();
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
        List<TransferRecord> filtered = new ArrayList<>();
        long totalBytes = 0;

        for (TransferRecord record : allRecords) {
            if (activeFilter == FilterMode.SENT && record.direction != TransferRecord.Direction.SENT) {
                continue;
            }
            if (activeFilter == FilterMode.RECEIVED && record.direction != TransferRecord.Direction.RECEIVED) {
                continue;
            }
            if (!searchQuery.isEmpty()
                    && !record.title.toLowerCase(Locale.ROOT).contains(searchQuery)
                    && !record.peerName.toLowerCase(Locale.ROOT).contains(searchQuery)) {
                continue;
            }
            filtered.add(record);
            totalBytes += record.sizeBytes;
        }

        adapter.submitRecords(filtered);
        emptyText.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);

        String formattedSize = FileSizeFormatter.format(totalBytes);
        summaryText.setText(filtered.size() + " Items · " + formattedSize + " Total");

        if (allRecords.isEmpty()) {
            syncText.setText("No transfers recorded yet");
        } else {
            TransferRecord latest = allRecords.get(0);
            syncText.setText("Last activity with " + latest.peerName);
        }
    }

    private void handleItemAction(@NonNull TransferRecord record) {
        if (record.kind == TransferRecord.Kind.LINK) {
            ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("MyFi Link", record.title));
                Toast.makeText(requireContext(), "Copied: " + record.title, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (record.direction == TransferRecord.Direction.RECEIVED) {
            Toast.makeText(requireContext(), "Opening " + record.title + "...", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(requireContext(), record.title + " already sent", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClearHistory() {
        if (allRecords.isEmpty()) {
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Clear History")
                .setMessage("Remove all transfer history entries?")
                .setPositiveButton("Clear", (dialog, which) -> {
                    historyStore.clearAll();
                    reloadHistory();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
