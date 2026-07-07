package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PollService {
    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    public PollService(DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "create_poll_message", description = "Create a Discord poll through the create message endpoint")
    public String createPollMessage(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Poll JSON object") String pollJson,
            @ToolParam(description = "Optional message content", required = false) String content,
            @ToolParam(description = "Allowed mentions JSON object", required = false) String allowedMentionsJson) {
        require(channelId, "channelId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("poll", parseJsonObject(pollJson, "pollJson"));
        putContent(payload, content);
        if (allowedMentionsJson != null && !allowedMentionsJson.isBlank()) {
            payload.put("allowed_mentions", parseJsonObject(allowedMentionsJson, "allowedMentionsJson"));
        }
        return discordApiClient.request("POST", "/channels/" + channelId.trim() + "/messages", Map.of(), payload, null).body();
    }

    @Tool(name = "get_poll_answer_voters", description = "List users who voted for a poll answer")
    public String getPollAnswerVoters(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord poll message ID") String messageId,
            @ToolParam(description = "Poll answer ID") String answerId,
            @ToolParam(description = "Return voters after this user ID", required = false) String after,
            @ToolParam(description = "Maximum voters to return, 1-100", required = false) String limit) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        require(answerId, "answerId");
        Map<String, String> query = new LinkedHashMap<>();
        putSnowflakeQuery(query, "after", after);
        putIntegerQuery(query, "limit", limit, 1, 100);
        return discordApiClient.request(
                "GET",
                "/channels/" + channelId.trim() + "/polls/" + messageId.trim() + "/answers/" + answerId.trim(),
                query,
                null,
                null).body();
    }

    @Tool(name = "end_poll", description = "Immediately end a poll created by the current user")
    public String endPoll(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Discord poll message ID") String messageId) {
        require(channelId, "channelId");
        require(messageId, "messageId");
        return discordApiClient.request("POST", "/channels/" + channelId.trim() + "/polls/" + messageId.trim() + "/expire", Map.of(), null, null).body();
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

    private JsonNode parseJsonObject(String json, String fieldName) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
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

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
