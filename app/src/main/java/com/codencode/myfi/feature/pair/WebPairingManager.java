package com.codencode.myfi.feature.pair;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks browser pairing requests (PENDING / APPROVED / DECLINED) and issued session tokens.
 */
public final class WebPairingManager {

    public static final String SESSION_COOKIE_NAME = "myfi_session";

    public enum Status {
        PENDING,
        APPROVED,
        DECLINED
    }

    public interface PairingRequestListener {
        void onPairingRequest(String requestId, String clientName);
    }

    public static final class PairingRequest {
        public final String requestId;
        public final String clientName;
        public final long createdAtMs;
        private volatile Status status;
        private volatile String sessionToken;

        PairingRequest(String requestId, String clientName, long createdAtMs) {
            this.requestId = requestId;
            this.clientName = clientName;
            this.createdAtMs = createdAtMs;
            this.status = Status.PENDING;
        }

        public Status getStatus() {
            return status;
        }

        public String getSessionToken() {
            return sessionToken;
        }
    }

    public static final class SessionInfo {
        public final String token;
        public final String clientName;
        public final long approvedAtMs;

        SessionInfo(String token, String clientName, long approvedAtMs) {
            this.token = token;
            this.clientName = clientName;
            this.approvedAtMs = approvedAtMs;
        }
    }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, PairingRequest> requests = new ConcurrentHashMap<>();
    private final Map<String, SessionInfo> sessions = new ConcurrentHashMap<>();
    private volatile PairingRequestListener requestListener;

    public void setRequestListener(PairingRequestListener listener) {
        this.requestListener = listener;
    }

    public PairingRequest createRequest(String rawClientName) {
        String clientName = normalizeClientName(rawClientName);
        String requestId = UUID.randomUUID().toString();
        PairingRequest request = new PairingRequest(requestId, clientName, System.currentTimeMillis());
        requests.put(requestId, request);

        PairingRequestListener listener = requestListener;
        if (listener != null) {
            listener.onPairingRequest(requestId, clientName);
        }
        return request;
    }

    public PairingRequest getRequest(String requestId) {
        if (requestId == null || requestId.trim().isEmpty()) {
            return null;
        }
        return requests.get(requestId.trim());
    }

    public PairingRequest approveRequest(String requestId) {
        PairingRequest request = getRequest(requestId);
        if (request == null) {
            return null;
        }
        synchronized (request) {
            if (request.status == Status.PENDING) {
                String token = generateToken();
                request.sessionToken = token;
                request.status = Status.APPROVED;
                sessions.put(token, new SessionInfo(token, request.clientName, System.currentTimeMillis()));
            }
        }
        return request;
    }

    public PairingRequest declineRequest(String requestId) {
        PairingRequest request = getRequest(requestId);
        if (request == null) {
            return null;
        }
        synchronized (request) {
            if (request.status == Status.PENDING) {
                request.status = Status.DECLINED;
            }
        }
        return request;
    }

    public SessionInfo getSessionFromCookieHeader(String cookieHeader) {
        String token = extractCookie(cookieHeader, SESSION_COOKIE_NAME);
        if (token == null || token.isEmpty()) {
            return null;
        }
        return sessions.get(token);
    }

    public void clear() {
        requests.clear();
        sessions.clear();
    }

    private String generateToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String extractCookie(String cookieHeader, String name) {
        if (cookieHeader == null || cookieHeader.isEmpty() || name == null || name.isEmpty()) {
            return null;
        }
        String[] parts = cookieHeader.split(";");
        for (String part : parts) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = part.substring(0, eq).trim();
            if (name.equals(key)) {
                return part.substring(eq + 1).trim();
            }
        }
        return null;
    }

    private static String normalizeClientName(String raw) {
        if (raw == null) {
            return "Browser";
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "Browser";
        }
        return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
    }
}
