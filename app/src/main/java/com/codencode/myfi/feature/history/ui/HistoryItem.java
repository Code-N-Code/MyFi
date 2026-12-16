package com.codencode.myfi.feature.history.ui;

import androidx.annotation.DrawableRes;

public final class HistoryItem {

    public enum Direction {
        SENT,
        RECEIVED
    }

    public enum Kind {
        IMAGE,
        PDF,
        VIDEO,
        LINK
    }

    public final String title;
    public final String subtitle;
    public final String section;
    public final long sizeBytes;
    public final Direction direction;
    public final Kind kind;
    @DrawableRes
    public final int iconRes;

    public HistoryItem(
            String title,
            String subtitle,
            String section,
            long sizeBytes,
            Direction direction,
            Kind kind,
            @DrawableRes int iconRes
    ) {
        this.title = title;
        this.subtitle = subtitle;
        this.section = section;
        this.sizeBytes = sizeBytes;
        this.direction = direction;
        this.kind = kind;
        this.iconRes = iconRes;
    }
}
