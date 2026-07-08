package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;
import dev.saseq.services.support.GuildResolver;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class GuildSettingsService {
    private static final Set<String> MUTABLE_GUILD_FEATURES = Set.of(
            "COMMUNITY",
            "DISCOVERABLE",
            "INVITES_DISABLED",
            "RAID_ALERTS_DISABLED"
    );

    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;

    public GuildSettingsService(DiscordApiClient discordApiClient, GuildResolver guildResolver) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
    }

    @Tool(name = "get_guild_settings", description = "Get raw Discord guild settings for the selected server")
    public String getGuildSettings(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId, Map.of("with_counts", "true"), null, null).body();
    }

    @Tool(name = "edit_guild_settings", description = "Edit Discord guild settings, including Community setup fields")
    public String editGuildSettings(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "New server name", required = false) String name,
            @ToolParam(description = "Verification level integer", required = false) String verificationLevel,
            @ToolParam(description = "Default message notification level integer", required = false) String defaultMessageNotifications,
            @ToolParam(description = "Explicit content filter level integer", required = false) String explicitContentFilter,
            @ToolParam(description = "AFK voice channel ID", required = false) String afkChannelId,
            @ToolParam(description = "AFK timeout in seconds", required = false) String afkTimeout,
            @ToolParam(description = "System channel ID, or empty string to clear", required = false) String systemChannelId,
            @ToolParam(description = "System channel flags integer", required = false) String systemChannelFlags,
            @ToolParam(description = "Rules channel ID for Community servers", required = false) String rulesChannelId,
            @ToolParam(description = "Public updates channel ID for Community servers", required = false) String publicUpdatesChannelId,
            @ToolParam(description = "Safety alerts channel ID", required = false) String safetyAlertsChannelId,
            @ToolParam(description = "Preferred locale, for example en-US", required = false) String preferredLocale,
            @ToolParam(description = "Comma-separated mutable guild feature names", required = false) String features,
            @ToolParam(description = "Server description", required = false) String description,
            @ToolParam(description = "Whether the boost progress bar is enabled", required = false) String premiumProgressBarEnabled,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = buildGuildPatchPayload(
                resolvedGuildId,
                name,
                verificationLevel,
                defaultMessageNotifications,
                explicitContentFilter,
                afkChannelId,
                afkTimeout,
                systemChannelId,
                systemChannelFlags,
                rulesChannelId,
                publicUpdatesChannelId,
                safetyAlertsChannelId,
                preferredLocale,
                features,
                description,
                premiumProgressBarEnabled);
        DiscordApiResponse response = discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId, Map.of(), payload, reason);
        return "Updated guild settings for " + resolvedGuildId + ":\n" + response.body();
    }

    @Tool(name = "set_community_features", description = "Enable, disable, or update Discord Community feature settings")
    public String setCommunityFeatures(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Enable or disable the COMMUNITY feature", required = false) String enabled,
            @ToolParam(description = "Rules channel ID", required = false) String rulesChannelId,
            @ToolParam(description = "Public updates channel ID", required = false) String publicUpdatesChannelId,
            @ToolParam(description = "Safety alerts channel ID", required = false) String safetyAlertsChannelId,
            @ToolParam(description = "Preferred locale, for example en-US", required = false) String preferredLocale,
            @ToolParam(description = "Server description", required = false) String description,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Boolean communityEnabled = parseOptionalBoolean(enabled, "enabled");
        if (Boolean.TRUE.equals(communityEnabled) && (isBlank(rulesChannelId) || isBlank(publicUpdatesChannelId))) {
            throw new IllegalArgumentException("Enabling COMMUNITY requires rulesChannelId and publicUpdatesChannelId before mutation");
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        putNullable(payload, "rules_channel_id", rulesChannelId);
        putNullable(payload, "public_updates_channel_id", publicUpdatesChannelId);
        putNullable(payload, "safety_alerts_channel_id", safetyAlertsChannelId);
        putString(payload, "preferred_locale", preferredLocale);
        putString(payload, "description", description);

        boolean communityFeatureChanged = communityEnabled != null;
        if (communityFeatureChanged) {
            List<String> features = readCurrentFeatures(resolvedGuildId);
            if (communityEnabled && !features.contains("COMMUNITY")) {
                features.add("COMMUNITY");
            }
            if (!communityEnabled) {
                features.remove("COMMUNITY");
            }
            payload.put("features", features);
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one community setting must be provided");
        }

        DiscordApiResponse response = discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId, Map.of(), payload, reason);
        String adminNote = communityFeatureChanged ? "\nDiscord requires ADMINISTRATOR permission when enabling or disabling COMMUNITY." : "";
        return "Updated community settings for " + resolvedGuildId + adminNote + "\n" + response.body();
    }
    @Tool(name = "get_guild_widget_settings", description = "Get guild widget settings")
    public String getGuildWidgetSettings(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/widget", Map.of(), null, null).body();
    }

    @Tool(name = "modify_guild_widget", description = "Modify guild widget settings")
    public String modifyGuildWidget(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Whether the widget is enabled", required = false) String enabled,
            @ToolParam(description = "Widget channel ID, or empty string to clear", required = false) String channelId,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = new LinkedHashMap<>();
        putBoolean(payload, "enabled", enabled);
        putNullable(payload, "channel_id", channelId);
        DiscordApiResponse response = discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId + "/widget", Map.of(), payload, reason);
        return "Updated guild widget for " + resolvedGuildId + ":\n" + response.body();
    }

    @Tool(name = "get_guild_widget", description = "Get public guild widget data")
    public String getGuildWidget(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/widget.json", Map.of(), null, null).body();
    }

    @Tool(name = "get_guild_vanity_url", description = "Get the server vanity invite URL data")
    public String getGuildVanityUrl(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/vanity-url", Map.of(), null, null).body();
    }

    @Tool(name = "modify_guild_incident_actions", description = "Modify guild incident actions such as disabling invites or direct messages until a timestamp")
    public String modifyGuildIncidentActions(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "ISO timestamp until invites are disabled, or empty string to clear", required = false) String invitesDisabledUntil,
            @ToolParam(description = "ISO timestamp until DMs are disabled, or empty string to clear", required = false) String dmsDisabledUntil,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        Map<String, Object> payload = new LinkedHashMap<>();
        putIncidentTimestamp(payload, "invites_disabled_until", invitesDisabledUntil);
        putIncidentTimestamp(payload, "dms_disabled_until", dmsDisabledUntil);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one incident action timestamp must be provided");
        }
        DiscordApiResponse response = discordApiClient.request("PUT", "/guilds/" + resolvedGuildId + "/incident-actions", Map.of(), payload, reason);
        return "Updated guild incident actions for " + resolvedGuildId + ":\n" + response.body();
    }

    private Map<String, Object> buildGuildPatchPayload(String guildId,
                                                       String name,
                                                       String verificationLevel,
                                                       String defaultMessageNotifications,
                                                       String explicitContentFilter,
                                                       String afkChannelId,
                                                       String afkTimeout,
                                                       String systemChannelId,
                                                       String systemChannelFlags,
                                                       String rulesChannelId,
                                                       String publicUpdatesChannelId,
                                                       String safetyAlertsChannelId,
                                                       String preferredLocale,
                                                       String features,
                                                       String description,
                                                       String premiumProgressBarEnabled) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putString(payload, "name", name);
        putInteger(payload, "verification_level", verificationLevel);
        putInteger(payload, "default_message_notifications", defaultMessageNotifications);
        putInteger(payload, "explicit_content_filter", explicitContentFilter);
        putNullable(payload, "afk_channel_id", afkChannelId);
        putInteger(payload, "afk_timeout", afkTimeout);
        putNullable(payload, "system_channel_id", systemChannelId);
        putInteger(payload, "system_channel_flags", systemChannelFlags);
        putNullable(payload, "rules_channel_id", rulesChannelId);
        putNullable(payload, "public_updates_channel_id", publicUpdatesChannelId);
        putNullable(payload, "safety_alerts_channel_id", safetyAlertsChannelId);
        putString(payload, "preferred_locale", preferredLocale);
        putMutableFeatureList(payload, guildId, features);
        putString(payload, "description", description);
        putBoolean(payload, "premium_progress_bar_enabled", premiumProgressBarEnabled);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one guild setting must be provided");
        }
        return payload;
    }

    private List<String> readCurrentFeatures(String guildId) {
        DiscordApiResponse response = discordApiClient.request("GET", "/guilds/" + guildId, Map.of(), null, null);
        List<String> features = new ArrayList<>();
        if (response.jsonBody() != null && response.jsonBody().has("features") && response.jsonBody().get("features").isArray()) {
            response.jsonBody().get("features").forEach(feature -> features.add(feature.asText()));
        }
        return features;
    }

    private void putString(Map<String, Object> payload, String key, String value) {
        if (!isBlank(value)) {
            payload.put(key, value.trim());
        }
    }

    private void putNullable(Map<String, Object> payload, String key, String value) {
        if (value != null) {
            payload.put(key, value.isBlank() ? null : value.trim());
        }
    }

    private void putIncidentTimestamp(Map<String, Object> payload, String key, String value) {
        if (value == null) {
            return;
        }
        if (value.isBlank()) {
            payload.put(key, null);
            return;
        }
        Instant timestamp = parseIncidentTimestamp(value, key);
        Instant now = Instant.now();
        if (timestamp.isBefore(now)) {
            throw new IllegalArgumentException(key + " must be in the future or blank to clear");
        }
        if (timestamp.isAfter(now.plus(Duration.ofHours(24)))) {
            throw new IllegalArgumentException(key + " must be within 24 hours");
        }
        payload.put(key, DateTimeFormatter.ISO_INSTANT.format(timestamp));
    }

    private Instant parseIncidentTimestamp(String value, String key) {
        try {
            return DateTimeFormatter.ISO_DATE_TIME.parse(value.trim(), Instant::from);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(key + " must be an ISO8601 timestamp");
        }
    }
    private void putInteger(Map<String, Object> payload, String key, String value) {
        if (!isBlank(value)) {
            payload.put(key, Integer.parseInt(value.trim()));
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value) {
        Boolean parsed = parseOptionalBoolean(value, key);
        if (parsed != null) {
            payload.put(key, parsed);
        }
    }

    private void putMutableFeatureList(Map<String, Object> payload, String guildId, String value) {
        List<String> requestedFeatures = parseDelimited(value);
        if (requestedFeatures.isEmpty()) {
            return;
        }
        for (String feature : requestedFeatures) {
            if (!MUTABLE_GUILD_FEATURES.contains(feature)) {
                throw new IllegalArgumentException("Unsupported mutable guild feature: " + feature + ". Supported values: " + String.join(", ", MUTABLE_GUILD_FEATURES));
            }
        }
        LinkedHashSet<String> mergedFeatures = new LinkedHashSet<>(readCurrentFeatures(guildId));
        mergedFeatures.addAll(requestedFeatures);
        payload.put("features", new ArrayList<>(mergedFeatures));
    }

    private Boolean parseOptionalBoolean(String value, String name) {
        if (isBlank(value)) {
            return null;
        }
        String normalized = value.trim().toLowerCase();
        if (normalized.equals("true")) {
            return true;
        }
        if (normalized.equals("false")) {
            return false;
        }
        throw new IllegalArgumentException(name + " must be true or false");
    }

    private List<String> parseDelimited(String value) {
        List<String> values = new ArrayList<>();
        if (isBlank(value)) {
            return values;
        }
        for (String part : value.split("[,\\r\\n]+")) {
            if (!part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
