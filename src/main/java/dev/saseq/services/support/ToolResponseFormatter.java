package dev.saseq.services.support;

import org.springframework.stereotype.Component;

@Component
public class ToolResponseFormatter {
    public String formatDiscordError(Throwable error) {
        if (error instanceof DiscordApiException discordError) {
            String discordMessage = discordError.getDiscordMessage();
            String base = discordMessage != null && !discordMessage.isBlank()
                    ? "Discord API error " + discordError.getStatusCode() + ": " + discordMessage
                    : "Discord API error " + discordError.getStatusCode() + ": " + discordError.getMessage();
            if (discordError.getStatusCode() == 429) {
                return base + " (rate limit scope " + valueOrUnknown(discordError.getRateLimitScope())
                        + ", global " + discordError.isGlobalRateLimit()
                        + ", retry after " + valueOrUnknown(discordError.getRetryAfter()) + ")";
            }
            return base;
        }
        if (error instanceof IllegalArgumentException) {
            return error.getMessage();
        }
        String message = error.getMessage();
        if (message == null || message.isBlank()) {
            message = error.getClass().getSimpleName();
        }
        return "Unexpected error: " + message;
    }

    private String valueOrUnknown(Object value) {
        return value == null ? "unknown" : value.toString();
    }
}
