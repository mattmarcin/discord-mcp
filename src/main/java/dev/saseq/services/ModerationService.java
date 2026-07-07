package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;
import dev.saseq.services.support.GuildResolver;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.exceptions.HierarchyException;
import net.dv8tion.jda.api.exceptions.InsufficientPermissionException;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
public class ModerationService {

    private final JDA jda;
    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    @Value("${DISCORD_GUILD_ID:}")
    private String defaultGuildId;

    public ModerationService(JDA jda, DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.jda = jda;
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    private String resolveGuildId(String guildId) {
        if ((guildId == null || guildId.isEmpty()) && defaultGuildId != null && !defaultGuildId.isEmpty()) {
            return defaultGuildId;
        }
        return guildId;
    }

    private Guild getGuild(String guildId) {
        guildId = resolveGuildId(guildId);
        if (guildId == null || guildId.isEmpty()) {
            throw new IllegalArgumentException("guildId cannot be null");
        }
        Guild guild = jda.getGuildById(guildId);
        if (guild == null) {
            throw new IllegalArgumentException("Discord server not found by guildId");
        }
        return guild;
    }

    private Member retrieveMember(Guild guild, String userId) {
        if (userId == null || userId.isEmpty()) {
            throw new IllegalArgumentException("userId cannot be null");
        }
        try {
            return guild.retrieveMemberById(userId).complete();
        } catch (ErrorResponseException e) {
            throw new IllegalArgumentException("User not found in this server by userId");
        }
    }

    @Tool(name = "kick_member", description = "Kicks a member from the server. The user can rejoin with a new invite.")
    public String kickMember(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the user to kick") String userId,
            @ToolParam(description = "Reason for kicking (visible in audit log)", required = false) String reason) {

        Guild guild = getGuild(guildId);
        Member member = retrieveMember(guild, userId);

        try {
            guild.kick(member).reason(reason).complete();
            return String.format("Successfully kicked user **%s** (ID: %s).%s",
                    member.getUser().getName(), userId,
                    reason != null ? " Reason: " + reason : "");
        } catch (HierarchyException e) {
            throw new IllegalArgumentException("Cannot kick this user - they have a higher or equal role than the bot");
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to kick members");
        }
    }

    @Tool(name = "ban_member", description = "Bans a user from the server, preventing them from rejoining. Optionally deletes their recent messages.")
    public String banMember(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the user to ban") String userId,
            @ToolParam(description = "Duration in seconds for which to delete the user's messages (max 604800 = 7 days). 0 = no deletion.", required = false) String deleteMessageSeconds,
            @ToolParam(description = "Reason for the ban (visible in audit log)", required = false) String reason) {

        Guild guild = getGuild(guildId);
        if (userId == null || userId.isEmpty()) {
            throw new IllegalArgumentException("userId cannot be null");
        }

        int deleteSeconds = 0;
        if (deleteMessageSeconds != null && !deleteMessageSeconds.isEmpty()) {
            deleteSeconds = Integer.parseInt(deleteMessageSeconds);
            if (deleteSeconds < 0 || deleteSeconds > 604800) {
                throw new IllegalArgumentException("deleteMessageSeconds must be between 0 and 604800 (7 days)");
            }
        }

        try {
            guild.ban(UserSnowflake.fromId(userId), deleteSeconds, TimeUnit.SECONDS)
                    .reason(reason).complete();
            return String.format("Successfully banned user ID **%s**.%s",
                    userId, reason != null ? " Reason: " + reason : "");
        } catch (HierarchyException e) {
            throw new IllegalArgumentException("Cannot ban this user - they have a higher or equal role than the bot");
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to ban members");
        }
    }

    @Tool(name = "unban_member", description = "Removes a ban from a user, allowing them to rejoin the server.")
    public String unbanMember(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the user to unban") String userId,
            @ToolParam(description = "Reason for removing the ban (visible in audit log)", required = false) String reason) {

        Guild guild = getGuild(guildId);
        if (userId == null || userId.isEmpty()) {
            throw new IllegalArgumentException("userId cannot be null");
        }

        try {
            guild.unban(UserSnowflake.fromId(userId)).reason(reason).complete();
            return String.format("Successfully unbanned user ID **%s**.%s",
                    userId, reason != null ? " Reason: " + reason : "");
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to unban members");
        } catch (ErrorResponseException e) {
            throw new IllegalArgumentException("User is not banned or could not be found");
        }
    }

    @Tool(name = "timeout_member", description = "Disables communication for a member for a specified duration (Timeout/Mute). Max 28 days.")
    public String timeoutMember(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the member to timeout") String userId,
            @ToolParam(description = "Duration of the timeout in seconds (max 2419200 = 28 days)") String durationSeconds,
            @ToolParam(description = "Reason for the timeout (visible in audit log)", required = false) String reason) {

        Guild guild = getGuild(guildId);
        Member member = retrieveMember(guild, userId);

        if (durationSeconds == null || durationSeconds.isEmpty()) {
            throw new IllegalArgumentException("durationSeconds cannot be null");
        }
        long duration = Long.parseLong(durationSeconds);
        if (duration <= 0 || duration > 2419200) {
            throw new IllegalArgumentException("durationSeconds must be between 1 and 2419200 (28 days)");
        }

        try {
            guild.timeoutFor(member, Duration.ofSeconds(duration)).reason(reason).complete();
            return String.format("Successfully timed out user **%s** (ID: %s) for %d seconds.%s",
                    member.getUser().getName(), userId, duration,
                    reason != null ? " Reason: " + reason : "");
        } catch (HierarchyException e) {
            throw new IllegalArgumentException("Cannot timeout this user - they have a higher or equal role than the bot");
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to timeout members");
        }
    }

    @Tool(name = "remove_timeout", description = "Removes a timeout (unmute) from a member before it expires.")
    public String removeTimeout(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the member to remove timeout from") String userId,
            @ToolParam(description = "Reason for removing the timeout (visible in audit log)", required = false) String reason) {

        Guild guild = getGuild(guildId);
        Member member = retrieveMember(guild, userId);

        try {
            guild.removeTimeout(member).reason(reason).complete();
            return String.format("Successfully removed timeout from user **%s** (ID: %s).%s",
                    member.getUser().getName(), userId,
                    reason != null ? " Reason: " + reason : "");
        } catch (HierarchyException e) {
            throw new IllegalArgumentException("Cannot remove timeout - user has a higher or equal role than the bot");
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to moderate members");
        }
    }

    @Tool(name = "set_nickname", description = "Changes a member's nickname on the server. Pass empty or null nick to reset to original username.")
    public String setNickname(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the user") String userId,
            @ToolParam(description = "New nickname. Empty or null to reset to original username.", required = false) String nick,
            @ToolParam(description = "Reason for the nickname change (visible in audit log)", required = false) String reason) {

        Guild guild = getGuild(guildId);
        Member member = retrieveMember(guild, userId);

        String effectiveNick = (nick == null || nick.isEmpty()) ? null : nick;

        try {
            guild.modifyNickname(member, effectiveNick).reason(reason).complete();
            return String.format("Successfully %s nickname of user **%s** (ID: %s).%s",
                    effectiveNick == null ? "reset" : "set",
                    member.getUser().getName(), userId,
                    reason != null ? " Reason: " + reason : "");
        } catch (HierarchyException e) {
            throw new IllegalArgumentException("Cannot change nickname - user has a higher or equal role than the bot");
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to change nicknames");
        }
    }

    @Tool(name = "get_bans", description = "Returns a list of banned users on the server with ban reasons.")
    public String getBans(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Maximum number of results to return (default 50)", required = false) String limit) {

        Guild guild = getGuild(guildId);

        int maxResults = 50;
        if (limit != null && !limit.isEmpty()) {
            maxResults = Integer.parseInt(limit);
            if (maxResults <= 0) {
                throw new IllegalArgumentException("limit must be a positive integer");
            }
        }

        try {
            List<Guild.Ban> bans = guild.retrieveBanList().complete();

            if (bans.isEmpty()) {
                return "No banned users found on this server.";
            }

            List<Guild.Ban> limited = bans.stream().limit(maxResults).toList();

            return "Retrieved " + limited.size() + " of " + bans.size() + " bans:\n" +
                    limited.stream()
                            .map(ban -> String.format("- **%s** (ID: %s) — Reason: %s",
                                    ban.getUser().getName(),
                                    ban.getUser().getId(),
                                    ban.getReason() != null ? ban.getReason() : "No reason provided"))
                            .collect(Collectors.joining("\n"));
        } catch (InsufficientPermissionException e) {
            throw new IllegalArgumentException("Bot lacks permission to view ban list");
        }
    }

    @Tool(name = "get_ban", description = "Get a single ban by user ID")
    public String getBan(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "User ID") String userId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        require(userId, "userId");
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/bans/" + userId.trim(), Map.of(), null, null).body();
    }

    @Tool(name = "bulk_ban", description = "Bulk ban up to 200 users after explicit confirmation")
    public String bulkBan(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Comma-separated or newline-separated user IDs") String userIds,
            @ToolParam(description = "Duration in seconds for which to delete messages", required = false) String deleteMessageSeconds,
            @ToolParam(description = "Reason for audit log", required = false) String reason,
            @ToolParam(description = "Must be exactly CONFIRM") String confirm) {
        if (!"CONFIRM".equals(confirm)) {
            throw new IllegalArgumentException("bulk_ban requires confirm to be exactly CONFIRM");
        }
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        List<String> parsedUserIds = parseDelimited(userIds);
        if (parsedUserIds.isEmpty()) {
            throw new IllegalArgumentException("userIds cannot be empty");
        }
        if (parsedUserIds.size() > 200) {
            throw new IllegalArgumentException("bulk_ban supports at most 200 user IDs");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("user_ids", parsedUserIds);
        if (deleteMessageSeconds != null && !deleteMessageSeconds.isBlank()) {
            int seconds = Integer.parseInt(deleteMessageSeconds.trim());
            if (seconds < 0 || seconds > 604800) {
                throw new IllegalArgumentException("deleteMessageSeconds must be between 0 and 604800");
            }
            payload.put("delete_message_seconds", seconds);
        }
        DiscordApiResponse response = discordApiClient.request("POST", "/guilds/" + resolvedGuildId + "/bulk-ban", Map.of(), payload, reason);
        return "Bulk ban requested for " + parsedUserIds.size() + " users in guild " + resolvedGuildId + ":\n" + response.body();
    }

    @Tool(name = "get_prune_count", description = "Preview how many members would be pruned")
    public String getPruneCount(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Number of inactive days", required = false) String days,
            @ToolParam(description = "Comma-separated role IDs to include", required = false) String includeRoles) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, String> query = pruneQuery(days, includeRoles);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/prune", query, null, null).body();
    }

    @Tool(name = "begin_prune", description = "Begin a guild prune after explicit confirmation")
    public String beginPrune(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Number of inactive days", required = false) String days,
            @ToolParam(description = "Whether Discord should compute the prune count", required = false) String computePruneCount,
            @ToolParam(description = "Comma-separated role IDs to include", required = false) String includeRoles,
            @ToolParam(description = "Reason for audit log", required = false) String reason,
            @ToolParam(description = "Must be exactly CONFIRM") String confirm) {
        if (!"CONFIRM".equals(confirm)) {
            throw new IllegalArgumentException("begin_prune requires confirm to be exactly CONFIRM");
        }
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = prunePayload(days, computePruneCount, includeRoles);
        DiscordApiResponse response = discordApiClient.request("POST", "/guilds/" + resolvedGuildId + "/prune", Map.of(), payload, reason);
        return "Started guild prune for " + resolvedGuildId + ":\n" + response.body();
    }

    private Map<String, String> pruneQuery(String days, String includeRoles) {
        Map<String, String> query = new LinkedHashMap<>();
        Integer parsedDays = parsePruneDays(days);
        if (parsedDays != null) {
            query.put("days", String.valueOf(parsedDays));
        }
        List<String> roleIds = parseDelimited(includeRoles);
        if (!roleIds.isEmpty()) {
            query.put("include_roles", String.join(",", roleIds));
        }
        return query;
    }

    private Map<String, Object> prunePayload(String days, String computePruneCount, String includeRoles) {
        Map<String, Object> payload = new LinkedHashMap<>();
        Integer parsedDays = parsePruneDays(days);
        if (parsedDays != null) {
            payload.put("days", parsedDays);
        }
        if (computePruneCount != null && !computePruneCount.isBlank()) {
            payload.put("compute_prune_count", parseBoolean(computePruneCount, "computePruneCount"));
        }
        List<String> roleIds = parseDelimited(includeRoles);
        if (!roleIds.isEmpty()) {
            payload.put("include_roles", roleIds);
        }
        return payload;
    }

    private Integer parsePruneDays(String days) {
        if (days == null || days.isBlank()) {
            return null;
        }
        int parsedDays = Integer.parseInt(days.trim());
        if (parsedDays < 1 || parsedDays > 30) {
            throw new IllegalArgumentException("days must be between 1 and 30");
        }
        return parsedDays;
    }

    private List<String> parseDelimited(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String part : value.split("[,\\r\\n]+")) {
            if (!part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values;
    }

    private Boolean parseBoolean(String value, String name) {
        String normalized = value.trim().toLowerCase();
        if (normalized.equals("true")) {
            return true;
        }
        if (normalized.equals("false")) {
            return false;
        }
        throw new IllegalArgumentException(name + " must be true or false");
    }

    private void require(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
    }
}
