package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class VoiceStateService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public VoiceStateService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "list_voice_regions", description = "List Discord voice regions")
    public String listVoiceRegions() {
        return discordApiClient.request("GET", "/voice/regions", Map.of(), null, null).body();
    }

    @Tool(name = "get_current_user_voice_state", description = "Get the current bot user's voice state in a guild")
    public String getCurrentUserVoiceState(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/voice-states/@me", Map.of(), null, null).body();
    }

    @Tool(name = "get_user_voice_state", description = "Get a user's voice state in a guild")
    public String getUserVoiceState(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord user ID") String userId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedUserId = requireSnowflake(userId, "userId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/voice-states/" + resolvedUserId, Map.of(), null, null).body();
    }

    @Tool(name = "modify_current_user_voice_state", description = "Modify the current bot user's voice state")
    public String modifyCurrentUserVoiceState(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Stage channel ID the current user has already joined", required = false) String channelId,
            @ToolParam(description = "Whether to suppress the current user", required = false) String suppress,
            @ToolParam(description = "Request to speak timestamp, or blank to clear", required = false) String requestToSpeakTimestamp) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putOptionalSnowflake(payload, "channel_id", channelId, "channelId");
        putBoolean(payload, "suppress", suppress, "suppress");
        putNullableString(payload, "request_to_speak_timestamp", requestToSpeakTimestamp);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one voice state field must be provided");
        }
        return discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/voice-states/@me", Map.of(), payload, null).body();
    }

    @Tool(name = "modify_user_voice_state", description = "Modify a user's voice state in a guild")
    public String modifyUserVoiceState(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord user ID") String userId,
            @ToolParam(description = "Stage channel ID where the user is already connected") String channelId,
            @ToolParam(description = "Whether to suppress the user", required = false) String suppress) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedUserId = requireSnowflake(userId, "userId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel_id", requireSnowflake(channelId, "channelId"));
        putBoolean(payload, "suppress", suppress, "suppress");
        return discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/voice-states/" + resolvedUserId, Map.of(), payload, null).body();
    }

    private void putOptionalSnowflake(Map<String, Object> payload, String key, String value, String name) {
        if (value != null && !value.isBlank()) {
            payload.put(key, requireSnowflake(value, name));
        }
    }

    private void putNullableString(Map<String, Object> payload, String key, String value) {
        if (value != null) {
            payload.put(key, value.isBlank() ? null : value.trim());
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value, String name) {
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
        throw new IllegalArgumentException(name + " must be true or false");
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