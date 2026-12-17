package com.codencode.myfi.feature.chat.server;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory event stream supporting long-polling HTTP clients and live Android UI listeners.
 */
public final class ChatEventChannel {

    public interface EventListener {
        void onChatEvent(ChatEvent event);
    }

    public static final class EventsBatch {
        public final long latestSeq;
        public final List<ChatEvent> events;

        public EventsBatch(long latestSeq, List<ChatEvent> events) {
            this.latestSeq = latestSeq;
            this.events = events;
        }
    }

    private static final int MAX_BUFFERED_EVENTS = 500;

    private final Object lock = new Object();
    private final List<ChatEvent> events = new ArrayList<>();
    private final List<EventListener> listeners = new CopyOnWriteArrayList<>();

    private long nextSeq = 1L;
    private boolean closed;

    public void open() {
        synchronized (lock) {
            closed = false;
        }
    }

    public void closeWaiters() {
        synchronized (lock) {
            closed = true;
            lock.notifyAll();
        }
    }

    public void addListener(EventListener listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public void removeListener(EventListener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public ChatEvent publishText(String sender, String peerName, String text) {
        return publish(ChatEvent.Type.TEXT, sender, peerName, text, "", 0L, "", "", "", "");
    }

    public ChatEvent publishFileOffer(
            String sender,
            String peerName,
            String fileName,
            long sizeBytes,
            String mimeType,
            String downloadPath
    ) {
        return publish(ChatEvent.Type.FILE_OFFER, sender, peerName, "", fileName, sizeBytes, mimeType, downloadPath, "", "");
    }

    public ChatEvent publishFileReceived(
            String sender,
            String peerName,
            String fileName,
            long sizeBytes,
            String mimeType
    ) {
        return publishFileReceived(sender, peerName, fileName, sizeBytes, mimeType, "", "");
    }

    public ChatEvent publishFileReceived(
            String sender,
            String peerName,
            String fileName,
            long sizeBytes,
            String mimeType,
            String localUri
    ) {
        return publishFileReceived(sender, peerName, fileName, sizeBytes, mimeType, localUri, "");
    }

    public ChatEvent publishFileReceived(
            String sender,
            String peerName,
            String fileName,
            long sizeBytes,
            String mimeType,
            String localUri,
            String uploadId
    ) {
        return publish(ChatEvent.Type.FILE_RECEIVED, sender, peerName, "", fileName, sizeBytes, mimeType, "", localUri, uploadId);
    }

    public ChatEvent publishTransferCancelled(
            String sender,
            String peerName,
            String fileName,
            String downloadPath,
            String transferId
    ) {
        return publish(
                ChatEvent.Type.TRANSFER_CANCELLED,
                sender,
                peerName,
                "",
                fileName,
                0L,
                "",
                downloadPath,
                "",
                transferId
        );
    }

    public ChatEvent publishSessionClosed(String sender, String peerName) {
        return publish(ChatEvent.Type.SESSION_CLOSED, sender, peerName, "", "", 0L, "", "", "", "");
    }

    public EventsBatch getEventsSince(long sinceSeq, long waitTimeoutMs) throws InterruptedException {
        List<ChatEvent> result;
        long latestSeq;

        synchronized (lock) {
            long deadline = waitTimeoutMs > 0L ? System.currentTimeMillis() + waitTimeoutMs : 0L;
            while (!closed && !hasEventsAfterLocked(sinceSeq)) {
                if (waitTimeoutMs <= 0L) {
                    break;
                }
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0L) {
                    break;
                }
                lock.wait(remaining);
            }

            result = collectAfterLocked(sinceSeq);
            latestSeq = nextSeq - 1L;
        }

        return new EventsBatch(latestSeq, result);
    }

    public long getLatestSeq() {
        synchronized (lock) {
            return nextSeq - 1L;
        }
    }

    private ChatEvent publish(
            ChatEvent.Type type,
            String sender,
            String peerName,
            String text,
            String fileName,
            long sizeBytes,
            String mimeType,
            String downloadPath,
            String localUri,
            String uploadId
    ) {
        ChatEvent event;
        synchronized (lock) {
            event = new ChatEvent(
                    nextSeq++,
                    type,
                    sender,
                    peerName,
                    text,
                    fileName,
                    sizeBytes,
                    mimeType,
                    downloadPath,
                    localUri,
                    uploadId,
                    System.currentTimeMillis()
            );
            events.add(event);
            while (events.size() > MAX_BUFFERED_EVENTS) {
                events.remove(0);
            }
            lock.notifyAll();
        }

        for (EventListener listener : listeners) {
            listener.onChatEvent(event);
        }
        return event;
    }

    private boolean hasEventsAfterLocked(long sinceSeq) {
        return (nextSeq - 1L) > sinceSeq;
    }

    private List<ChatEvent> collectAfterLocked(long sinceSeq) {
        List<ChatEvent> result = new ArrayList<>();
        for (ChatEvent event : events) {
            if (event.seq > sinceSeq) {
                result.add(event);
            }
        }
        return result;
    }
}
