package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Invite;
import net.dv8tion.jda.api.entities.channel.attribute.IInviteContainer;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InviteService {

    private final JDA jda;
    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    @Value("${DISCORD_GUILD_ID:}")
    private String defaultGuildId;

    public InviteService(JDA jda, DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.jda = jda;
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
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

    private String extractInviteCode(String input) {
        if (input == null || input.isEmpty()) {
            throw new IllegalArgumentException("invite_code cannot be null");
        }
        return input
                .replace("https://discord.gg/", "")
                .replace("http://discord.gg/", "")
                .replace("https://discord.com/invite/", "")
                .replace("http://discord.com/invite/", "")
                .trim();
    }

    @Tool(name = "create_invite", description = "Create a new invite link for a specific channel")
    public String createInvite(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the channel the invite directs to") String channelId,
            @ToolParam(description = "Duration in seconds before expiry (0 = never, default 86400 = 24h)", required = false) String maxAge,
            @ToolParam(description = "Max number of uses (0 = unlimited, default 0)", required = false) String maxUses,
            @ToolParam(description = "Whether members get temporary membership (kicked when disconnected unless role assigned)", required = false) String temporary,
            @ToolParam(description = "Force creation of a new unique invite code", required = false) String unique) {

        Guild guild = getGuild(guildId);
        if (channelId == null || channelId.isEmpty()) {
            throw new IllegalArgumentException("channelId cannot be null");
        }
        GuildChannel channel = guild.getGuildChannelById(channelId);
        if (channel == null) {
            throw new IllegalArgumentException("Channel not found by channelId");
        }
        if (!(channel instanceof IInviteContainer inviteChannel)) {
            throw new IllegalArgumentException("This channel type does not support invites");
        }

        var action = inviteChannel.createInvite();
        if (maxAge != null && !maxAge.isEmpty()) action.setMaxAge(Integer.parseInt(maxAge));
        if (maxUses != null && !maxUses.isEmpty()) action.setMaxUses(Integer.parseInt(maxUses));
        if (temporary != null && !temporary.isEmpty()) action.setTemporary(Boolean.parseBoolean(temporary));
        if (unique != null && !unique.isEmpty()) action.setUnique(Boolean.parseBoolean(unique));

        Invite invite = action.complete();
        return "Created invite: https://discord.gg/" + invite.getCode() +
                "\n  • Channel: " + channel.getName() + " (ID: " + channelId + ")" +
                "\n  • Max Age: " + (invite.getMaxAge() == 0 ? "Never expires" : invite.getMaxAge() + "s") +
                "\n  • Max Uses: " + (invite.getMaxUses() == 0 ? "Unlimited" : invite.getMaxUses()) +
                "\n  • Temporary: " + invite.isTemporary();
    }

    @Tool(name = "create_role_granting_invite", description = "Create an invite that grants one or more roles when Discord permits role-granting invites")
    public String createRoleGrantingInvite(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the channel the invite directs to") String channelId,
            @ToolParam(description = "Comma-separated or newline-separated role IDs to grant") String roleIds,
            @ToolParam(description = "Duration in seconds before expiry", required = false) String maxAge,
            @ToolParam(description = "Max number of uses", required = false) String maxUses,
            @ToolParam(description = "Whether members get temporary membership", required = false) String temporary,
            @ToolParam(description = "Force creation of a unique invite code", required = false) String unique,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = validateChannelId(channelId);
        List<String> parsedRoleIds = parseDelimitedSnowflakes(roleIds, "roleIds");
        if (parsedRoleIds.isEmpty()) {
            throw new IllegalArgumentException("roleIds cannot be empty");
        }
        Map<String, Object> payload = buildInvitePayload(maxAge, maxUses, temporary, unique);
        payload.put("role_ids", parsedRoleIds);
        DiscordApiResponse response = discordApiClient.request("POST", "/channels/" + resolvedChannelId + "/invites", Map.of(), payload, reason);
        return "Created role-granting invite for channel " + resolvedChannelId + ":\n" + response.body();
    }

    @Tool(name = "create_targeted_invite", description = "Create a targeted invite for a provided CSV list of user IDs when Discord permits targeted community invites")
    public String createTargetedInvite(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ID of the channel the invite directs to") String channelId,
            @ToolParam(description = "Comma-separated or newline-separated user IDs") String userIds,
            @ToolParam(description = "Duration in seconds before expiry", required = false) String maxAge,
            @ToolParam(description = "Max number of uses", required = false) String maxUses,
            @ToolParam(description = "Whether members get temporary membership", required = false) String temporary,
            @ToolParam(description = "Force creation of a unique invite code", required = false) String unique,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = validateChannelId(channelId);
        List<String> parsedUserIds = parseDelimitedSnowflakes(userIds, "userIds");
        if (parsedUserIds.isEmpty()) {
            throw new IllegalArgumentException("userIds cannot be empty");
        }
        Map<String, Object> payload = buildInvitePayload(maxAge, maxUses, temporary, unique);
        Map<String, String> fields = Map.of("payload_json", toJson(payload));
        Map<String, byte[]> files = Map.of("target_users_file", buildUserCsv(parsedUserIds).getBytes(StandardCharsets.UTF_8));
        DiscordApiResponse response = discordApiClient.multipart("POST", "/channels/" + resolvedChannelId + "/invites", Map.of(), fields, files, reason);
        return "Created targeted invite for channel " + resolvedChannelId + ":\n" + response.body();
    }

    @Tool(name = "list_invites", description = "List all active invites on the server with their statistics")
    public String listInvites(
            @ToolParam(description = "Discord server ID", required = false) String guildId) {

        Guild guild = getGuild(guildId);
        List<Invite> invites = guild.retrieveInvites().complete();

        if (invites.isEmpty()) {
            return "No active invites found on this server.";
        }

        return "Retrieved " + invites.size() + " active invites:\n" +
                invites.stream()
                        .map(inv -> {
                            StringBuilder sb = new StringBuilder();
                            sb.append("- **").append(inv.getCode()).append("** (https://discord.gg/").append(inv.getCode()).append(")\n");
                            if (inv.getChannel() != null) {
                                sb.append("  • Channel: ").append(inv.getChannel().getName()).append(" (ID: ").append(inv.getChannel().getId()).append(")\n");
                            }
                            if (inv.getInviter() != null) {
                                sb.append("  • Created by: ").append(inv.getInviter().getName()).append(" (ID: ").append(inv.getInviter().getId()).append(")\n");
                            }
                            sb.append("  • Uses: ").append(inv.getUses());
                            sb.append(" | Max Uses: ").append(inv.getMaxUses() == 0 ? "Unlimited" : inv.getMaxUses());
                            sb.append(" | Max Age: ").append(inv.getMaxAge() == 0 ? "Never" : inv.getMaxAge() + "s");
                            sb.append(" | Temporary: ").append(inv.isTemporary());
                            return sb.toString();
                        })
                        .collect(Collectors.joining("\n"));
    }

    @Tool(name = "delete_invite", description = "Delete (revoke) an invite so the link stops working")
    public String deleteInvite(
            @ToolParam(description = "Invite code or full URL (e.g. 'ABCde' or 'https://discord.gg/ABCde')") String inviteCode) {

        String code = extractInviteCode(inviteCode);
        Invite invite = Invite.resolve(jda, code).complete();
        invite.delete().complete();
        return "Successfully deleted invite: " + code;
    }

    @Tool(name = "get_invite_details", description = "Get details about a specific invite (works for any public invite)")
    public String getInviteDetails(
            @ToolParam(description = "Invite code or full URL (e.g. 'ABCde' or 'https://discord.gg/ABCde')") String inviteCode,
            @ToolParam(description = "Whether to include approximate member counts (default true)", required = false) String withCounts) {

        String code = extractInviteCode(inviteCode);
        boolean counts = withCounts == null || withCounts.isEmpty() || Boolean.parseBoolean(withCounts);

        Invite invite = Invite.resolve(jda, code, counts).complete();

        StringBuilder sb = new StringBuilder();
        sb.append("Invite: **").append(invite.getCode()).append("** (https://discord.gg/").append(invite.getCode()).append(")\n");
        if (invite.getGuild() != null) {
            sb.append("  • Server: ").append(invite.getGuild().getName()).append(" (ID: ").append(invite.getGuild().getId()).append(")\n");
        }
        if (invite.getChannel() != null) {
            sb.append("  • Channel: ").append(invite.getChannel().getName()).append(" (ID: ").append(invite.getChannel().getId()).append(")\n");
        }
        if (invite.getInviter() != null) {
            sb.append("  • Created by: ").append(invite.getInviter().getName()).append(" (ID: ").append(invite.getInviter().getId()).append(")\n");
        }
        if (counts) {
            sb.append("  • Members Online: ").append(invite.getGuild() != null ? invite.getGuild().getOnlineCount() : "N/A");
            sb.append(" | Total Members: ").append(invite.getGuild() != null ? invite.getGuild().getMemberCount() : "N/A");
        }
        return sb.toString();
    }

    private Map<String, Object> buildInvitePayload(String maxAge, String maxUses, String temporary, String unique) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putInteger(payload, "max_age", maxAge);
        putInteger(payload, "max_uses", maxUses);
        putBoolean(payload, "temporary", temporary);
        putBoolean(payload, "unique", unique);
        return payload;
    }

    private String validateChannelId(String channelId) {
        return requireSnowflake(channelId, "channelId");
    }

    private void putInteger(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, Integer.parseInt(value.trim()));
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

    private List<String> parseDelimitedSnowflakes(String value, String name) {
        List<String> values = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return values;
        }
        for (String part : value.split("[,\\r\\n]+")) {
            if (!part.isBlank()) {
                values.add(requireSnowflake(part, name));
            }
        }
        return values;
    }

    private String requireSnowflake(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
        String trimmed = value.trim();
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must contain Discord snowflakes");
        }
        return trimmed;
    }

    private List<String> parseDelimited(String value) {
        List<String> values = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return values;
        }
        for (String part : value.split("[,\\r\\n]+")) {
            if (!part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values;
    }

    private String buildUserCsv(List<String> userIds) {
        return "user_id\n" + String.join("\n", userIds) + "\n";
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Could not serialize invite payload");
        }
    }
}
