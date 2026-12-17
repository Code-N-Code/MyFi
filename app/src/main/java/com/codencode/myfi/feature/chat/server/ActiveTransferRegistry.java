package com.codencode.myfi.feature.chat.server;

import java.io.Closeable;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks in-flight HTTP file transfers so either side can abort active streams cleanly.
 */
public final class ActiveTransferRegistry {

    private final Map<String, Closeable> activeStreams = new ConcurrentHashMap<>();
    private final Set<String> cancelledIds = Collections.synchronizedSet(new HashSet<>());

    public boolean register(String transferId, Closeable abortHook) {
        if (transferId == null || transferId.isEmpty()) {
            return true;
        }
        if (cancelledIds.contains(transferId)) {
            return false;
        }
        if (abortHook != null) {
            activeStreams.put(transferId, abortHook);
        }
        return !cancelledIds.contains(transferId);
    }

    public void unregister(String transferId) {
        if (transferId != null && !transferId.isEmpty()) {
            activeStreams.remove(transferId);
        }
    }

    public void cancel(String transferId) {
        if (transferId == null || transferId.isEmpty()) {
            return;
        }
        cancelledIds.add(transferId);
        Closeable hook = activeStreams.remove(transferId);
        if (hook != null) {
            try {
                hook.close();
            } catch (IOException ignored) {
            }
        }
    }

    public boolean isCancelled(String transferId) {
        return transferId != null && !transferId.isEmpty() && cancelledIds.contains(transferId);
    }

    public void clear() {
        for (Closeable hook : activeStreams.values()) {
            try {
                hook.close();
            } catch (IOException ignored) {
            }
        }
        activeStreams.clear();
        cancelledIds.clear();
    }
}
