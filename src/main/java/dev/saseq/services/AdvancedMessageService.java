package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AdvancedMessageService {
    private static final long DISCORD_EPOCH_MILLIS = 1420070400000L;
    private static final Duration BULK_DELETE_MAX_AGE = Duration.ofDays(14);

    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    public AdvancedMessageService(DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "send_rich_message", description = "Send a Discord message with embeds, components, attachments metadata, allowed mentions, or a poll")
    public String sendRichMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Message content", required = false) String content,
            @ToolParam(description = "Embeds JSON array", required = false) String embedsJson,
            @ToolParam(description = "Allowed mentions JSON object", required = false) String allowedMentionsJson,
            @ToolParam(description = "Components JSON array", required = false) String componentsJson,
            @ToolParam(description = "Attachments JSON array", required = false) String attachmentsJson,
            @ToolParam(description = "Poll JSON object", required = false) String pollJson,
            @ToolParam(description = "Comma-separated sticker IDs", required = false) String stickerIds,
            @ToolParam(description = "Whether this is a TTS message", required = false) String tts,
            @ToolParam(description = "Message flags integer", required = false) String flags,
            @ToolParam(description = "Message reference JSON object", required = false) String messageReferenceJson,
            @ToolParam(description = "Nonce string", required = false) String nonce,
            @ToolParam(description = "Whether Discord should enforce nonce uniqueness", required = false) String enforceNonce) {
        require(channelId, "channelId");
        Map<String, Object> payload = buildRichMessagePayload(
                content,
                embedsJson,
                allowedMentionsJson,
                componentsJson,
                attachmentsJson,
                pollJson,
                stickerIds,
                tts,
                flags,
                messageReferenceJson,
                nonce,
                enforceNonce,
                true);
        return discordApiClient.request("POST", "/channels/" + channelId.trim() + "/messages", Map.of(), payload, null).body();
    }

    @Tool(name = "edit_rich_message", description = "Edit a Discord message with rich message fields")
    public String editRichMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Message content", required = false) String content,
            @ToolParam(description = "Embeds JSON array", required = false) String embedsJson,
            @ToolParam(description = "Allowed mentions JSON object", required = false) String allowedMentionsJson,
            @ToolParam(description = "Components JSON array", required = false) String componentsJson,
            @ToolParam(description = "Attachments JSON array containing retained and new attachment metadata", required = false) String attachmentsJson,
            @ToolParam(description = "Message flags integer", required = false) String flags) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putContent(payload, content);
        putJson(payload, "embeds", embedsJson, "embedsJson", JsonShape.ARRAY);
        putJson(payload, "allowed_mentions", allowedMentionsJson, "allowedMentionsJson", JsonShape.OBJECT);
        putJson(payload, "components", componentsJson, "componentsJson", JsonShape.ARRAY);
        putJson(payload, "attachments", attachmentsJson, "attachmentsJson", JsonShape.ARRAY);
        putInteger(payload, "flags", flags, "flags");
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one rich message edit field must be provided");
        }
        return discordApiClient.request("PATCH", "/channels/" + channelId.trim() + "/messages/" + messageId.trim(), Map.of(), payload, null).body();
    }

    @Tool(name = "crosspost_message", description = "Crosspost a message in an announcement channel")
    public String crosspostMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        return discordApiClient.request("POST", "/channels/" + channelId.trim() + "/messages/" + messageId.trim() + "/crosspost", Map.of(), null, null).body();
    }

    @Tool(name = "bulk_delete_messages", description = "Bulk delete 2-100 messages from a guild channel after exact CONFIRM confirmation")
    public String bulkDeleteMessages(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Comma-separated or newline-separated Discord message IDs") String messageIds,
            @ToolParam(description = "Exact confirmation token: CONFIRM") String confirmation,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        List<String> ids = parseBulkDeleteIds(messageIds);
        requireConfirmation(confirmation);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messages", ids);
        discordApiClient.request("POST", "/channels/" + resolvedChannelId + "/messages/bulk-delete", Map.of(), payload, reason);
        return "Bulk deleted " + ids.size() + " messages from channel " + resolvedChannelId + ".";
    }

    @Tool(name = "list_channel_pins", description = "List channel pins with the current Discord pins endpoint")
    public String listChannelPins(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "ISO8601 pinned-at cursor", required = false) String before,
            @ToolParam(description = "Maximum pins to return, 1-50", required = false) String limit) {
        require(channelId, "channelId");
        Map<String, String> query = new LinkedHashMap<>();
        if (before != null && !before.isBlank()) {
            requireIso8601(before, "before");
            query.put("before", before.trim());
        }
        putIntegerQuery(query, "limit", limit, 1, 50);
        return discordApiClient.request("GET", "/channels/" + channelId.trim() + "/messages/pins", query, null, null).body();
    }

    @Tool(name = "pin_message", description = "Pin a message with the current Discord pins endpoint")
    public String pinMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        discordApiClient.request("PUT", "/channels/" + channelId.trim() + "/messages/pins/" + messageId.trim(), Map.of(), null, reason);
        return "Pinned message " + messageId.trim() + " in channel " + channelId.trim() + ".";
    }

    @Tool(name = "unpin_message", description = "Unpin a message with the current Discord pins endpoint")
    public String unpinMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        discordApiClient.request("DELETE", "/channels/" + channelId.trim() + "/messages/pins/" + messageId.trim(), Map.of(), null, reason);
        return "Unpinned message " + messageId.trim() + " in channel " + channelId.trim() + ".";
    }

    @Tool(name = "get_reactions", description = "List users that reacted with an emoji")
    public String getReactions(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Emoji, including custom emoji format name:id") String emoji,
            @ToolParam(description = "Reaction type integer, 0 normal or 1 burst", required = false) String type,
            @ToolParam(description = "Return users after this user ID", required = false) String after,
            @ToolParam(description = "Maximum users to return, 1-100", required = false) String limit) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        require(emoji, "emoji");
        Map<String, String> query = new LinkedHashMap<>();
        putIntegerQuery(query, "type", type, 0, 1);
        putSnowflakeQuery(query, "after", after);
        putIntegerQuery(query, "limit", limit, 1, 100);
        return discordApiClient.request("GET", reactionRoute(channelId, messageId, emoji), query, null, null).body();
    }

    @Tool(name = "delete_own_reaction", description = "Delete the current bot user's reaction from a message")
    public String deleteOwnReaction(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Emoji, including custom emoji format name:id") String emoji) {
        requireReactionInputs(channelId, messageId, emoji);
        discordApiClient.request("DELETE", reactionRoute(channelId, messageId, emoji) + "/@me", Map.of(), null, null);
        return "Deleted own reaction from message " + messageId.trim() + ".";
    }

    @Tool(name = "delete_user_reaction", description = "Delete another user's reaction from a message")
    public String deleteUserReaction(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Emoji, including custom emoji format name:id") String emoji,
            @ToolParam(description = "Discord user ID") String userId) {
        requireReactionInputs(channelId, messageId, emoji);
        require(userId, "userId");
        discordApiClient.request("DELETE", reactionRoute(channelId, messageId, emoji) + "/" + userId.trim(), Map.of(), null, null);
        return "Deleted user reaction from message " + messageId.trim() + ".";
    }

    @Tool(name = "delete_all_reactions", description = "Delete all reactions from a message")
    public String deleteAllReactions(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        discordApiClient.request("DELETE", "/channels/" + channelId.trim() + "/messages/" + messageId.trim() + "/reactions", Map.of(), null, null);
        return "Deleted all reactions from message " + messageId.trim() + ".";
    }

    @Tool(name = "delete_all_reactions_for_emoji", description = "Delete all reactions for a single emoji from a message")
    public String deleteAllReactionsForEmoji(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Emoji, including custom emoji format name:id") String emoji) {
        requireReactionInputs(channelId, messageId, emoji);
        discordApiClient.request("DELETE", reactionRoute(channelId, messageId, emoji), Map.of(), null, null);
        return "Deleted reactions for emoji from message " + messageId.trim() + ".";
    }

    private Map<String, Object> buildRichMessagePayload(String content,
                                                        String embedsJson,
                                                        String allowedMentionsJson,
                                                        String componentsJson,
                                                        String attachmentsJson,
                                                        String pollJson,
                                                        String stickerIds,
                                                        String tts,
                                                        String flags,
                                                        String messageReferenceJson,
                                                        String nonce,
                                                        String enforceNonce,
                                                        boolean create) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putContent(payload, content);
        putJson(payload, "embeds", embedsJson, "embedsJson", JsonShape.ARRAY);
        putJson(payload, "allowed_mentions", allowedMentionsJson, "allowedMentionsJson", JsonShape.OBJECT);
        putJson(payload, "components", componentsJson, "componentsJson", JsonShape.ARRAY);
        putJson(payload, "attachments", attachmentsJson, "attachmentsJson", JsonShape.ARRAY);
        putJson(payload, "poll", pollJson, "pollJson", JsonShape.OBJECT);
        putList(payload, "sticker_ids", stickerIds);
        putBoolean(payload, "tts", tts);
        putInteger(payload, "flags", flags, "flags");
        putJson(payload, "message_reference", messageReferenceJson, "messageReferenceJson", JsonShape.OBJECT);
        putString(payload, "nonce", nonce);
        putBoolean(payload, "enforce_nonce", enforceNonce);
        if (create && lacksMessageContent(payload)) {
            throw new IllegalArgumentException("At least one of content, embeds, stickerIds, components, attachments, or pollJson must be provided");
        }
        return payload;
    }

    private boolean lacksMessageContent(Map<String, Object> payload) {
        return !payload.containsKey("content")
                && !payload.containsKey("embeds")
                && !payload.containsKey("sticker_ids")
                && !payload.containsKey("components")
                && !payload.containsKey("attachments")
                && !payload.containsKey("poll");
    }

    private List<String> parseBulkDeleteIds(String messageIds) {
        List<String> ids = parseDelimited(messageIds);
        if (ids.size() < 2 || ids.size() > 100) {
            throw new IllegalArgumentException("messages must contain 2 to 100 IDs");
        }
        Set<String> uniqueIds = new LinkedHashSet<>(ids);
        if (uniqueIds.size() != ids.size()) {
            throw new IllegalArgumentException("messages must not contain duplicate IDs");
        }
        Instant oldestAllowed = Instant.now().minus(BULK_DELETE_MAX_AGE);
        for (String id : ids) {
            rejectOldSnowflake(id, oldestAllowed);
        }
        return ids;
    }

    private void rejectOldSnowflake(String id, Instant oldestAllowed) {
        if (!id.matches("\\d+")) {
            throw new IllegalArgumentException("messages must contain Discord snowflakes");
        }
        try {
            long snowflake = Long.parseLong(id);
            long timestampMillis = (snowflake >> 22) + DISCORD_EPOCH_MILLIS;
            if (Instant.ofEpochMilli(timestampMillis).isBefore(oldestAllowed)) {
                throw new IllegalArgumentException("messages cannot include IDs older than Discord's 14 day bulk-delete limit");
            }
        } catch (NumberFormatException ignored) {
            // Discord snowflakes beyond signed long range cannot be decoded locally.
        }
    }

    private void putContent(Map<String, Object> payload, String content) {
        if (content == null || content.isBlank()) {
            return;
        }
        String trimmed = content.trim();
        if (trimmed.length() > 2000) {
            throw new IllegalArgumentException("content must be 2000 characters or fewer");
        }
        payload.put("content", trimmed);
    }

    private void putString(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, value.trim());
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value) {
        Boolean parsed = parseOptionalBoolean(value, key);
        if (parsed != null) {
            payload.put(key, parsed);
        }
    }

    private void putInteger(Map<String, Object> payload, String key, String value, String fieldName) {
        if (value != null && !value.isBlank()) {
            payload.put(key, Integer.parseInt(value.trim()));
        }
    }

    private void putList(Map<String, Object> payload, String key, String value) {
        List<String> values = parseDelimited(value);
        if (!values.isEmpty()) {
            payload.put(key, values);
        }
    }

    private void putJson(Map<String, Object> payload, String key, String json, String fieldName, JsonShape shape) {
        if (json == null || json.isBlank()) {
            return;
        }
        JsonNode node = parseJson(json, fieldName);
        if (shape == JsonShape.ARRAY && !node.isArray()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON array");
        }
        if (shape == JsonShape.OBJECT && !node.isObject()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON object");
        }
        payload.put(key, node);
    }

    private JsonNode parseJson(String json, String fieldName) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
    }

    private void putIntegerQuery(Map<String, String> query, String key, String value, int min, int max) {
        if (value == null || value.isBlank()) {
            return;
        }
        int parsed = Integer.parseInt(value.trim());
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
        }
        query.put(key, Integer.toString(parsed));
    }

    private void putSnowflakeQuery(Map<String, String> query, String key, String value) {
        if (value != null && !value.isBlank()) {
            if (!value.trim().matches("\\d+")) {
                throw new IllegalArgumentException(key + " must be a Discord snowflake");
            }
            query.put(key, value.trim());
        }
    }

    private Boolean parseOptionalBoolean(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toLowerCase();
        if (normalized.equals("true")) {
            return true;
        }
        if (normalized.equals("false")) {
            return false;
        }
        throw new IllegalArgumentException(name + " must be true or false");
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

    private String reactionRoute(String channelId, String messageId, String emoji) {
        return "/channels/" + channelId.trim() + "/messages/" + messageId.trim() + "/reactions/" + encodePathSegment(emoji.trim());
    }

    private String encodePathSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private void requireConfirmation(String confirmation) {
        if (!"CONFIRM".equals(confirmation)) {
            throw new IllegalArgumentException("bulk_delete_messages requires confirmation to equal CONFIRM");
        }
    }

    private String requireSnowflake(String value, String name) {
        require(value, name);
        String trimmed = value.trim();
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must be a Discord snowflake");
        }
        return trimmed;
    }
    private void requireReactionInputs(String channelId, String messageId, String emoji) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        require(emoji, "emoji");
    }

    private void requireIso8601(String value, String fieldName) {
        try {
            DateTimeFormatter.ISO_DATE_TIME.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(fieldName + " must be an ISO8601 timestamp");
        }
    }

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }

    private enum JsonShape {
        ARRAY,
        OBJECT
    }
}
