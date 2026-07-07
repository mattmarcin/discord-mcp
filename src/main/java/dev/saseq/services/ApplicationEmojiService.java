package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class ApplicationEmojiService {
    private static final int MAX_EMOJI_BYTES = 256 * 1024;
    private static final Pattern EMOJI_NAME = Pattern.compile("^[A-Za-z0-9_]{2,32}$");

    private final DiscordApiClient discordApiClient;

    public ApplicationEmojiService(DiscordApiClient discordApiClient) {
        this.discordApiClient = discordApiClient;
    }

    @Tool(name = "list_application_emojis", description = "List emojis owned by a Discord application")
    public String listApplicationEmojis(@ToolParam(description = "Discord application ID") String applicationId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        return discordApiClient.request("GET", "/applications/" + resolvedApplicationId + "/emojis", Map.of(), null, null).body();
    }

    @Tool(name = "get_application_emoji", description = "Get an emoji owned by a Discord application")
    public String getApplicationEmoji(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord emoji ID") String emojiId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        String resolvedEmojiId = requireSnowflake(emojiId, "emojiId");
        return discordApiClient.request("GET", "/applications/" + resolvedApplicationId + "/emojis/" + resolvedEmojiId, Map.of(), null, null).body();
    }

    @Tool(name = "create_application_emoji", description = "Create an emoji owned by a Discord application")
    public String createApplicationEmoji(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Emoji name, 2-32 characters using letters, numbers, or underscore") String name,
            @ToolParam(description = "Image data URI containing base64 image data") String imageDataUri) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", validateName(name));
        payload.put("image", validateImageDataUri(imageDataUri));
        return discordApiClient.request("POST", "/applications/" + resolvedApplicationId + "/emojis", Map.of(), payload, null).body();
    }

    @Tool(name = "edit_application_emoji", description = "Edit an emoji owned by a Discord application")
    public String editApplicationEmoji(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord emoji ID") String emojiId,
            @ToolParam(description = "Emoji name, 2-32 characters using letters, numbers, or underscore") String name) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        String resolvedEmojiId = requireSnowflake(emojiId, "emojiId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", validateName(name));
        return discordApiClient.request("PATCH", "/applications/" + resolvedApplicationId + "/emojis/" + resolvedEmojiId, Map.of(), payload, null).body();
    }

    @Tool(name = "delete_application_emoji", description = "Delete an emoji owned by a Discord application")
    public String deleteApplicationEmoji(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "Discord emoji ID") String emojiId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        String resolvedEmojiId = requireSnowflake(emojiId, "emojiId");
        discordApiClient.request("DELETE", "/applications/" + resolvedApplicationId + "/emojis/" + resolvedEmojiId, Map.of(), null, null);
        return "Deleted application emoji " + resolvedEmojiId + ".";
    }

    private String validateName(String name) {
        require(name, "name");
        String trimmed = name.trim();
        if (!EMOJI_NAME.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("name must be 2-32 characters and contain only letters, numbers, or underscore");
        }
        return trimmed;
    }

    private String validateImageDataUri(String imageDataUri) {
        require(imageDataUri, "imageDataUri");
        String trimmed = imageDataUri.trim();
        int comma = trimmed.indexOf(',');
        if (!trimmed.startsWith("data:image/") || comma < 0 || !trimmed.substring(0, comma).toLowerCase().endsWith(";base64")) {
            throw new IllegalArgumentException("imageDataUri must be a base64 image data URI");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(trimmed.substring(comma + 1));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("imageDataUri must contain valid base64 image data");
        }
        if (decoded.length == 0) {
            throw new IllegalArgumentException("imageDataUri cannot be empty");
        }
        if (decoded.length > MAX_EMOJI_BYTES) {
            throw new IllegalArgumentException("application emoji image must be 256 KiB or smaller");
        }
        return trimmed;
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