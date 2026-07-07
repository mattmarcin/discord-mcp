package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class StickerService {
    private static final int MAX_STICKER_BYTES = 512 * 1024;
    private static final Set<String> ALLOWED_FILE_TYPES = Set.of("png", "apng", "gif", "json", "lottie");

    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public StickerService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "get_sticker", description = "Get a Discord sticker by ID")
    public String getSticker(@ToolParam(description = "Discord sticker ID") String stickerId) {
        String resolvedStickerId = requireSnowflake(stickerId, "stickerId");
        return discordApiClient.request("GET", "/stickers/" + resolvedStickerId, Map.of(), null, null).body();
    }

    @Tool(name = "list_sticker_packs", description = "List Discord Nitro sticker packs")
    public String listStickerPacks() {
        return discordApiClient.request("GET", "/sticker-packs", Map.of(), null, null).body();
    }

    @Tool(name = "get_sticker_pack", description = "Get a Discord sticker pack by ID")
    public String getStickerPack(@ToolParam(description = "Discord sticker pack ID") String packId) {
        String resolvedPackId = requireSnowflake(packId, "packId");
        return discordApiClient.request("GET", "/sticker-packs/" + resolvedPackId, Map.of(), null, null).body();
    }

    @Tool(name = "list_guild_stickers", description = "List stickers in a Discord server")
    public String listGuildStickers(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/stickers", Map.of(), null, null).body();
    }

    @Tool(name = "get_guild_sticker", description = "Get a server sticker by ID")
    public String getGuildSticker(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord sticker ID") String stickerId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedStickerId = requireSnowflake(stickerId, "stickerId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/stickers/" + resolvedStickerId, Map.of(), null, null).body();
    }

    @Tool(name = "create_guild_sticker", description = "Create a server sticker from a base64 file payload")
    public String createGuildSticker(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Sticker name, 2-30 characters") String name,
            @ToolParam(description = "Sticker description, empty or 2-100 characters", required = false) String description,
            @ToolParam(description = "Sticker tags, up to 200 characters") String tags,
            @ToolParam(description = "Base64 file payload or data URI") String fileBase64,
            @ToolParam(description = "File type: png, apng, gif, json, or lottie") String fileType,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        validateName(name, 2, 30, "name");
        validateDescription(description);
        validateTags(tags);
        byte[] file = decodeFile(fileBase64, fileType);
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("name", name.trim());
        fields.put("description", description == null ? "" : description.trim());
        fields.put("tags", tags.trim());
        return discordApiClient.multipart(
                "POST",
                "/guilds/" + resolvedGuildId + "/stickers",
                Map.of(),
                fields,
                Map.of("file", file),
                reason).body();
    }

    @Tool(name = "edit_guild_sticker", description = "Edit a server sticker")
    public String editGuildSticker(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord sticker ID") String stickerId,
            @ToolParam(description = "Sticker name, 2-30 characters", required = false) String name,
            @ToolParam(description = "Sticker description, blank to clear, or 2-100 characters", required = false) String description,
            @ToolParam(description = "Sticker tags, up to 200 characters", required = false) String tags,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedStickerId = requireSnowflake(stickerId, "stickerId");
        Map<String, Object> payload = new LinkedHashMap<>();
        if (name != null && !name.isBlank()) {
            validateName(name, 2, 30, "name");
            payload.put("name", name.trim());
        }
        if (description != null) {
            validateDescription(description);
            payload.put("description", description.isBlank() ? null : description.trim());
        }
        if (tags != null && !tags.isBlank()) {
            validateTags(tags);
            payload.put("tags", tags.trim());
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one sticker field must be provided");
        }
        return discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/stickers/" + resolvedStickerId, Map.of(), payload, reason).body();
    }

    @Tool(name = "delete_guild_sticker", description = "Delete a server sticker")
    public String deleteGuildSticker(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord sticker ID") String stickerId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedStickerId = requireSnowflake(stickerId, "stickerId");
        discordApiClient.request("DELETE", "/guilds/" + resolvedGuildId + "/stickers/" + resolvedStickerId, Map.of(), null, reason);
        return "Deleted sticker " + resolvedStickerId + ".";
    }

    private byte[] decodeFile(String fileBase64, String fileType) {
        require(fileBase64, "fileBase64");
        require(fileType, "fileType");
        String normalizedType = fileType.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\.", "");
        if (!ALLOWED_FILE_TYPES.contains(normalizedType)) {
            throw new IllegalArgumentException("fileType must be png, apng, gif, json, or lottie");
        }
        String base64 = fileBase64.trim();
        int comma = base64.indexOf(',');
        if (base64.startsWith("data:") && comma >= 0) {
            base64 = base64.substring(comma + 1);
        }
        byte[] file;
        try {
            file = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("fileBase64 must be valid base64");
        }
        if (file.length == 0) {
            throw new IllegalArgumentException("fileBase64 cannot be empty");
        }
        if (file.length > MAX_STICKER_BYTES) {
            throw new IllegalArgumentException("sticker file must be 512 KiB or smaller");
        }
        return file;
    }

    private void validateName(String value, int min, int max, String fieldName) {
        require(value, fieldName);
        int length = value.trim().length();
        if (length < min || length > max) {
            throw new IllegalArgumentException(fieldName + " must be between " + min + " and " + max + " characters");
        }
    }

    private void validateDescription(String description) {
        if (description == null || description.isBlank()) {
            return;
        }
        int length = description.trim().length();
        if (length < 2 || length > 100) {
            throw new IllegalArgumentException("description must be empty or between 2 and 100 characters");
        }
    }

    private void validateTags(String tags) {
        require(tags, "tags");
        if (tags.trim().length() > 200) {
            throw new IllegalArgumentException("tags must be 200 characters or fewer");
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
    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
