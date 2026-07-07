package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WelcomeScreenService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;
    private final ObjectMapper objectMapper;

    public WelcomeScreenService(DiscordApiClient discordApiClient, GuildResolver guildResolver, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "get_welcome_screen", description = "Get the guild welcome screen configuration")
    public String getWelcomeScreen(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/welcome-screen", Map.of(), null, null).body();
    }

    @Tool(name = "modify_welcome_screen", description = "Modify the guild welcome screen configuration")
    public String modifyWelcomeScreen(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Whether the welcome screen is enabled", required = false) String enabled,
            @ToolParam(description = "Welcome channel entries as JSON array", required = false) String welcomeChannelsJson,
            @ToolParam(description = "Welcome screen description", required = false) String description,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = new LinkedHashMap<>();
        putBoolean(payload, "enabled", enabled);
        if (welcomeChannelsJson != null) {
            payload.put("welcome_channels", parseWelcomeChannels(welcomeChannelsJson));
        }
        if (description != null) {
            payload.put("description", description.isBlank() ? null : description);
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one welcome screen setting must be provided");
        }
        DiscordApiResponse response = discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/welcome-screen", Map.of(), payload, reason);
        return "Updated welcome screen for " + resolvedGuildId + ":\n" + response.body();
    }

    private List<Map<String, Object>> parseWelcomeChannels(String welcomeChannelsJson) {
        if (welcomeChannelsJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(welcomeChannelsJson, new TypeReference<>() {
            });
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("welcomeChannelsJson must be a JSON array of welcome channel objects");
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
}
