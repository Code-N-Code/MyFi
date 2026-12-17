package com.codencode.myfi.feature.chat.ui;

import androidx.annotation.DrawableRes;

public final class ChatMessage {

    public enum Type {
        OUTGOING_FILE,
        INCOMING_FILE,
        OUTGOING_TEXT,
        INCOMING_TEXT
    }

    public final Type type;
    public final String title;
    public String subtitle;
    @DrawableRes
    public final int iconRes;
    public int progress;
    public boolean completed;
    public boolean cancelled;
    public boolean canOpen;
    public int fileId = -1;
    public String uploadId;

    private ChatMessage(
            Type type,
            String title,
            String subtitle,
            @DrawableRes int iconRes,
            int progress,
            boolean completed,
            boolean canOpen
    ) {
        this.type = type;
        this.title = title;
        this.subtitle = subtitle;
        this.iconRes = iconRes;
        this.progress = progress;
        this.completed = completed;
        this.canOpen = canOpen;
    }

    public static ChatMessage outgoingFile(
            String fileName,
            String subtitle,
            @DrawableRes int iconRes,
            int progress,
            boolean completed
    ) {
        return new ChatMessage(Type.OUTGOING_FILE, fileName, subtitle, iconRes, progress, completed, false);
    }

    public static ChatMessage incomingFile(String fileName, String subtitle, @DrawableRes int iconRes) {
        return incomingFile(fileName, subtitle, iconRes, 100, true);
    }

    public static ChatMessage incomingFile(
            String fileName,
            String subtitle,
            @DrawableRes int iconRes,
            int progress,
            boolean completed
    ) {
        return new ChatMessage(Type.INCOMING_FILE, fileName, subtitle, iconRes, progress, completed, completed);
    }

    public static ChatMessage outgoingText(String text, String badge) {
        return new ChatMessage(Type.OUTGOING_TEXT, text, badge, 0, 100, true, false);
    }

    public static ChatMessage incomingText(String text, String badge) {
        return new ChatMessage(Type.INCOMING_TEXT, text, badge, 0, 100, true, false);
    }
}
