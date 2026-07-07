package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class SoundboardService {
    private static final int MAX_SOUND_BYTES = 512 * 1024;
    private static final Pattern SOUND_DATA_URI = Pattern.compile("^data:audio/(?:mpeg|mp3|ogg);base64,.+", Pattern.CASE_INSENSITIVE);

    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public SoundboardService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "send_soundboard_sound", description = "Send a soundboard sound to a voice channel")
    public String sendSoundboardSound(
            @ToolParam(description = "Discord voice channel ID") String channelId,
            @ToolParam(description = "Discord soundboard sound ID") String soundId,
            @ToolParam(description = "Source server ID for external sounds", required = false) String sourceGuildId) {
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        String resolvedSoundId = requireSnowflake(soundId, "soundId");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sound_id", resolvedSoundId);
        if (sourceGuildId != null && !sourceGuildId.isBlank()) {
            payload.put("source_guild_id", requireSnowflake(sourceGuildId, "sourceGuildId"));
        }
        return discordApiClient.request("POST", "/channels/" + resolvedChannelId + "/send-soundboard-sound", Map.of(), payload, null).body();
    }

    @Tool(name = "list_default_soundboard_sounds", description = "List default Discord soundboard sounds")
    public String listDefaultSoundboardSounds() {
        return discordApiClient.request("GET", "/soundboard-default-sounds", Map.of(), null, null).body();
    }

    @Tool(name = "list_guild_soundboard_sounds", description = "List soundboard sounds in a Discord server")
    public String listGuildSoundboardSounds(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/soundboard-sounds", Map.of(), null, null).body();
    }

    @Tool(name = "get_guild_soundboard_sound", description = "Get a server soundboard sound")
    public String getGuildSoundboardSound(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord soundboard sound ID") String soundId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedSoundId = requireSnowflake(soundId, "soundId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/soundboard-sounds/" + resolvedSoundId, Map.of(), null, null).body();
    }

    @Tool(name = "create_guild_soundboard_sound", description = "Create a server soundboard sound from a data URI")
    public String createGuildSoundboardSound(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Sound name, 2-32 characters") String name,
            @ToolParam(description = "Data URI containing base64 MP3 or Ogg audio") String soundDataUri,
            @ToolParam(description = "Volume from 0 to 1", required = false) String volume,
            @ToolParam(description = "Custom emoji ID, blank to omit", required = false) String emojiId,
            @ToolParam(description = "Standard emoji name, blank to omit", required = false) String emojiName,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putName(payload, name);
        validateSoundDataUri(soundDataUri);
        payload.put("sound", soundDataUri.trim());
        putVolume(payload, volume);
        putNullableSnowflake(payload, "emoji_id", emojiId);
        putNullableString(payload, "emoji_name", emojiName);
        return discordApiClient.request("POST", "/guilds/" + resolvedGuildId + "/soundboard-sounds", Map.of(), payload, reason).body();
    }

    @Tool(name = "edit_guild_soundboard_sound", description = "Edit a server soundboard sound")
    public String editGuildSoundboardSound(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord soundboard sound ID") String soundId,
            @ToolParam(description = "Sound name, 2-32 characters", required = false) String name,
            @ToolParam(description = "Volume from 0 to 1", required = false) String volume,
            @ToolParam(description = "Custom emoji ID, blank to clear", required = false) String emojiId,
            @ToolParam(description = "Standard emoji name, blank to clear", required = false) String emojiName,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedSoundId = requireSnowflake(soundId, "soundId");
        Map<String, Object> payload = new LinkedHashMap<>();
        if (name != null && !name.isBlank()) {
            putName(payload, name);
        }
        putVolume(payload, volume);
        if (emojiId != null) {
            putNullableSnowflake(payload, "emoji_id", emojiId);
        }
        if (emojiName != null) {
            putNullableString(payload, "emoji_name", emojiName);
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one soundboard sound field must be provided");
        }
        return discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/soundboard-sounds/" + resolvedSoundId, Map.of(), payload, reason).body();
    }

    @Tool(name = "delete_guild_soundboard_sound", description = "Delete a server soundboard sound")
    public String deleteGuildSoundboardSound(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Discord soundboard sound ID") String soundId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        String resolvedSoundId = requireSnowflake(soundId, "soundId");
        discordApiClient.request("DELETE", "/guilds/" + resolvedGuildId + "/soundboard-sounds/" + resolvedSoundId, Map.of(), null, reason);
        return "Deleted soundboard sound " + resolvedSoundId + ".";
    }

    private void putName(Map<String, Object> payload, String name) {
        require(name, "name");
        int length = name.trim().length();
        if (length < 2 || length > 32) {
            throw new IllegalArgumentException("name must be between 2 and 32 characters");
        }
        payload.put("name", name.trim());
    }

    private void putVolume(Map<String, Object> payload, String volume) {
        if (volume == null || volume.isBlank()) {
            return;
        }
        double parsed = Double.parseDouble(volume.trim());
        if (parsed < 0.0 || parsed > 1.0) {
            throw new IllegalArgumentException("volume must be between 0 and 1");
        }
        payload.put("volume", parsed);
    }

    private void validateSoundDataUri(String soundDataUri) {
        require(soundDataUri, "soundDataUri");
        String trimmed = soundDataUri.trim();
        if (!SOUND_DATA_URI.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("soundDataUri must be a base64 MP3 or Ogg data URI");
        }
        String base64 = trimmed.substring(trimmed.indexOf(',') + 1);
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("soundDataUri must contain valid base64 audio");
        }
        if (decoded.length == 0) {
            throw new IllegalArgumentException("soundDataUri cannot be empty");
        }
        if (decoded.length > MAX_SOUND_BYTES) {
            throw new IllegalArgumentException("soundboard sound file must be 512 KiB or smaller");
        }
    }

    private void putNullableSnowflake(Map<String, Object> payload, String key, String value) {
        if (value == null) {
            return;
        }
        if (value.isBlank()) {
            payload.put(key, null);
            return;
        }
        payload.put(key, requireSnowflake(value, key));
    }

    private void putNullableString(Map<String, Object> payload, String key, String value) {
        if (value == null) {
            return;
        }
        payload.put(key, value.isBlank() ? null : value.trim());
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
