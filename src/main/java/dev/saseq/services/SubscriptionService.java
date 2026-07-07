package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class SubscriptionService {
    private final DiscordApiClient discordApiClient;

    public SubscriptionService(DiscordApiClient discordApiClient) {
        this.discordApiClient = discordApiClient;
    }

    @Tool(name = "list_subscriptions", description = "List subscriptions for a Discord SKU")
    public String listSubscriptions(
            @ToolParam(description = "Discord SKU ID") String skuId,
            @ToolParam(description = "Return subscriptions before this subscription ID", required = false) String before,
            @ToolParam(description = "Return subscriptions after this subscription ID", required = false) String after,
            @ToolParam(description = "Result limit from 1 to 100", required = false) String limit,
            @ToolParam(description = "Discord user ID filter required for bot-token queries") String userId) {
        String resolvedSkuId = requireSnowflake(skuId, "skuId");
        Map<String, String> query = new LinkedHashMap<>();
        putSnowflake(query, "before", before, "before");
        putSnowflake(query, "after", after, "after");
        putLimit(query, limit);
        query.put("user_id", requireSnowflake(userId, "userId"));
        return discordApiClient.request("GET", "/skus/" + resolvedSkuId + "/subscriptions", query, null, null).body();
    }

    @Tool(name = "get_subscription", description = "Get a subscription for a Discord SKU")
    public String getSubscription(
            @ToolParam(description = "Discord SKU ID") String skuId,
            @ToolParam(description = "Discord subscription ID") String subscriptionId) {
        String resolvedSkuId = requireSnowflake(skuId, "skuId");
        String resolvedSubscriptionId = requireSnowflake(subscriptionId, "subscriptionId");
        return discordApiClient.request("GET", "/skus/" + resolvedSkuId + "/subscriptions/" + resolvedSubscriptionId, Map.of(), null, null).body();
    }

    private void putSnowflake(Map<String, String> query, String key, String value, String name) {
        if (value != null && !value.isBlank()) {
            query.put(key, requireSnowflake(value, name));
        }
    }

    private void putLimit(Map<String, String> query, String limit) {
        if (limit == null || limit.isBlank()) {
            return;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(limit.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("limit must be an integer");
        }
        if (parsed < 1 || parsed > 100) {
            throw new IllegalArgumentException("limit must be between 1 and 100");
        }
        query.put("limit", Integer.toString(parsed));
    }

    private String requireSnowflake(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
        String trimmed = value.trim();
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must be a Discord snowflake");
        }
        return trimmed;
    }
}