package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ThreadManagementService {
    private static final Set<Integer> AUTO_ARCHIVE_DURATIONS = Set.of(60, 1440, 4320, 10080);

    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    public ThreadManagementService(DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "start_thread_from_message", description = "Start a public or announcement thread from an existing message")
    public String startThreadFromMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord source message ID") String messageId,
            @ToolParam(description = "Thread name") String name,
            @ToolParam(description = "Auto archive duration in minutes", required = false) String autoArchiveDuration,
            @ToolParam(description = "Thread slowmode in seconds", required = false) String rateLimitPerUser,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putThreadName(payload, name);
        putAutoArchiveDuration(payload, autoArchiveDuration);
        putRateLimitPerUser(payload, rateLimitPerUser);
        return discordApiClient.request(
                "POST",
                "/channels/" + channelId.trim() + "/messages/" + messageId.trim() + "/threads",
                Map.of(),
                payload,
                reason).body();
    }

    @Tool(name = "start_thread", description = "Start a standalone public/private thread or a forum/media thread")
    public String startThread(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Thread name") String name,
            @ToolParam(description = "Auto archive duration in minutes", required = false) String autoArchiveDuration,
            @ToolParam(description = "Thread type integer for standalone threads", required = false) String type,
            @ToolParam(description = "Whether non-moderators can invite users to private standalone threads", required = false) String invitable,
            @ToolParam(description = "Thread slowmode in seconds", required = false) String rateLimitPerUser,
            @ToolParam(description = "Forum or media starter message JSON object", required = false) String messageJson,
            @ToolParam(description = "Comma-separated tag IDs to apply to a forum or media thread", required = false) String appliedTagIds,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(channelId, "channelId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putThreadName(payload, name);
        putAutoArchiveDuration(payload, autoArchiveDuration);
        putRateLimitPerUser(payload, rateLimitPerUser);
        if (isForumOrMediaThread(messageJson, appliedTagIds)) {
            if (messageJson == null || messageJson.isBlank()) {
                throw new IllegalArgumentException("messageJson is required when creating a forum or media thread");
            }
            payload.put("message", parseJsonObject(messageJson, "messageJson"));
            putList(payload, "applied_tags", appliedTagIds);
        } else {
            putInteger(payload, "type", type, "type");
            putBoolean(payload, "invitable", invitable);
        }
        return discordApiClient.request("POST", "/channels/" + channelId.trim() + "/threads", Map.of(), payload, reason).body();
    }

    @Tool(name = "join_thread", description = "Join a thread as the current bot user")
    public String joinThread(@ToolParam(description = "Discord thread ID") String threadId) {
        require(threadId, "threadId");
        discordApiClient.request("PUT", "/channels/" + threadId.trim() + "/thread-members/@me", Map.of(), null, null);
        return "Joined thread " + threadId.trim() + ".";
    }

    @Tool(name = "leave_thread", description = "Leave a thread as the current bot user")
    public String leaveThread(@ToolParam(description = "Discord thread ID") String threadId) {
        require(threadId, "threadId");
        discordApiClient.request("DELETE", "/channels/" + threadId.trim() + "/thread-members/@me", Map.of(), null, null);
        return "Left thread " + threadId.trim() + ".";
    }

    @Tool(name = "add_thread_member", description = "Add a user to a thread")
    public String addThreadMember(
            @ToolParam(description = "Discord thread ID") String threadId,
            @ToolParam(description = "Discord user ID") String userId) {
        require(threadId, "threadId");
        require(userId, "userId");
        discordApiClient.request("PUT", "/channels/" + threadId.trim() + "/thread-members/" + userId.trim(), Map.of(), null, null);
        return "Added user " + userId.trim() + " to thread " + threadId.trim() + ".";
    }

    @Tool(name = "remove_thread_member", description = "Remove a user from a thread")
    public String removeThreadMember(
            @ToolParam(description = "Discord thread ID") String threadId,
            @ToolParam(description = "Discord user ID") String userId) {
        require(threadId, "threadId");
        require(userId, "userId");
        discordApiClient.request("DELETE", "/channels/" + threadId.trim() + "/thread-members/" + userId.trim(), Map.of(), null, null);
        return "Removed user " + userId.trim() + " from thread " + threadId.trim() + ".";
    }

    @Tool(name = "get_thread_member", description = "Get a thread member")
    public String getThreadMember(
            @ToolParam(description = "Discord thread ID") String threadId,
            @ToolParam(description = "Discord user ID") String userId,
            @ToolParam(description = "Whether to include guild member data", required = false) String withMember) {
        require(threadId, "threadId");
        require(userId, "userId");
        Map<String, String> query = new LinkedHashMap<>();
        putBooleanQuery(query, "with_member", withMember);
        return discordApiClient.request("GET", "/channels/" + threadId.trim() + "/thread-members/" + userId.trim(), query, null, null).body();
    }

    @Tool(name = "list_thread_members", description = "List members in a thread with optional pagination")
    public String listThreadMembers(
            @ToolParam(description = "Discord thread ID") String threadId,
            @ToolParam(description = "Whether to include guild member data", required = false) String withMember,
            @ToolParam(description = "Return thread members after this user ID", required = false) String after,
            @ToolParam(description = "Maximum thread members to return, 1-100", required = false) String limit) {
        require(threadId, "threadId");
        Map<String, String> query = new LinkedHashMap<>();
        putBooleanQuery(query, "with_member", withMember);
        putSnowflakeQuery(query, "after", after);
        putIntegerQuery(query, "limit", limit, 1, 100);
        return discordApiClient.request("GET", "/channels/" + threadId.trim() + "/thread-members", query, null, null).body();
    }

    @Tool(name = "list_public_archived_threads", description = "List public archived threads with ISO8601 pagination")
    public String listPublicArchivedThreads(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "ISO8601 archive timestamp cursor", required = false) String before,
            @ToolParam(description = "Maximum threads to return", required = false) String limit) {
        require(channelId, "channelId");
        Map<String, String> query = archivedThreadQuery(before, limit, true);
        return discordApiClient.request("GET", "/channels/" + channelId.trim() + "/threads/archived/public", query, null, null).body();
    }

    @Tool(name = "list_private_archived_threads", description = "List private archived threads with ISO8601 pagination")
    public String listPrivateArchivedThreads(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "ISO8601 archive timestamp cursor", required = false) String before,
            @ToolParam(description = "Maximum threads to return", required = false) String limit) {
        require(channelId, "channelId");
        Map<String, String> query = archivedThreadQuery(before, limit, true);
        return discordApiClient.request("GET", "/channels/" + channelId.trim() + "/threads/archived/private", query, null, null).body();
    }

    @Tool(name = "list_joined_private_archived_threads", description = "List joined private archived threads with snowflake pagination")
    public String listJoinedPrivateArchivedThreads(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Thread ID cursor", required = false) String before,
            @ToolParam(description = "Maximum threads to return", required = false) String limit) {
        require(channelId, "channelId");
        Map<String, String> query = archivedThreadQuery(before, limit, false);
        return discordApiClient.request("GET", "/channels/" + channelId.trim() + "/users/@me/threads/archived/private", query, null, null).body();
    }

    private boolean isForumOrMediaThread(String messageJson, String appliedTagIds) {
        return (messageJson != null && !messageJson.isBlank()) || (appliedTagIds != null && !appliedTagIds.isBlank());
    }

    private void putThreadName(Map<String, Object> payload, String name) {
        require(name, "name");
        String trimmed = name.trim();
        if (trimmed.length() > 100) {
            throw new IllegalArgumentException("name must be 100 characters or fewer");
        }
        payload.put("name", trimmed);
    }

    private void putAutoArchiveDuration(Map<String, Object> payload, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        int duration = Integer.parseInt(value.trim());
        if (!AUTO_ARCHIVE_DURATIONS.contains(duration)) {
            throw new IllegalArgumentException("autoArchiveDuration must be one of 60, 1440, 4320, or 10080");
        }
        payload.put("auto_archive_duration", duration);
    }

    private void putRateLimitPerUser(Map<String, Object> payload, String value) {
        putIntegerInRange(payload, "rate_limit_per_user", value, "rateLimitPerUser", 0, 21600);
    }

    private void putIntegerInRange(Map<String, Object> payload, String key, String value, String fieldName, int min, int max) {
        if (value == null || value.isBlank()) {
            return;
        }
        int parsed = Integer.parseInt(value.trim());
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException(fieldName + " must be between " + min + " and " + max);
        }
        payload.put(key, parsed);
    }

    private void putInteger(Map<String, Object> payload, String key, String value, String fieldName) {
        if (value != null && !value.isBlank()) {
            payload.put(key, Integer.parseInt(value.trim()));
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value) {
        Boolean parsed = parseOptionalBoolean(value, key);
        if (parsed != null) {
            payload.put(key, parsed);
        }
    }

    private void putList(Map<String, Object> payload, String key, String value) {
        List<String> values = parseDelimited(value);
        if (!values.isEmpty()) {
            payload.put(key, values);
        }
    }

    private Map<String, String> archivedThreadQuery(String before, String limit, boolean beforeIsIso8601) {
        Map<String, String> query = new LinkedHashMap<>();
        if (before != null && !before.isBlank()) {
            if (beforeIsIso8601) {
                requireIso8601(before, "before");
            } else {
                requireSnowflake(before, "before");
            }
            query.put("before", before.trim());
        }
        putIntegerQuery(query, "limit", limit, 1, Integer.MAX_VALUE);
        return query;
    }

    private void putBooleanQuery(Map<String, String> query, String key, String value) {
        Boolean parsed = parseOptionalBoolean(value, key);
        if (parsed != null) {
            query.put(key, parsed.toString());
        }
    }

    private void putSnowflakeQuery(Map<String, String> query, String key, String value) {
        if (value != null && !value.isBlank()) {
            requireSnowflake(value, key);
            query.put(key, value.trim());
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

    private JsonNode parseJsonObject(String json, String fieldName) {
        try {
            JsonNode node = objectMapper.readTree(json);
            if (!node.isObject()) {
                throw new IllegalArgumentException(fieldName + " must be a JSON object");
            }
            return node;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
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

    private void requireIso8601(String value, String fieldName) {
        try {
            DateTimeFormatter.ISO_DATE_TIME.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(fieldName + " must be an ISO8601 timestamp");
        }
    }

    private void requireSnowflake(String value, String fieldName) {
        if (!value.trim().matches("\\d+")) {
            throw new IllegalArgumentException(fieldName + " must be a Discord snowflake");
        }
    }

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
