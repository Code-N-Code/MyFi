package com.codencode.myfi.feature.history.data;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.codencode.myfi.R;
import com.codencode.myfi.core.format.FileSizeFormatter;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Date;

public final class TransferRecord {

    public enum Direction {
        SENT,
        RECEIVED
    }

    public enum Kind {
        IMAGE,
        PDF,
        VIDEO,
        AUDIO,
        LINK,
        FILE
    }

    public final long id;
    public final String title;
    public final String peerName;
    public final long sizeBytes;
    public final Direction direction;
    public final Kind kind;
    public final long timestampMillis;
    @Nullable
    public final String localUri;

    public TransferRecord(
            long id,
            @NonNull String title,
            @NonNull String peerName,
            long sizeBytes,
            @NonNull Direction direction,
            @NonNull Kind kind,
            long timestampMillis,
            @Nullable String localUri
    ) {
        this.id = id;
        this.title = title;
        this.peerName = peerName;
        this.sizeBytes = sizeBytes;
        this.direction = direction;
        this.kind = kind;
        this.timestampMillis = timestampMillis;
        this.localUri = localUri;
    }

    @DrawableRes
    public int getIconRes() {
        switch (kind) {
            case IMAGE:
                return R.drawable.ic_3d_image;
            case VIDEO:
                return R.drawable.ic_3d_video;
            case AUDIO:
                return R.drawable.ic_3d_audio;
            case LINK:
                return R.drawable.ic_3d_link;
            case PDF:
            case FILE:
            default:
                return R.drawable.ic_3d_pdf;
        }
    }

    @NonNull
    public String formatSection(long nowMillis) {
        long todayStart = startOfDayMillis(nowMillis);
        long yesterdayStart = todayStart - 86_400_000L;
        if (timestampMillis >= todayStart) {
            return "TODAY";
        }
        if (timestampMillis >= yesterdayStart) {
            return "YESTERDAY";
        }
        return "EARLIER";
    }

    @NonNull
    public String formatSubtitle() {
        String timeStr = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(timestampMillis));
        if (kind == Kind.LINK) {
            return "Text Snippet · " + peerName + " · " + timeStr;
        }
        String sizeStr = FileSizeFormatter.format(sizeBytes);
        String verb = direction == Direction.RECEIVED ? "Received" : "Sent to";
        return sizeStr + " · " + verb + " " + peerName + " · " + timeStr;
    }

    @NonNull
    public String formatCompactSummary() {
        if (kind == Kind.LINK) {
            return title + " · " + peerName;
        }
        return title + " · " + FileSizeFormatter.format(sizeBytes) + " · " + peerName;
    }

    public static long startOfDayMillis(long timeMillis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(timeMillis);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    @NonNull
    public static Kind kindForMime(@Nullable String mimeType) {
        if (mimeType != null) {
            if (mimeType.startsWith("image/")) {
                return Kind.IMAGE;
            }
            if (mimeType.startsWith("video/")) {
                return Kind.VIDEO;
            }
            if (mimeType.startsWith("audio/")) {
                return Kind.AUDIO;
            }
            if ("application/pdf".equals(mimeType)) {
                return Kind.PDF;
            }
        }
        return Kind.FILE;
    }
}
