package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class GuildTemplateService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public GuildTemplateService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "get_guild_template", description = "Get a Discord guild template by code")
    public String getGuildTemplate(@ToolParam(description = "Template code") String templateCode) {
        require(templateCode, "templateCode");
        return discordApiClient.request("GET", "/guilds/templates/" + templateCode.trim(), Map.of(), null, null).body();
    }

    @Tool(name = "list_guild_templates", description = "List templates for a Discord server")
    public String listGuildTemplates(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/templates", Map.of(), null, null).body();
    }

    @Tool(name = "create_guild_template", description = "Create a guild template")
    public String createGuildTemplate(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Template name, 1-100 characters") String name,
            @ToolParam(description = "Template description, up to 120 characters", required = false) String description) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        Map<String, Object> payload = new LinkedHashMap<>();
        putName(payload, name);
        putDescription(payload, description, false);
        return discordApiClient.request("POST", "/guilds/" + resolvedGuildId + "/templates", Map.of(), payload, null).body();
    }

    @Tool(name = "sync_guild_template", description = "Sync a guild template to the current server state")
    public String syncGuildTemplate(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Template code") String templateCode) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        require(templateCode, "templateCode");
        return discordApiClient.request("PUT", "/guilds/" + resolvedGuildId + "/templates/" + templateCode.trim(), Map.of(), null, null).body();
    }

    @Tool(name = "edit_guild_template", description = "Edit a guild template")
    public String editGuildTemplate(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Template code") String templateCode,
            @ToolParam(description = "Template name, 1-100 characters", required = false) String name,
            @ToolParam(description = "Template description, blank to clear, up to 120 characters", required = false) String description) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        require(templateCode, "templateCode");
        Map<String, Object> payload = new LinkedHashMap<>();
        if (name != null && !name.isBlank()) {
            putName(payload, name);
        }
        if (description != null) {
            putDescription(payload, description, true);
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one template field must be provided");
        }
        return discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/templates/" + templateCode.trim(), Map.of(), payload, null).body();
    }

    @Tool(name = "delete_guild_template", description = "Delete a guild template")
    public String deleteGuildTemplate(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Template code") String templateCode) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        require(templateCode, "templateCode");
        return discordApiClient.request("DELETE", "/guilds/" + resolvedGuildId + "/templates/" + templateCode.trim(), Map.of(), null, null).body();
    }

    private void putName(Map<String, Object> payload, String name) {
        require(name, "name");
        int length = name.trim().length();
        if (length < 1 || length > 100) {
            throw new IllegalArgumentException("name must be between 1 and 100 characters");
        }
        payload.put("name", name.trim());
    }

    private void putDescription(Map<String, Object> payload, String description, boolean nullable) {
        if (description == null) {
            return;
        }
        if (description.isBlank()) {
            payload.put("description", nullable ? null : "");
            return;
        }
        if (description.trim().length() > 120) {
            throw new IllegalArgumentException("description must be 120 characters or fewer");
        }
        payload.put("description", description.trim());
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
