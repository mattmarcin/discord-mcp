package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class IntegrationService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public IntegrationService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "list_guild_integrations", description = "List integrations configured for a guild")
    public String listGuildIntegrations(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/integrations", Map.of(), null, null).body();
    }

    @Tool(name = "delete_guild_integration", description = "Delete a guild integration")
    public String deleteGuildIntegration(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Integration ID") String integrationId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        if (integrationId == null || integrationId.isBlank()) {
            throw new IllegalArgumentException("integrationId cannot be null");
        }
        discordApiClient.request("DELETE", "/guilds/" + resolvedGuildId + "/integrations/" + integrationId.trim(), Map.of(), null, reason);
        return "Deleted integration " + integrationId.trim() + " from guild " + resolvedGuildId + ".";
    }
}
