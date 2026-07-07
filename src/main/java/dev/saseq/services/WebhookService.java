package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.IncomingWebhookClient;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Webhook;
import net.dv8tion.jda.api.entities.WebhookClient;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WebhookService {

    private final JDA jda;
    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    @Autowired
    public WebhookService(JDA jda, DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.jda = jda;
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
    }

    public WebhookService(JDA jda) {
        this(jda, null, new ObjectMapper());
    }

    /**
     * Creates a new webhook for a specified Discord channel.
     *
     * @param channelId The ID of the channel where the webhook will be created.
     * @param name      The name for the new webhook.
     * @return A confirmation message with the URL of the created webhook.
     */
    @Tool(name = "create_webhook", description = "Create a new webhook on a specific channel")
    public String createWebhook(@ToolParam(description = "Discord channel ID") String channelId,
                                @ToolParam(description = "Webhook name") String name) {
        if (channelId == null || channelId.isEmpty()) {
            throw new IllegalArgumentException("channelId cannot be null");
        }
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("webhook name cannot be null");
        }

        TextChannel channelById = jda.getTextChannelById(channelId);
        if (channelById == null) {
            throw new IllegalArgumentException("Channel not found by channelId");
        }
        Webhook webhook = channelById.createWebhook(name).complete();
        return "Created " + name + " webhook: " + webhook.getUrl();
    }

    /**
     * Deletes a specified webhook.
     *
     * @param webhookId The ID of the webhook to be deleted.
     * @return A confirmation message with the name of the deleted webhook.
     */
    @Tool(name = "delete_webhook", description = "Delete a webhook")
    public String deleteWebhook(@ToolParam(description = "Discord webhook ID") String webhookId) {
        if (webhookId == null || webhookId.isEmpty()) {
            throw new IllegalArgumentException("webhookId cannot be null");
        }

        Webhook webhook = jda.retrieveWebhookById(webhookId).complete();
        if (webhook == null) {
            throw new IllegalArgumentException("Webhook not found by webhookId");
        }
        webhook.delete().queue();
        return "Deleted " + webhook.getName() + " webhook";
    }

    /**
     * Lists all webhooks for a specified Discord channel.
     *
     * @param channelId The ID of the channel from which to list webhooks.
     * @return A formatted string listing the webhooks, including their ID, name, and URL.
     */
    @Tool(name = "list_webhooks", description = "List of webhooks on a specific channel")
    public String listWebhooks(@ToolParam(description = "Discord channel ID") String channelId) {
        if (channelId == null || channelId.isEmpty()) {
            throw new IllegalArgumentException("channelId cannot be null");
        }

        TextChannel channelById = jda.getTextChannelById(channelId);
        if (channelById == null) {
            throw new IllegalArgumentException("Channel not found by channelId");
        }
        List<Webhook> webhooks = channelById.retrieveWebhooks().complete();
        if (webhooks.isEmpty()) {
            throw new IllegalArgumentException("No webhooks found");
        }
        List<String> formattedWebhooks = formatWebhooks(webhooks);
        return "**Retrieved " + formattedWebhooks.size() + " messages:** \n" + String.join("\n", formattedWebhooks);
    }

    @Tool(name = "get_webhook", description = "Get a webhook by ID using bot authentication")
    public String getWebhook(@ToolParam(description = "Discord webhook ID") String webhookId) {
        require(webhookId, "webhookId");
        return restClient().request("GET", "/webhooks/" + webhookId.trim(), Map.of(), null, null).body();
    }

    @Tool(name = "edit_webhook", description = "Edit a webhook using bot authentication")
    public String editWebhook(
            @ToolParam(description = "Discord webhook ID") String webhookId,
            @ToolParam(description = "Webhook default name", required = false) String name,
            @ToolParam(description = "Webhook avatar image data, or blank to clear", required = false) String avatar,
            @ToolParam(description = "Channel ID to move the webhook to", required = false) String channelId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        require(webhookId, "webhookId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putString(payload, "name", name);
        putNullableString(payload, "avatar", avatar);
        putString(payload, "channel_id", channelId);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one webhook field must be provided");
        }
        return restClient().request("PATCH", "/webhooks/" + webhookId.trim(), Map.of(), payload, reason).body();
    }

    @Tool(name = "execute_webhook", description = "Execute a webhook by ID and token")
    public String executeWebhook(
            @ToolParam(description = "Discord webhook ID") String webhookId,
            @ToolParam(description = "Discord webhook token") String webhookToken,
            @ToolParam(description = "Message content", required = false) String content,
            @ToolParam(description = "Override username", required = false) String username,
            @ToolParam(description = "Override avatar URL", required = false) String avatarUrl,
            @ToolParam(description = "Whether this is a TTS message", required = false) String tts,
            @ToolParam(description = "Embeds JSON array", required = false) String embedsJson,
            @ToolParam(description = "Allowed mentions JSON object", required = false) String allowedMentionsJson,
            @ToolParam(description = "Components JSON array", required = false) String componentsJson,
            @ToolParam(description = "Attachments JSON array", required = false) String attachmentsJson,
            @ToolParam(description = "Poll JSON object", required = false) String pollJson,
            @ToolParam(description = "Message flags integer", required = false) String flags,
            @ToolParam(description = "Forum or media thread name to create", required = false) String threadName,
            @ToolParam(description = "Comma-separated tag IDs for a forum or media thread", required = false) String appliedTagIds,
            @ToolParam(description = "Whether to wait for the created message", required = false) String wait,
            @ToolParam(description = "Thread ID to send within", required = false) String threadId,
            @ToolParam(description = "Whether to respect components for this webhook request", required = false) String withComponents) {
        require(webhookId, "webhookId");
        require(webhookToken, "webhookToken");
        Map<String, String> query = webhookMessageQuery(threadId, withComponents);
        putBooleanQuery(query, "wait", wait);
        Map<String, Object> payload = buildWebhookMessagePayload(content, username, avatarUrl, tts, embedsJson, allowedMentionsJson, componentsJson, attachmentsJson, pollJson, flags);
        putString(payload, "thread_name", threadName);
        putList(payload, "applied_tags", appliedTagIds);
        if (lacksWebhookMessageContent(payload)) {
            throw new IllegalArgumentException("At least one of content, embeds, components, attachments, or pollJson must be provided");
        }
        return restClient().request("POST", "/webhooks/" + webhookId.trim() + "/" + webhookToken.trim(), query, payload, null).body();
    }

    @Tool(name = "get_webhook_message", description = "Get a webhook message by webhook ID and token")
    public String getWebhookMessage(
            @ToolParam(description = "Discord webhook ID") String webhookId,
            @ToolParam(description = "Discord webhook token") String webhookToken,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Thread ID containing the message", required = false) String threadId) {
        require(webhookId, "webhookId");
        require(webhookToken, "webhookToken");
        require(messageId, "messageId");
        Map<String, String> query = new LinkedHashMap<>();
        putSnowflakeQuery(query, "thread_id", threadId);
        return restClient().request("GET", webhookMessageRoute(webhookId, webhookToken, messageId), query, null, null).body();
    }

    @Tool(name = "edit_webhook_message", description = "Edit a webhook message by webhook ID and token")
    public String editWebhookMessage(
            @ToolParam(description = "Discord webhook ID") String webhookId,
            @ToolParam(description = "Discord webhook token") String webhookToken,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Message content", required = false) String content,
            @ToolParam(description = "Embeds JSON array", required = false) String embedsJson,
            @ToolParam(description = "Allowed mentions JSON object", required = false) String allowedMentionsJson,
            @ToolParam(description = "Components JSON array", required = false) String componentsJson,
            @ToolParam(description = "Attachments JSON array containing retained and new attachment metadata", required = false) String attachmentsJson,
            @ToolParam(description = "Message flags integer", required = false) String flags,
            @ToolParam(description = "Thread ID containing the message", required = false) String threadId,
            @ToolParam(description = "Whether to respect components for this webhook request", required = false) String withComponents) {
        require(webhookId, "webhookId");
        require(webhookToken, "webhookToken");
        require(messageId, "messageId");
        Map<String, String> query = webhookMessageQuery(threadId, withComponents);
        Map<String, Object> payload = new LinkedHashMap<>();
        putContent(payload, content);
        putJson(payload, "embeds", embedsJson, "embedsJson", JsonShape.ARRAY);
        putJson(payload, "allowed_mentions", allowedMentionsJson, "allowedMentionsJson", JsonShape.OBJECT);
        putJson(payload, "components", componentsJson, "componentsJson", JsonShape.ARRAY);
        putJson(payload, "attachments", attachmentsJson, "attachmentsJson", JsonShape.ARRAY);
        putInteger(payload, "flags", flags, "flags");
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one webhook message edit field must be provided");
        }
        return restClient().request("PATCH", webhookMessageRoute(webhookId, webhookToken, messageId), query, payload, null).body();
    }

    @Tool(name = "delete_webhook_message", description = "Delete a webhook message by webhook ID and token")
    public String deleteWebhookMessage(
            @ToolParam(description = "Discord webhook ID") String webhookId,
            @ToolParam(description = "Discord webhook token") String webhookToken,
            @ToolParam(description = "Discord message ID") String messageId,
            @ToolParam(description = "Thread ID containing the message", required = false) String threadId) {
        require(webhookId, "webhookId");
        require(webhookToken, "webhookToken");
        require(messageId, "messageId");
        Map<String, String> query = new LinkedHashMap<>();
        putSnowflakeQuery(query, "thread_id", threadId);
        restClient().request("DELETE", webhookMessageRoute(webhookId, webhookToken, messageId), query, null, null);
        return "Deleted webhook message " + messageId.trim() + ".";
    }

    private List<String> formatWebhooks(List<Webhook> webhooks) {
        return webhooks.stream()
                .map(w -> String.format("- (ID: %s) **[%s]** ```%s```", w.getId(), w.getName(), w.getUrl()))
                .toList();
    }

    /**
     * Sends a message to a Discord channel using a webhook.
     *
     * @param webhookUrl The URL of the webhook to use for sending the message.
     * @param message    The content of the message to be sent.
     * @return A confirmation message with a link to the sent message.
     */
    @Tool(name = "send_webhook_message", description = "Send a message via webhook")
    public String sendWebhookMessage(@ToolParam(description = "Discord webhook link") String webhookUrl,
                                     @ToolParam(description = "Message content") String message) {
        if (webhookUrl == null || webhookUrl.isEmpty()) {
            throw new IllegalArgumentException("webhookUrl cannot be null");
        }
        if (message == null || message.isEmpty()) {
            throw new IllegalArgumentException("message cannot be null");
        }

        IncomingWebhookClient webhookClient = WebhookClient.createClient(jda, webhookUrl);
        if (webhookClient == null) {
            throw new IllegalArgumentException("Webhook not found by webhookUrl");
        }
        Message sentMessage = webhookClient.sendMessage(message).complete();
        return "Message sent successfully. Message link: " + sentMessage.getJumpUrl();
    }

    private DiscordApiClient restClient() {
        if (discordApiClient == null) {
            throw new IllegalStateException("Discord REST client is not configured for webhook REST tools");
        }
        return discordApiClient;
    }

    private Map<String, Object> buildWebhookMessagePayload(String content,
                                                           String username,
                                                           String avatarUrl,
                                                           String tts,
                                                           String embedsJson,
                                                           String allowedMentionsJson,
                                                           String componentsJson,
                                                           String attachmentsJson,
                                                           String pollJson,
                                                           String flags) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putContent(payload, content);
        putString(payload, "username", username);
        putString(payload, "avatar_url", avatarUrl);
        putBoolean(payload, "tts", tts);
        putJson(payload, "embeds", embedsJson, "embedsJson", JsonShape.ARRAY);
        putJson(payload, "allowed_mentions", allowedMentionsJson, "allowedMentionsJson", JsonShape.OBJECT);
        putJson(payload, "components", componentsJson, "componentsJson", JsonShape.ARRAY);
        putJson(payload, "attachments", attachmentsJson, "attachmentsJson", JsonShape.ARRAY);
        putJson(payload, "poll", pollJson, "pollJson", JsonShape.OBJECT);
        putInteger(payload, "flags", flags, "flags");
        return payload;
    }

    private boolean lacksWebhookMessageContent(Map<String, Object> payload) {
        return !payload.containsKey("content")
                && !payload.containsKey("embeds")
                && !payload.containsKey("components")
                && !payload.containsKey("attachments")
                && !payload.containsKey("poll");
    }

    private String webhookMessageRoute(String webhookId, String webhookToken, String messageId) {
        return "/webhooks/" + webhookId.trim() + "/" + webhookToken.trim() + "/messages/" + messageId.trim();
    }

    private Map<String, String> webhookMessageQuery(String threadId, String withComponents) {
        Map<String, String> query = new LinkedHashMap<>();
        putSnowflakeQuery(query, "thread_id", threadId);
        putBooleanQuery(query, "with_components", withComponents);
        return query;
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

    private void putNullableString(Map<String, Object> payload, String key, String value) {
        if (value != null) {
            payload.put(key, value.isBlank() ? null : value.trim());
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value) {
        Boolean parsed = parseOptionalBoolean(value, key);
        if (parsed != null) {
            payload.put(key, parsed);
        }
    }

    private void putBooleanQuery(Map<String, String> query, String key, String value) {
        Boolean parsed = parseOptionalBoolean(value, key);
        if (parsed != null) {
            query.put(key, parsed.toString());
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

    private void putInteger(Map<String, Object> payload, String key, String value, String fieldName) {
        if (value != null && !value.isBlank()) {
            payload.put(key, Integer.parseInt(value.trim()));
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

    private enum JsonShape {
        ARRAY,
        OBJECT
    }
}
