package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AutoModerationService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;
    private final ObjectMapper objectMapper;

    public AutoModerationService(DiscordApiClient discordApiClient, GuildResolver guildResolver, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "list_auto_moderation_rules", description = "List Auto Moderation rules in a guild")
    public String listAutoModerationRules(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/auto-moderation/rules", Map.of(), null, null).body();
    }

    @Tool(name = "get_auto_moderation_rule", description = "Get a single Auto Moderation rule")
    public String getAutoModerationRule(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Auto Moderation rule ID") String ruleId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        require(ruleId, "ruleId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/auto-moderation/rules/" + ruleId.trim(), Map.of(), null, null).body();
    }

    @Tool(name = "create_auto_moderation_rule", description = "Create an Auto Moderation rule")
    public String createAutoModerationRule(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Rule name") String name,
            @ToolParam(description = "Event type integer") String eventType,
            @ToolParam(description = "Trigger type integer") String triggerType,
            @ToolParam(description = "Trigger metadata JSON object", required = false) String triggerMetadataJson,
            @ToolParam(description = "Actions JSON array") String actionsJson,
            @ToolParam(description = "Whether the rule is enabled", required = false) String enabled,
            @ToolParam(description = "Comma-separated exempt role IDs", required = false) String exemptRoleIds,
            @ToolParam(description = "Comma-separated exempt channel IDs", required = false) String exemptChannelIds,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = buildRulePayload(name, eventType, triggerType, triggerMetadataJson, actionsJson, enabled, exemptRoleIds, exemptChannelIds, true);
        return discordApiClient.request("POST", "/guilds/" + resolvedGuildId + "/auto-moderation/rules", Map.of(), payload, reason).body();
    }

    @Tool(name = "edit_auto_moderation_rule", description = "Edit an Auto Moderation rule")
    public String editAutoModerationRule(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Auto Moderation rule ID") String ruleId,
            @ToolParam(description = "Rule name", required = false) String name,
            @ToolParam(description = "Event type integer", required = false) String eventType,
            @ToolParam(description = "Trigger metadata JSON object", required = false) String triggerMetadataJson,
            @ToolParam(description = "Actions JSON array", required = false) String actionsJson,
            @ToolParam(description = "Whether the rule is enabled", required = false) String enabled,
            @ToolParam(description = "Comma-separated exempt role IDs", required = false) String exemptRoleIds,
            @ToolParam(description = "Comma-separated exempt channel IDs", required = false) String exemptChannelIds,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        require(ruleId, "ruleId");
        Map<String, Object> payload = buildRulePayload(name, eventType, null, triggerMetadataJson, actionsJson, enabled, exemptRoleIds, exemptChannelIds, false);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one Auto Moderation field must be provided");
        }
        return discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/auto-moderation/rules/" + ruleId.trim(), Map.of(), payload, reason).body();
    }

    @Tool(name = "delete_auto_moderation_rule", description = "Delete an Auto Moderation rule")
    public String deleteAutoModerationRule(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Auto Moderation rule ID") String ruleId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        require(ruleId, "ruleId");
        discordApiClient.request("DELETE", "/guilds/" + resolvedGuildId + "/auto-moderation/rules/" + ruleId.trim(), Map.of(), null, reason);
        return "Deleted Auto Moderation rule " + ruleId.trim() + " from guild " + resolvedGuildId + ".";
    }

    private Map<String, Object> buildRulePayload(String name,
                                                 String eventType,
                                                 String triggerType,
                                                 String triggerMetadataJson,
                                                 String actionsJson,
                                                 String enabled,
                                                 String exemptRoleIds,
                                                 String exemptChannelIds,
                                                 boolean create) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putString(payload, "name", name);
        putInteger(payload, "event_type", eventType);
        if (create) {
            putInteger(payload, "trigger_type", triggerType);
        }
        if (triggerMetadataJson != null) {
            payload.put("trigger_metadata", parseJson(triggerMetadataJson, "triggerMetadataJson", false));
        }
        if (actionsJson != null) {
            payload.put("actions", parseJson(actionsJson, "actionsJson", true));
        }
        putBoolean(payload, "enabled", enabled);
        putList(payload, "exempt_roles", exemptRoleIds);
        putList(payload, "exempt_channels", exemptChannelIds);
        if (create) {
            require(name, "name");
            require(eventType, "eventType");
            require(triggerType, "triggerType");
            require(actionsJson, "actionsJson");
        }
        return payload;
    }

    private JsonNode parseJson(String json, String fieldName, boolean requireArray) {
        if (json.isBlank()) {
            return requireArray ? objectMapper.createArrayNode() : objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (requireArray && !node.isArray()) {
                throw new IllegalArgumentException(fieldName + " must be a JSON array");
            }
            if (!requireArray && !node.isObject()) {
                throw new IllegalArgumentException(fieldName + " must be a JSON object");
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
    }

    private void putString(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, value.trim());
        }
    }

    private void putInteger(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, Integer.parseInt(value.trim()));
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        String normalized = value.trim().toLowerCase();
        if (normalized.equals("true")) {
            payload.put(key, true);
            return;
        }
        if (normalized.equals("false")) {
            payload.put(key, false);
            return;
        }
        throw new IllegalArgumentException(key + " must be true or false");
    }

    private void putList(Map<String, Object> payload, String key, String value) {
        List<String> values = parseDelimited(value);
        if (!values.isEmpty()) {
            payload.put(key, values);
        }
    }

    private List<String> parseDelimited(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return List.of(value.split("[,\\r\\n]+"))
                .stream()
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
