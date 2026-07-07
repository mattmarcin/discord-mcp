package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class EntitlementService {
    private final DiscordApiClient discordApiClient;

    public EntitlementService(DiscordApiClient discordApiClient) {
        this.discordApiClient = discordApiClient;
    }

    @Tool(name = "list_entitlements", description = "List entitlements for a Discord application")
    public String listEntitlements(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Filter by Discord user ID", required = false) String userId,
            @ToolParam(description = "Comma-separated SKU IDs", required = false) String skuIds,
            @ToolParam(description = "Return entitlements before this entitlement ID", required = false) String before,
            @ToolParam(description = "Return entitlements after this entitlement ID", required = false) String after,
            @ToolParam(description = "Result limit from 1 to 100", required = false) String limit,
            @ToolParam(description = "Filter by Discord server ID", required = false) String guildId,
            @ToolParam(description = "Exclude ended entitlements", required = false) String excludeEnded,
            @ToolParam(description = "Exclude deleted entitlements", required = false) String excludeDeleted) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        Map<String, String> query = new LinkedHashMap<>();
        putSnowflake(query, "user_id", userId, "userId");
        putSnowflakeList(query, "sku_ids", skuIds, "skuIds");
        putSnowflake(query, "before", before, "before");
        putSnowflake(query, "after", after, "after");
        putLimit(query, limit);
        putSnowflake(query, "guild_id", guildId, "guildId");
        putBoolean(query, "exclude_ended", excludeEnded, "excludeEnded");
        putBoolean(query, "exclude_deleted", excludeDeleted, "excludeDeleted");
        return discordApiClient.request("GET", "/applications/" + resolvedApplicationId + "/entitlements", query, null, null).body();
    }

    @Tool(name = "get_entitlement", description = "Get a Discord application entitlement")
    public String getEntitlement(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord entitlement ID") String entitlementId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        String resolvedEntitlementId = requireSnowflake(entitlementId, "entitlementId");
        return discordApiClient.request("GET", "/applications/" + resolvedApplicationId + "/entitlements/" + resolvedEntitlementId, Map.of(), null, null).body();
    }

    @Tool(name = "consume_entitlement", description = "Consume a Discord application entitlement")
    public String consumeEntitlement(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord entitlement ID") String entitlementId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        String resolvedEntitlementId = requireSnowflake(entitlementId, "entitlementId");
        discordApiClient.request("POST", "/applications/" + resolvedApplicationId + "/entitlements/" + resolvedEntitlementId + "/consume", Map.of(), null, null);
        return "Consumed entitlement " + resolvedEntitlementId + ".";
    }

    @Tool(name = "create_test_entitlement", description = "Create a test entitlement for a Discord application")
    public String createTestEntitlement(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord SKU ID") String skuId,
            @ToolParam(description = "Owner user or guild ID") String ownerId,
            @ToolParam(description = "Owner type integer") String ownerType) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sku_id", requireSnowflake(skuId, "skuId"));
        payload.put("owner_id", requireSnowflake(ownerId, "ownerId"));
        payload.put("owner_type", parseInteger(ownerType, "ownerType"));
        return discordApiClient.request("POST", "/applications/" + resolvedApplicationId + "/entitlements", Map.of(), payload, null).body();
    }

    @Tool(name = "delete_test_entitlement", description = "Delete a test entitlement for a Discord application")
    public String deleteTestEntitlement(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord entitlement ID") String entitlementId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        String resolvedEntitlementId = requireSnowflake(entitlementId, "entitlementId");
        discordApiClient.request("DELETE", "/applications/" + resolvedApplicationId + "/entitlements/" + resolvedEntitlementId, Map.of(), null, null);
        return "Deleted test entitlement " + resolvedEntitlementId + ".";
    }

    private void putSnowflake(Map<String, String> query, String key, String value, String name) {
        if (value != null && !value.isBlank()) {
            query.put(key, requireSnowflake(value, name));
        }
    }

    private void putSnowflakeList(Map<String, String> query, String key, String values, String name) {
        if (values == null || values.isBlank()) {
            return;
        }
        StringBuilder joined = new StringBuilder();
        for (String part : values.split("[,\\r\\n]+")) {
            if (part.isBlank()) {
                continue;
            }
            if (!joined.isEmpty()) {
                joined.append(',');
            }
            joined.append(requireSnowflake(part, name));
        }
        if (!joined.isEmpty()) {
            query.put(key, joined.toString());
        }
    }

    private void putLimit(Map<String, String> query, String limit) {
        if (limit == null || limit.isBlank()) {
            return;
        }
        int parsed = parseInteger(limit, "limit");
        if (parsed < 1 || parsed > 100) {
            throw new IllegalArgumentException("limit must be between 1 and 100");
        }
        query.put("limit", Integer.toString(parsed));
    }

    private void putBoolean(Map<String, String> query, String key, String value, String name) {
        if (value == null || value.isBlank()) {
            return;
        }
        String normalized = value.trim().toLowerCase();
        if (!normalized.equals("true") && !normalized.equals("false")) {
            throw new IllegalArgumentException(name + " must be true or false");
        }
        query.put(key, normalized);
    }

    private int parseInteger(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be an integer");
        }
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