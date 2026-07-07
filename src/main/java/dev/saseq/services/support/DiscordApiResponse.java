package dev.saseq.services.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record DiscordApiResponse(
        int statusCode,
        String body,
        JsonNode jsonBody,
        Map<String, List<String>> headers,
        String rateLimitBucket,
        String rateLimitScope,
        boolean globalRateLimit,
        Duration retryAfter) {

    public DiscordApiResponse {
        body = body == null ? "" : body;
        headers = headers == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
    }

    public boolean isSuccess() {
        return statusCode >= 200 && statusCode < 300;
    }

    public DiscordApiResponse withRateLimitMetadataFrom(DiscordApiResponse fallback) {
        if (fallback == null) {
            return this;
        }
        String mergedBucket = rateLimitBucket != null ? rateLimitBucket : fallback.rateLimitBucket();
        String mergedScope = rateLimitScope != null ? rateLimitScope : fallback.rateLimitScope();
        boolean mergedGlobal = globalRateLimit || fallback.globalRateLimit();
        Duration mergedRetryAfter = retryAfter != null ? retryAfter : fallback.retryAfter();
        if (same(rateLimitBucket, mergedBucket)
                && same(rateLimitScope, mergedScope)
                && globalRateLimit == mergedGlobal
                && same(retryAfter, mergedRetryAfter)) {
            return this;
        }
        return new DiscordApiResponse(statusCode, body, jsonBody, headers, mergedBucket, mergedScope, mergedGlobal, mergedRetryAfter);
    }

    private boolean same(Object left, Object right) {
        return left == null ? right == null : left.equals(right);
    }
}
