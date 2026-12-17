package com.codencode.myfi.feature.chat.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.codencode.myfi.R;

import java.util.ArrayList;
import java.util.List;

public class TransferChatAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnIncomingOpenListener {
        void onOpenClicked(@NonNull ChatMessage message);
    }

    public interface OnCancelTransferListener {
        void onCancelClicked(@NonNull ChatMessage message);
    }

    private static final int TYPE_OUTGOING_FILE = 0;
    private static final int TYPE_INCOMING_FILE = 1;
    private static final int TYPE_OUTGOING_TEXT = 2;
    private static final int TYPE_INCOMING_TEXT = 3;

    private final List<ChatMessage> messages = new ArrayList<>();
    private final OnIncomingOpenListener openListener;
    private final OnCancelTransferListener cancelListener;

    public TransferChatAdapter(
            @NonNull OnIncomingOpenListener openListener,
            @NonNull OnCancelTransferListener cancelListener
    ) {
        this.openListener = openListener;
        this.cancelListener = cancelListener;
    }

    public void addMessage(@NonNull ChatMessage message) {
        messages.add(message);
        notifyItemInserted(messages.size() - 1);
    }

    public void setInitialMessages(@NonNull List<ChatMessage> initial) {
        messages.clear();
        messages.addAll(initial);
        notifyDataSetChanged();
    }

    public int indexOf(@NonNull ChatMessage message) {
        return messages.indexOf(message);
    }

    @Override
    public int getItemViewType(int position) {
        ChatMessage.Type type = messages.get(position).type;
        if (type == ChatMessage.Type.INCOMING_FILE) {
            return TYPE_INCOMING_FILE;
        }
        if (type == ChatMessage.Type.OUTGOING_TEXT) {
            return TYPE_OUTGOING_TEXT;
        }
        if (type == ChatMessage.Type.INCOMING_TEXT) {
            return TYPE_INCOMING_TEXT;
        }
        return TYPE_OUTGOING_FILE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_INCOMING_FILE) {
            return new IncomingFileHolder(inflater.inflate(R.layout.item_chat_incoming_file, parent, false));
        }
        if (viewType == TYPE_OUTGOING_TEXT) {
            return new OutgoingTextHolder(inflater.inflate(R.layout.item_chat_outgoing_text, parent, false));
        }
        if (viewType == TYPE_INCOMING_TEXT) {
            return new IncomingTextHolder(inflater.inflate(R.layout.item_chat_incoming_text, parent, false));
        }
        return new OutgoingFileHolder(inflater.inflate(R.layout.item_chat_outgoing_file, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        ChatMessage msg = messages.get(position);
        if (holder instanceof OutgoingFileHolder) {
            OutgoingFileHolder outHolder = (OutgoingFileHolder) holder;
            outHolder.icon.setImageResource(msg.iconRes);
            outHolder.title.setText(msg.title);
            outHolder.subtitle.setText(msg.subtitle);
            if (msg.completed || msg.cancelled) {
                outHolder.progressRow.setVisibility(View.GONE);
            } else {
                outHolder.progressRow.setVisibility(View.VISIBLE);
                outHolder.progressBar.setProgress(msg.progress);
                outHolder.percentText.setText(msg.progress + "%");
                outHolder.cancelButton.setOnClickListener(v -> cancelListener.onCancelClicked(msg));
            }
        } else if (holder instanceof IncomingFileHolder) {
            IncomingFileHolder inHolder = (IncomingFileHolder) holder;
            inHolder.icon.setImageResource(msg.iconRes);
            inHolder.title.setText(msg.title);
            inHolder.subtitle.setText(msg.subtitle);
            if (msg.completed || msg.cancelled) {
                inHolder.progressRow.setVisibility(View.GONE);
                inHolder.openButton.setVisibility(msg.canOpen && !msg.cancelled ? View.VISIBLE : View.GONE);
                inHolder.openButton.setOnClickListener(v -> openListener.onOpenClicked(msg));
            } else {
                inHolder.progressRow.setVisibility(View.VISIBLE);
                inHolder.openButton.setVisibility(View.GONE);
                inHolder.progressBar.setProgress(msg.progress);
                inHolder.percentText.setText(msg.progress + "%");
                inHolder.cancelButton.setOnClickListener(v -> cancelListener.onCancelClicked(msg));
            }
        } else if (holder instanceof OutgoingTextHolder) {
            OutgoingTextHolder textHolder = (OutgoingTextHolder) holder;
            textHolder.text.setText(msg.title);
            textHolder.badge.setText(msg.subtitle);
        } else if (holder instanceof IncomingTextHolder) {
            IncomingTextHolder textHolder = (IncomingTextHolder) holder;
            textHolder.text.setText(msg.title);
            textHolder.badge.setText(msg.subtitle);
        }
    }

    @Override
    public int getItemCount() {
        return messages.size();
    }

    static final class OutgoingFileHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;
        final TextView subtitle;
        final View progressRow;
        final ProgressBar progressBar;
        final TextView percentText;
        final TextView cancelButton;

        OutgoingFileHolder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.iv_chat_out_icon);
            title = itemView.findViewById(R.id.tv_chat_out_title);
            subtitle = itemView.findViewById(R.id.tv_chat_out_subtitle);
            progressRow = itemView.findViewById(R.id.chat_out_progress_row);
            progressBar = itemView.findViewById(R.id.pb_chat_out_progress);
            percentText = itemView.findViewById(R.id.tv_chat_out_percent);
            cancelButton = itemView.findViewById(R.id.btn_chat_out_cancel);
        }
    }

    static final class IncomingFileHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;
        final TextView subtitle;
        final TextView openButton;
        final View progressRow;
        final ProgressBar progressBar;
        final TextView percentText;
        final TextView cancelButton;

        IncomingFileHolder(@NonNull View itemView) {
            super(itemView);
            icon = itemView.findViewById(R.id.iv_chat_in_icon);
            title = itemView.findViewById(R.id.tv_chat_in_title);
            subtitle = itemView.findViewById(R.id.tv_chat_in_subtitle);
            openButton = itemView.findViewById(R.id.btn_chat_in_open);
            progressRow = itemView.findViewById(R.id.chat_in_progress_row);
            progressBar = itemView.findViewById(R.id.pb_chat_in_progress);
            percentText = itemView.findViewById(R.id.tv_chat_in_percent);
            cancelButton = itemView.findViewById(R.id.btn_chat_in_cancel);
        }
    }

    static final class OutgoingTextHolder extends RecyclerView.ViewHolder {
        final TextView text;
        final TextView badge;

        OutgoingTextHolder(@NonNull View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.tv_chat_out_text);
            badge = itemView.findViewById(R.id.tv_chat_out_text_badge);
        }
    }

    static final class IncomingTextHolder extends RecyclerView.ViewHolder {
        final TextView text;
        final TextView badge;

        IncomingTextHolder(@NonNull View itemView) {
            super(itemView);
            text = itemView.findViewById(R.id.tv_chat_in_text);
            badge = itemView.findViewById(R.id.tv_chat_in_text_badge);
        }
    }
}
