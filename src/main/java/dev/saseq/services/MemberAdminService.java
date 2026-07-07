package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

@Service
public class MemberAdminService {
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public MemberAdminService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "get_member", description = "Get a guild member by user ID")
    public String getMember(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "User ID") String userId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        require(userId, "userId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/members/" + userId.trim(), Map.of(), null, null).body();
    }

    @Tool(name = "list_members", description = "List guild members with Discord pagination")
    public String listMembers(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Maximum members to return", required = false) String limit,
            @ToolParam(description = "Return members after this user ID", required = false) String after) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, String> query = new LinkedHashMap<>();
        put(query, "limit", limit);
        put(query, "after", after);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/members", query, null, null).body();
    }

    @Tool(name = "search_members", description = "Search guild members by username or nickname")
    public String searchMembers(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Search query") String queryText,
            @ToolParam(description = "Maximum members to return", required = false) String limit) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        require(queryText, "query");
        Map<String, String> query = new LinkedHashMap<>();
        query.put("query", queryText.trim());
        put(query, "limit", limit);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/members/search", query, null, null).body();
    }

    @Tool(name = "get_role_member_counts", description = "Get complete Discord role member counts for a guild")
    public String getRoleMemberCounts(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Optional comma-separated role IDs to include", required = false) String roleIds) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        JsonNode countsJson = discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/roles/member-counts", Map.of(), null, null).jsonBody();
        if (countsJson == null || !countsJson.isObject()) {
            throw new IllegalArgumentException("Discord role member count response was not an object");
        }

        Map<String, Long> counts = new TreeMap<>();
        java.util.List<String> requestedRoleIds = parseDelimited(roleIds);
        if (requestedRoleIds.isEmpty()) {
            countsJson.properties().forEach(entry -> counts.put(entry.getKey(), entry.getValue().asLong()));
        } else {
            for (String roleId : requestedRoleIds) {
                counts.put(roleId, countsJson.path(roleId).asLong(0));
            }
        }

        if (counts.isEmpty()) {
            return "No role member counts returned by Discord.";
        }
        StringBuilder builder = new StringBuilder("Role member counts:");
        counts.forEach((roleId, count) -> builder.append("\n- ").append(roleId).append(": ").append(count));
        return builder.toString();
    }

    private void put(Map<String, String> query, String key, String value) {
        if (value != null && !value.isBlank()) {
            query.put(key, value.trim());
        }
    }

    private java.util.List<String> parseDelimited(String value) {
        if (value == null || value.isBlank()) {
            return java.util.List.of();
        }
        return java.util.List.of(value.split("[,\\r\\n]+"))
                .stream()
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .toList();
    }

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
