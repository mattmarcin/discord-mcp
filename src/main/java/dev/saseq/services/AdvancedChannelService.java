package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdvancedChannelService {
    private static final int GUILD_MEDIA_TYPE = 16;

    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;
    private final ObjectMapper objectMapper;

    public AdvancedChannelService(DiscordApiClient discordApiClient, GuildResolver guildResolver, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "set_voice_channel_status", description = "Set or clear a Discord voice channel status")
    public String setVoiceChannelStatus(
            @ToolParam(description = "Discord voice channel ID") String channelId,
            @ToolParam(description = "Voice channel status, up to 500 characters, or blank to clear", required = false) String status,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", parseNullableStatus(status));
        return discordApiClient.request("PUT", "/channels/" + channelId.trim() + "/voice-status", Map.of(), payload, reason).body();
    }

    @Tool(name = "follow_announcement_channel", description = "Follow an announcement channel into a target channel")
    public String followAnnouncementChannel(
            @ToolParam(description = "Announcement channel ID") String channelId,
            @ToolParam(description = "Target channel ID that receives followed messages") String webhookChannelId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        require(webhookChannelId, "webhookChannelId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("webhook_channel_id", webhookChannelId.trim());
        return discordApiClient.request("POST", "/channels/" + channelId.trim() + "/followers", Map.of(), payload, reason).body();
    }

    @Tool(name = "trigger_typing", description = "Trigger Discord's typing indicator in a channel")
    public String triggerTyping(@ToolParam(description = "Discord channel ID") String channelId) {
        require(channelId, "channelId");
        discordApiClient.request("POST", "/channels/" + channelId.trim() + "/typing", Map.of(), null, null);
        return "Triggered typing indicator in channel " + channelId.trim() + ".";
    }

    @Tool(name = "bulk_update_channel_positions", description = "Bulk update guild channel positions, lock permissions, and parent category changes")
    public String bulkUpdateChannelPositions(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "JSON array of channel position objects with id, optional position, lock_permissions, and parent_id") String positionsJson,
            @ToolParam(description = "Reason note for callers; Discord does not document audit-log support for this route", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        List<Map<String, Object>> payload = parseChannelPositions(positionsJson);
        DiscordApiResponse response = discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/channels", Map.of(), payload, null);
        return response.body();
    }

    @Tool(name = "create_media_channel", description = "Create a Discord media channel")
    public String createMediaChannel(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Channel name") String name,
            @ToolParam(description = "Parent category ID, or blank for no parent", required = false) String parentId,
            @ToolParam(description = "Channel position", required = false) String position,
            @ToolParam(description = "Channel topic", required = false) String topic,
            @ToolParam(description = "Whether the channel is NSFW", required = false) String nsfw,
            @ToolParam(description = "Channel slowmode in seconds", required = false) String rateLimitPerUser,
            @ToolParam(description = "Default thread auto archive duration in minutes", required = false) String defaultAutoArchiveDuration,
            @ToolParam(description = "Default thread slowmode in seconds", required = false) String defaultThreadRateLimitPerUser,
            @ToolParam(description = "Default sort order integer", required = false) String defaultSortOrder,
            @ToolParam(description = "Default forum layout integer", required = false) String defaultForumLayout,
            @ToolParam(description = "Available tags JSON array", required = false) String availableTagsJson,
            @ToolParam(description = "Default reaction emoji JSON object", required = false) String defaultReactionEmojiJson,
            @ToolParam(description = "Permission overwrites JSON array", required = false) String permissionOverwritesJson,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = buildMediaChannelPayload(
                name,
                parentId,
                position,
                topic,
                nsfw,
                rateLimitPerUser,
                defaultAutoArchiveDuration,
                defaultThreadRateLimitPerUser,
                defaultSortOrder,
                defaultForumLayout,
                availableTagsJson,
                defaultReactionEmojiJson,
                permissionOverwritesJson,
                true);
        return discordApiClient.request("POST", "/guilds/" + resolvedGuildId + "/channels", Map.of(), payload, reason).body();
    }

    @Tool(name = "edit_media_channel", description = "Edit Discord media channel fields that overlap forum channel behavior")
    public String editMediaChannel(
            @ToolParam(description = "Media channel ID") String channelId,
            @ToolParam(description = "Channel name", required = false) String name,
            @ToolParam(description = "Parent category ID, or blank to clear", required = false) String parentId,
            @ToolParam(description = "Channel position", required = false) String position,
            @ToolParam(description = "Channel topic", required = false) String topic,
            @ToolParam(description = "Whether the channel is NSFW", required = false) String nsfw,
            @ToolParam(description = "Channel slowmode in seconds", required = false) String rateLimitPerUser,
            @ToolParam(description = "Default thread auto archive duration in minutes", required = false) String defaultAutoArchiveDuration,
            @ToolParam(description = "Default thread slowmode in seconds", required = false) String defaultThreadRateLimitPerUser,
            @ToolParam(description = "Default sort order integer", required = false) String defaultSortOrder,
            @ToolParam(description = "Default forum layout integer", required = false) String defaultForumLayout,
            @ToolParam(description = "Available tags JSON array", required = false) String availableTagsJson,
            @ToolParam(description = "Default reaction emoji JSON object", required = false) String defaultReactionEmojiJson,
            @ToolParam(description = "Permission overwrites JSON array", required = false) String permissionOverwritesJson,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        Map<String, Object> payload = buildMediaChannelPayload(
                name,
                parentId,
                position,
                topic,
                nsfw,
                rateLimitPerUser,
                defaultAutoArchiveDuration,
                defaultThreadRateLimitPerUser,
                defaultSortOrder,
                defaultForumLayout,
                availableTagsJson,
                defaultReactionEmojiJson,
                permissionOverwritesJson,
                false);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one media channel field must be provided");
        }
        return discordApiClient.request("PATCH", "/channels/" + channelId.trim(), Map.of(), payload, reason).body();
    }

    private String parseNullableStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String trimmed = status.trim();
        if (trimmed.length() > 500) {
            throw new IllegalArgumentException("status must be 500 characters or fewer");
        }
        return trimmed;
    }

    private List<Map<String, Object>> parseChannelPositions(String positionsJson) {
        JsonNode node = parseJson(positionsJson, "positionsJson");
        if (!node.isArray()) {
            throw new IllegalArgumentException("positionsJson must be a JSON array");
        }
        if (node.isEmpty()) {
            throw new IllegalArgumentException("positionsJson must contain at least one channel position");
        }

        List<Map<String, Object>> positions = new ArrayList<>();
        for (JsonNode item : node) {
            if (!item.isObject()) {
                throw new IllegalArgumentException("Each channel position must be a JSON object");
            }
            JsonNode id = item.get("id");
            if (id == null || id.asText().isBlank()) {
                throw new IllegalArgumentException("Each channel position requires id");
            }
            Map<String, Object> position = new LinkedHashMap<>();
            position.put("id", requireSnowflake(id.asText(), "id"));
            if (item.has("position") && !item.get("position").isNull()) {
                JsonNode positionNode = item.get("position");
                if (!positionNode.isIntegralNumber() || !positionNode.canConvertToInt()) {
                    throw new IllegalArgumentException("position must be an integer");
                }
                position.put("position", positionNode.intValue());
            }
            if (item.has("lock_permissions") && !item.get("lock_permissions").isNull()) {
                JsonNode lockPermissions = item.get("lock_permissions");
                if (!lockPermissions.isBoolean()) {
                    throw new IllegalArgumentException("lock_permissions must be true or false");
                }
                position.put("lock_permissions", lockPermissions.booleanValue());
            }
            if (item.has("parent_id")) {
                JsonNode parentId = item.get("parent_id");
                position.put("parent_id", parentId == null || parentId.isNull() || parentId.asText().isBlank() ? null : requireSnowflake(parentId.asText(), "parent_id"));
            }
            positions.add(position);
        }
        return positions;
    }

    private String requireSnowflake(String value, String name) {
        require(value, name);
        String trimmed = value.trim();
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must be a Discord snowflake");
        }
        return trimmed;
    }

    private Map<String, Object> buildMediaChannelPayload(String name,
                                                         String parentId,
                                                         String position,
                                                         String topic,
                                                         String nsfw,
                                                         String rateLimitPerUser,
                                                         String defaultAutoArchiveDuration,
                                                         String defaultThreadRateLimitPerUser,
                                                         String defaultSortOrder,
                                                         String defaultForumLayout,
                                                         String availableTagsJson,
                                                         String defaultReactionEmojiJson,
                                                         String permissionOverwritesJson,
                                                         boolean create) {
        if (create) {
            require(name, "name");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        if (create) {
            payload.put("type", GUILD_MEDIA_TYPE);
        }
        putString(payload, "name", name);
        putNullableString(payload, "parent_id", parentId);
        putInteger(payload, "position", position, "position");
        putString(payload, "topic", topic);
        putBoolean(payload, "nsfw", nsfw);
        putInteger(payload, "rate_limit_per_user", rateLimitPerUser, "rateLimitPerUser");
        putInteger(payload, "default_auto_archive_duration", defaultAutoArchiveDuration, "defaultAutoArchiveDuration");
        putInteger(payload, "default_thread_rate_limit_per_user", defaultThreadRateLimitPerUser, "defaultThreadRateLimitPerUser");
        putInteger(payload, "default_sort_order", defaultSortOrder, "defaultSortOrder");
        putInteger(payload, "default_forum_layout", defaultForumLayout, "defaultForumLayout");
        putJson(payload, "available_tags", availableTagsJson, "availableTagsJson", true);
        putJson(payload, "default_reaction_emoji", defaultReactionEmojiJson, "defaultReactionEmojiJson", false);
        putJson(payload, "permission_overwrites", permissionOverwritesJson, "permissionOverwritesJson", true);
        return payload;
    }

    private void putString(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, value.trim());
        }
    }

    private void putNullableString(Map<String, Object> payload, String key, String value) {
        if (value != null) {
            payload.put(key, value.isBlank() ? null : value.trim());
        }
    }

    private void putInteger(Map<String, Object> payload, String key, String value, String fieldName) {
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

    private void putJson(Map<String, Object> payload, String key, String json, String fieldName, boolean requireArray) {
        if (json == null || json.isBlank()) {
            return;
        }
        JsonNode node = parseJson(json, fieldName);
        if (requireArray && !node.isArray()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON array");
        }
        if (!requireArray && !node.isObject() && !node.isNull()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON object");
        }
        payload.put(key, node);
    }

    private JsonNode parseJson(String json, String fieldName) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
    }

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
