package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class StageInstanceService {
    private final DiscordApiClient discordApiClient;

    public StageInstanceService(DiscordApiClient discordApiClient) {
        this.discordApiClient = discordApiClient;
    }

    @Tool(name = "create_stage_instance", description = "Create a Discord Stage instance")
    public String createStageInstance(
            @ToolParam(description = "Stage channel ID") String channelId,
            @ToolParam(description = "Stage topic, 1-120 characters") String topic,
            @ToolParam(description = "Privacy level: 1 public deprecated, 2 guild only", required = false) String privacyLevel,
            @ToolParam(description = "Whether to send a start notification", required = false) String sendStartNotification,
            @ToolParam(description = "Associated guild scheduled event ID", required = false) String guildScheduledEventId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        validateTopic(topic);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel_id", resolvedChannelId);
        payload.put("topic", topic.trim());
        putPrivacyLevel(payload, privacyLevel);
        putBoolean(payload, "send_start_notification", sendStartNotification);
        putSnowflake(payload, "guild_scheduled_event_id", guildScheduledEventId);
        return discordApiClient.request("POST", "/stage-instances", Map.of(), payload, reason).body();
    }

    @Tool(name = "get_stage_instance", description = "Get a Stage instance by channel ID")
    public String getStageInstance(@ToolParam(description = "Stage channel ID") String channelId) {
        require(channelId, "channelId");
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        return discordApiClient.request("GET", "/stage-instances/" + resolvedChannelId, Map.of(), null, null).body();
    }

    @Tool(name = "edit_stage_instance", description = "Edit a Stage instance privacy level")
    public String editStageInstance(
            @ToolParam(description = "Stage channel ID") String channelId,
            @ToolParam(description = "Privacy level: 1 public deprecated, 2 guild only") String privacyLevel,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putPrivacyLevel(payload, privacyLevel);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("privacyLevel cannot be null");
        }
        return discordApiClient.request("PATCH", "/stage-instances/" + resolvedChannelId, Map.of(), payload, reason).body();
    }

    @Tool(name = "delete_stage_instance", description = "Delete a Stage instance")
    public String deleteStageInstance(
            @ToolParam(description = "Stage channel ID") String channelId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        discordApiClient.request("DELETE", "/stage-instances/" + resolvedChannelId, Map.of(), null, reason);
        return "Deleted stage instance for channel " + resolvedChannelId + ".";
    }

    private void validateTopic(String topic) {
        require(topic, "topic");
        int length = topic.trim().length();
        if (length < 1 || length > 120) {
            throw new IllegalArgumentException("topic must be between 1 and 120 characters");
        }
    }

    private void putPrivacyLevel(Map<String, Object> payload, String privacyLevel) {
        if (privacyLevel == null || privacyLevel.isBlank()) {
            return;
        }
        int parsed = Integer.parseInt(privacyLevel.trim());
        if (parsed != 1 && parsed != 2) {
            throw new IllegalArgumentException("privacyLevel must be 1 or 2");
        }
        payload.put("privacy_level", parsed);
    }

    private void putBoolean(Map<String, Object> payload, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (value.trim().equalsIgnoreCase("true")) {
            payload.put(key, true);
            return;
        }
        if (value.trim().equalsIgnoreCase("false")) {
            payload.put(key, false);
            return;
        }
        throw new IllegalArgumentException(key + " must be true or false");
    }

    private void putSnowflake(Map<String, Object> payload, String key, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (!value.trim().matches("\\d+")) {
            throw new IllegalArgumentException(key + " must be a Discord snowflake");
        }
        payload.put(key, requireSnowflake(value, key));
    }

    private String requireSnowflake(String value, String name) {
        require(value, name);
        String trimmed = value.trim();
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must be a Discord snowflake");
        }
        return trimmed;
    }
    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
