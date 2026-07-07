package dev.saseq.services.support;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;

public class DiscordApiException extends RuntimeException {
    private final int statusCode;
    private final Integer discordCode;
    private final String discordMessage;
    private final JsonNode errors;
    private final String responseBody;
    private final String rateLimitBucket;
    private final String rateLimitScope;
    private final boolean globalRateLimit;
    private final Duration retryAfter;

    public DiscordApiException(int statusCode, Integer discordCode, String discordMessage, JsonNode errors, String responseBody) {
        this(statusCode, discordCode, discordMessage, errors, responseBody, null, null, false, null);
    }

    public DiscordApiException(int statusCode,
                               Integer discordCode,
                               String discordMessage,
                               JsonNode errors,
                               String responseBody,
                               String rateLimitBucket,
                               String rateLimitScope,
                               boolean globalRateLimit,
                               Duration retryAfter) {
        super(buildMessage(statusCode, discordCode, discordMessage, responseBody, rateLimitScope, globalRateLimit, retryAfter));
        this.statusCode = statusCode;
        this.discordCode = discordCode;
        this.discordMessage = discordMessage;
        this.errors = errors;
        this.responseBody = responseBody == null ? "" : responseBody;
        this.rateLimitBucket = rateLimitBucket;
        this.rateLimitScope = rateLimitScope;
        this.globalRateLimit = globalRateLimit;
        this.retryAfter = retryAfter;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public Integer getDiscordCode() {
        return discordCode;
    }

    public String getDiscordMessage() {
        return discordMessage;
    }

    public JsonNode getErrors() {
        return errors;
    }

    public String getResponseBody() {
        return responseBody;
    }

    public String getRateLimitBucket() {
        return rateLimitBucket;
    }

    public String getRateLimitScope() {
        return rateLimitScope;
    }

    public boolean isGlobalRateLimit() {
        return globalRateLimit;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }

    private static String buildMessage(int statusCode,
                                       Integer discordCode,
                                       String discordMessage,
                                       String responseBody,
                                       String rateLimitScope,
                                       boolean globalRateLimit,
                                       Duration retryAfter) {
        String message = discordMessage;
        if (message == null || message.isBlank()) {
            message = responseBody == null || responseBody.isBlank() ? "Discord API request failed" : responseBody;
        }
        if (message.length() > 500) {
            message = message.substring(0, 500) + "...";
        }
        String baseMessage;
        if (discordCode != null) {
            baseMessage = "Discord API request failed (status " + statusCode + ", code " + discordCode + "): " + message;
        } else {
            baseMessage = "Discord API request failed (status " + statusCode + "): " + message;
        }
        if (statusCode == 429) {
            return baseMessage + " (rateLimitScope=" + valueOrUnknown(rateLimitScope)
                    + ", global=" + globalRateLimit
                    + ", retryAfter=" + valueOrUnknown(retryAfter) + ")";
        }
        return baseMessage;
    }

    private static String valueOrUnknown(Object value) {
        return value == null ? "unknown" : value.toString();
    }
}
