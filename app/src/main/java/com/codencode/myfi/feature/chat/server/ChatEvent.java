package com.codencode.myfi.feature.chat.server;

import com.codencode.myfi.core.format.JsonWriter;

/**
 * Immutable real-time chat/transfer event shared between the phone UI and connected desktop clients.
 */
public final class ChatEvent {

    public enum Type {
        TEXT,
        FILE_OFFER,
        FILE_RECEIVED,
        TRANSFER_CANCELLED,
        SESSION_CLOSED
    }

    public final long seq;
    public final Type type;
    public final String sender;
    public final String peerName;
    public final String text;
    public final String fileName;
    public final long sizeBytes;
    public final String mimeType;
    public final String downloadPath;
    public final String localUri;
    public final String uploadId;
    public final long timestampMillis;

    public ChatEvent(
            long seq,
            Type type,
            String sender,
            String peerName,
            String text,
            String fileName,
            long sizeBytes,
            String mimeType,
            String downloadPath,
            long timestampMillis
    ) {
        this(seq, type, sender, peerName, text, fileName, sizeBytes, mimeType, downloadPath, "", "", timestampMillis);
    }

    public ChatEvent(
            long seq,
            Type type,
            String sender,
            String peerName,
            String text,
            String fileName,
            long sizeBytes,
            String mimeType,
            String downloadPath,
            String localUri,
            long timestampMillis
    ) {
        this(seq, type, sender, peerName, text, fileName, sizeBytes, mimeType, downloadPath, localUri, "", timestampMillis);
    }

    public ChatEvent(
            long seq,
            Type type,
            String sender,
            String peerName,
            String text,
            String fileName,
            long sizeBytes,
            String mimeType,
            String downloadPath,
            String localUri,
            String uploadId,
            long timestampMillis
    ) {
        this.seq = seq;
        this.type = type;
        this.sender = sender != null ? sender : "";
        this.peerName = peerName != null ? peerName : "";
        this.text = text != null ? text : "";
        this.fileName = fileName != null ? fileName : "";
        this.sizeBytes = Math.max(0L, sizeBytes);
        this.mimeType = mimeType != null ? mimeType : "";
        this.downloadPath = downloadPath != null ? downloadPath : "";
        this.localUri = localUri != null ? localUri : "";
        this.uploadId = uploadId != null ? uploadId : "";
        this.timestampMillis = timestampMillis;
    }

    public void writeJson(JsonWriter writer) {
        writer.beginObject()
                .field("seq", seq)
                .field("type", type.name())
                .field("sender", sender)
                .field("peerName", peerName)
                .field("text", text)
                .field("fileName", fileName)
                .field("sizeBytes", sizeBytes)
                .field("mimeType", mimeType)
                .field("downloadPath", downloadPath)
                .field("uploadId", uploadId)
                .field("timestamp", timestampMillis)
                .endObject();
    }
}
