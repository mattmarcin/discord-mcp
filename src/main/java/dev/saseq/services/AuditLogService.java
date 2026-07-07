package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AuditLogService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public AuditLogService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "get_guild_audit_log", description = "Read guild audit log entries with Discord-supported filters")
    public String getGuildAuditLog(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Filter by user ID", required = false) String userId,
            @ToolParam(description = "Filter by audit log action type integer", required = false) String actionType,
            @ToolParam(description = "Entry ID to read entries before", required = false) String before,
            @ToolParam(description = "Entry ID to read entries after", required = false) String after,
            @ToolParam(description = "Maximum entries to return", required = false) String limit) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, String> query = new LinkedHashMap<>();
        put(query, "user_id", userId);
        put(query, "action_type", actionType);
        put(query, "before", before);
        put(query, "after", after);
        put(query, "limit", limit);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/audit-logs", query, null, null).body();
    }

    private void put(Map<String, String> query, String key, String value) {
        if (value != null && !value.isBlank()) {
            query.put(key, value.trim());
        }
    }
}
