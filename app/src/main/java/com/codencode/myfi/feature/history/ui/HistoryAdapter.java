package com.codencode.myfi.feature.history.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.codencode.myfi.R;

import java.util.ArrayList;
import java.util.List;

public class HistoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnActionClickListener {
        void onActionClick(@NonNull HistoryItem item);
    }

    private static final int TYPE_SECTION = 0;
    private static final int TYPE_ENTRY = 1;

    private final List<Object> rows = new ArrayList<>();
    private final OnActionClickListener actionListener;

    public HistoryAdapter(@NonNull OnActionClickListener actionListener) {
        this.actionListener = actionListener;
    }

    public void submitItems(@NonNull List<HistoryItem> items) {
        rows.clear();
        String currentSection = null;
        for (HistoryItem item : items) {
            if (!item.section.equals(currentSection)) {
                currentSection = item.section;
                rows.add(currentSection);
            }
            rows.add(item);
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position) instanceof String ? TYPE_SECTION : TYPE_ENTRY;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_SECTION) {
            View view = inflater.inflate(R.layout.item_history_section, parent, false);
            return new SectionViewHolder(view);
        }
        View view = inflater.inflate(R.layout.item_history_entry, parent, false);
        return new EntryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof SectionViewHolder) {
            ((SectionViewHolder) holder).title.setText((String) rows.get(position));
            return;
        }

        HistoryItem item = (HistoryItem) rows.get(position);
        EntryViewHolder entryHolder = (EntryViewHolder) holder;
        Context context = entryHolder.itemView.getContext();

        entryHolder.title.setText(item.title);
        entryHolder.subtitle.setText(item.subtitle);
        entryHolder.icon.setImageResource(item.iconRes);

        boolean isPeachIcon = item.kind == HistoryItem.Kind.IMAGE || item.kind == HistoryItem.Kind.PDF;
        entryHolder.iconContainer.setBackgroundResource(
                isPeachIcon ? R.drawable.bg_bento_card_peach : R.drawable.bg_pill_muted
        );

        if (item.kind == HistoryItem.Kind.LINK) {
            entryHolder.action.setText("Copy");
            entryHolder.action.setBackgroundResource(R.drawable.bg_pill_muted);
            entryHolder.action.setTextColor(ContextCompat.getColor(context, R.color.myfi_text_primary));
        } else if (item.direction == HistoryItem.Direction.RECEIVED) {
            entryHolder.action.setText("Open");
            entryHolder.action.setBackgroundResource(R.drawable.bg_pill_muted);
            entryHolder.action.setTextColor(ContextCompat.getColor(context, R.color.myfi_text_primary));
        } else {
            entryHolder.action.setText("Sent");
            entryHolder.action.setBackgroundResource(R.drawable.bg_pill_green);
            entryHolder.action.setTextColor(ContextCompat.getColor(context, R.color.myfi_green_text));
        }

        entryHolder.action.setOnClickListener(v -> actionListener.onActionClick(item));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static final class SectionViewHolder extends RecyclerView.ViewHolder {
        final TextView title;

        SectionViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_section_title);
        }
    }

    static final class EntryViewHolder extends RecyclerView.ViewHolder {
        final FrameLayout iconContainer;
        final ImageView icon;
        final TextView title;
        final TextView subtitle;
        final TextView action;

        EntryViewHolder(@NonNull View itemView) {
            super(itemView);
            iconContainer = itemView.findViewById(R.id.icon_container);
            icon = itemView.findViewById(R.id.iv_item_icon);
            title = itemView.findViewById(R.id.tv_item_title);
            subtitle = itemView.findViewById(R.id.tv_item_subtitle);
            action = itemView.findViewById(R.id.tv_item_action);
        }
    }
}
