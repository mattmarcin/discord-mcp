package dev.saseq.services.support;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record DiscordApiRequest(
        String method,
        String path,
        Map<String, String> query,
        Object body,
        String auditLogReason) {

    public DiscordApiRequest {
        if (method == null || method.isBlank()) {
            throw new IllegalArgumentException("method cannot be blank");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("path cannot be blank");
        }
        method = method.toUpperCase();
        query = query == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(query));
    }
}
