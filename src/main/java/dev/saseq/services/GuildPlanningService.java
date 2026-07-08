package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.GuildResolver;
import dev.saseq.services.support.PermissionParser;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service
public class GuildPlanningService {
    private static final int CATEGORY_TYPE = 4;
    private static final int TEXT_TYPE = 0;
    private static final int VOICE_TYPE = 2;

    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;
    private final ObjectMapper objectMapper;
    private final PermissionParser permissionParser;

    public GuildPlanningService(DiscordApiClient discordApiClient,
                                GuildResolver guildResolver,
                                ObjectMapper objectMapper,
                                PermissionParser permissionParser) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
        this.objectMapper = objectMapper;
        this.permissionParser = permissionParser;
    }

    @Tool(name = "export_guild_snapshot", description = "Export an agent-readable snapshot of guild configuration")
    public String exportGuildSnapshot(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("guild_id", resolvedGuildId);
        snapshot.put("guild", getJson("/guilds/" + resolvedGuildId, Map.of("with_counts", "true")));
        snapshot.put("channels", getJson("/guilds/" + resolvedGuildId + "/channels", Map.of()));
        snapshot.put("roles", getJson("/guilds/" + resolvedGuildId + "/roles", Map.of()));
        snapshot.put("onboarding", getJson("/guilds/" + resolvedGuildId + "/onboarding", Map.of()));
        snapshot.put("welcome_screen", getJson("/guilds/" + resolvedGuildId + "/welcome-screen", Map.of()));
        snapshot.put("auto_moderation_rules", getJson("/guilds/" + resolvedGuildId + "/auto-moderation/rules", Map.of()));
        snapshot.put("templates", getJson("/guilds/" + resolvedGuildId + "/templates", Map.of()));
        snapshot.put("stickers", getJson("/guilds/" + resolvedGuildId + "/stickers", Map.of()));
        snapshot.put("soundboard_sounds", getJson("/guilds/" + resolvedGuildId + "/soundboard-sounds", Map.of()));
        snapshot.put("scheduled_events", getJson("/guilds/" + resolvedGuildId + "/scheduled-events", Map.of()));
        return toJson(snapshot);
    }

    @Tool(name = "diff_guild_snapshot", description = "Diff two guild snapshot JSON documents")
    public String diffGuildSnapshot(
            @ToolParam(description = "Before snapshot JSON") String beforeJson,
            @ToolParam(description = "After snapshot JSON") String afterJson) {
        JsonNode before = parseJson(beforeJson, "beforeJson");
        JsonNode after = parseJson(afterJson, "afterJson");
        Map<String, Object> diff = new LinkedHashMap<>();
        diff.put("status", before.equals(after) ? "unchanged" : "changed");
        diff.put("before", before);
        diff.put("after", after);
        return toJson(diff);
    }

    @Tool(name = "preview_guild_layout_plan", description = "Validate and preview a non-destructive guild layout plan without mutation")
    public String previewGuildLayoutPlan(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Guild layout plan JSON object") String planJson) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode plan = parseJson(planJson, "planJson");
        rejectDestructivePlan(plan);
        Map<String, Object> preview = new LinkedHashMap<>();
        preview.put("status", "preview");
        preview.put("dry_run", true);
        preview.put("guild_id", resolvedGuildId);
        preview.put("plan", plan);
        return toJson(preview);
    }

    @Tool(name = "apply_guild_layout_plan", description = "Apply a non-destructive guild layout plan and return before/after diff")
    public String applyGuildLayoutPlan(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Guild layout plan JSON object") String planJson,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode plan = parseJson(planJson, "planJson");
        if (!plan.isObject()) {
            throw new IllegalArgumentException("planJson must be a JSON object");
        }
        rejectDestructivePlan(plan);
        validateUniquePlanNames(plan);

        Map<String, JsonNode> before = readLayoutState(resolvedGuildId);
        List<Object> operations = new ArrayList<>();
        applyRoles(resolvedGuildId, before.get("roles"), plan.get("roles"), reason, operations);
        applyChannels(resolvedGuildId, before.get("channels"), plan.get("categories"), CATEGORY_TYPE, reason, operations);
        applyChannels(resolvedGuildId, before.get("channels"), plan.get("text_channels"), TEXT_TYPE, reason, operations);
        applyChannels(resolvedGuildId, before.get("channels"), plan.get("voice_channels"), VOICE_TYPE, reason, operations);
        applyCommunity(resolvedGuildId, before.get("guild"), plan.get("community"), reason, operations);
        applyOnboarding(resolvedGuildId, plan.get("onboarding"), reason, operations);
        Map<String, JsonNode> after = readLayoutState(resolvedGuildId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "applied");
        result.put("guild_id", resolvedGuildId);
        result.put("operations", operations);
        result.put("before", before);
        result.put("after", after);
        result.put("diff", before.equals(after) ? "unchanged" : "changed");
        return toJson(result);
    }

    @Tool(name = "ensure_role", description = "Ensure a Discord role exists without destructive changes")
    public String ensureRole(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Role name") String name,
            @ToolParam(description = "Comma-separated permission names", required = false) String permissions,
            @ToolParam(description = "Raw permissions bitfield", required = false) String rawPermissions,
            @ToolParam(description = "Role color integer", required = false) String color,
            @ToolParam(description = "Whether role is hoisted", required = false) String hoist,
            @ToolParam(description = "Whether role is mentionable", required = false) String mentionable,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode roles = getJson("/guilds/" + resolvedGuildId + "/roles", Map.of());
        Map<String, Object> payload = buildRolePayload(name, permissions, rawPermissions, color, hoist, mentionable);
        return toJson(ensureRoleInternal(resolvedGuildId, roles, payload, parseBoolean(dryRun, false, "dryRun"), reason));
    }

    @Tool(name = "ensure_category", description = "Ensure a Discord category channel exists without destructive changes")
    public String ensureCategory(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Category name") String name,
            @ToolParam(description = "Channel position", required = false) String position,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode channels = getJson("/guilds/" + resolvedGuildId + "/channels", Map.of());
        Map<String, Object> payload = baseChannelPayload(name, CATEGORY_TYPE);
        putInteger(payload, "position", position, "position");
        return toJson(ensureChannelInternal(resolvedGuildId, channels, payload, CATEGORY_TYPE, parseBoolean(dryRun, false, "dryRun"), reason));
    }

    @Tool(name = "ensure_text_channel", description = "Ensure a Discord text channel exists without destructive changes")
    public String ensureTextChannel(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Channel name") String name,
            @ToolParam(description = "Parent category ID", required = false) String parentId,
            @ToolParam(description = "Channel topic", required = false) String topic,
            @ToolParam(description = "Whether channel is NSFW", required = false) String nsfw,
            @ToolParam(description = "Slowmode in seconds", required = false) String rateLimitPerUser,
            @ToolParam(description = "Channel position", required = false) String position,
            @ToolParam(description = "Permission overwrites JSON array", required = false) String permissionOverwritesJson,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode channels = getJson("/guilds/" + resolvedGuildId + "/channels", Map.of());
        Map<String, Object> payload = baseChannelPayload(name, TEXT_TYPE);
        putNullableSnowflake(payload, "parent_id", parentId, "parentId");
        putString(payload, "topic", topic);
        putBoolean(payload, "nsfw", nsfw, "nsfw");
        putInteger(payload, "rate_limit_per_user", rateLimitPerUser, "rateLimitPerUser");
        putInteger(payload, "position", position, "position");
        putJsonArray(payload, "permission_overwrites", permissionOverwritesJson, "permissionOverwritesJson");
        return toJson(ensureChannelInternal(resolvedGuildId, channels, payload, TEXT_TYPE, parseBoolean(dryRun, false, "dryRun"), reason));
    }

    @Tool(name = "ensure_voice_channel", description = "Ensure a Discord voice channel exists without destructive changes")
    public String ensureVoiceChannel(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Channel name") String name,
            @ToolParam(description = "Parent category ID", required = false) String parentId,
            @ToolParam(description = "Bitrate", required = false) String bitrate,
            @ToolParam(description = "User limit", required = false) String userLimit,
            @ToolParam(description = "RTC region", required = false) String rtcRegion,
            @ToolParam(description = "Video quality mode integer", required = false) String videoQualityMode,
            @ToolParam(description = "Channel position", required = false) String position,
            @ToolParam(description = "Permission overwrites JSON array", required = false) String permissionOverwritesJson,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode channels = getJson("/guilds/" + resolvedGuildId + "/channels", Map.of());
        Map<String, Object> payload = baseChannelPayload(name, VOICE_TYPE);
        putNullableSnowflake(payload, "parent_id", parentId, "parentId");
        putInteger(payload, "bitrate", bitrate, "bitrate");
        putInteger(payload, "user_limit", userLimit, "userLimit");
        putNullable(payload, "rtc_region", rtcRegion);
        putInteger(payload, "video_quality_mode", videoQualityMode, "videoQualityMode");
        putInteger(payload, "position", position, "position");
        putJsonArray(payload, "permission_overwrites", permissionOverwritesJson, "permissionOverwritesJson");
        return toJson(ensureChannelInternal(resolvedGuildId, channels, payload, VOICE_TYPE, parseBoolean(dryRun, false, "dryRun"), reason));
    }

    @Tool(name = "ensure_permission_overwrite", description = "Ensure a channel permission overwrite exists without destructive changes")
    public String ensurePermissionOverwrite(
            @ToolParam(description = "Discord channel ID") String channelId,
            @ToolParam(description = "Role or user ID for the overwrite") String overwriteId,
            @ToolParam(description = "Overwrite type: role, member, 0, or 1") String overwriteType,
            @ToolParam(description = "Comma-separated permissions to allow", required = false) String allowPermissions,
            @ToolParam(description = "Raw allow permission bitfield", required = false) String rawAllow,
            @ToolParam(description = "Comma-separated permissions to deny", required = false) String denyPermissions,
            @ToolParam(description = "Raw deny permission bitfield", required = false) String rawDeny,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedChannelId = requireSnowflake(channelId, "channelId");
        String resolvedOverwriteId = requireSnowflake(overwriteId, "overwriteId");
        int resolvedType = parseOverwriteType(overwriteType);
        JsonNode channel = getJson("/channels/" + resolvedChannelId, Map.of());
        JsonNode existing = findPermissionOverwrite(channel, resolvedOverwriteId, resolvedType);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", resolvedType);
        payload.put("allow", permissionValue(allowPermissions, rawAllow, existing, "allow"));
        payload.put("deny", permissionValue(denyPermissions, rawDeny, existing, "deny"));
        if (overwriteMatches(existing, payload)) {
            return toJson(done("unchanged", "permission_overwrite", existing));
        }
        if (parseBoolean(dryRun, false, "dryRun")) {
            return toJson(planned("permission_overwrite", payload));
        }
        discordApiClient.request("PUT", "/channels/" + resolvedChannelId + "/permissions/" + resolvedOverwriteId, Map.of(), payload, reason);
        return toJson(done("updated", "permission_overwrite", payload));
    }

    @Tool(name = "ensure_community_setup", description = "Ensure Discord Community setup fields without destructive changes; enabling COMMUNITY requires explicit enableCommunity=true")
    public String ensureCommunitySetup(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Rules channel ID", required = false) String rulesChannelId,
            @ToolParam(description = "Public updates channel ID", required = false) String publicUpdatesChannelId,
            @ToolParam(description = "Safety alerts channel ID", required = false) String safetyAlertsChannelId,
            @ToolParam(description = "Preferred locale", required = false) String preferredLocale,
            @ToolParam(description = "Server description", required = false) String description,
            @ToolParam(description = "Whether to explicitly enable COMMUNITY; requires rules and public updates channels", required = false) String enableCommunity,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        JsonNode guild = getJson("/guilds/" + resolvedGuildId, Map.of());
        Map<String, Object> payload = buildCommunityPayload(guild, rulesChannelId, publicUpdatesChannelId, safetyAlertsChannelId, preferredLocale, description, enableCommunity);
        if (payload.isEmpty()) {
            return toJson(done("unchanged", "community", Map.of()));
        }
        if (parseBoolean(dryRun, false, "dryRun")) {
            return toJson(planned("community", payload));
        }
        discordApiClient.request("PATCH", "/guilds/" + resolvedGuildId, Map.of(), payload, reason);
        return toJson(done("updated", "community", payload));
    }

    @Tool(name = "ensure_onboarding_setup", description = "Ensure Discord onboarding setup without destructive changes")
    public String ensureOnboardingSetup(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Onboarding prompts JSON array", required = false) String promptsJson,
            @ToolParam(description = "Comma-separated default channel IDs", required = false) String defaultChannelIds,
            @ToolParam(description = "Whether onboarding is enabled", required = false) String enabled,
            @ToolParam(description = "Onboarding mode integer", required = false) String mode,
            @ToolParam(description = "If true, report the planned change without mutating", required = false) String dryRun,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = requireSnowflake(guildResolver.resolveGuildId(guildId), "guildId");
        getJson("/guilds/" + resolvedGuildId + "/onboarding", Map.of());
        Map<String, Object> payload = buildOnboardingPayload(promptsJson, defaultChannelIds, enabled, mode);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one onboarding field must be provided");
        }
        if (parseBoolean(dryRun, false, "dryRun")) {
            return toJson(planned("onboarding", payload));
        }
        discordApiClient.request("PUT", "/guilds/" + resolvedGuildId + "/onboarding", Map.of(), payload, reason);
        return toJson(done("updated", "onboarding", payload));
    }

    private void validateUniquePlanNames(JsonNode plan) {
        validateUniqueNames(plan.get("roles"), "roles");
        validateUniqueNames(plan.get("categories"), "categories");
        validateUniqueNames(plan.get("text_channels"), "text_channels");
        validateUniqueNames(plan.get("voice_channels"), "voice_channels");
    }

    private void validateUniqueNames(JsonNode items, String fieldName) {
        if (items == null || items.isNull()) {
            return;
        }
        if (!items.isArray()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON array");
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (JsonNode item : items) {
            String name = text(item, "name");
            if (name == null || name.isBlank()) {
                continue;
            }
            String normalized = name.trim().toLowerCase();
            if (!names.add(normalized)) {
                throw new IllegalArgumentException(fieldName + " contains duplicate name: " + name.trim());
            }
        }
    }
    private void applyRoles(String guildId, JsonNode roles, JsonNode rolePlans, String reason, List<Object> operations) {
        if (rolePlans == null || rolePlans.isNull()) {
            return;
        }
        if (!rolePlans.isArray()) {
            throw new IllegalArgumentException("roles must be a JSON array");
        }
        for (JsonNode rolePlan : rolePlans) {
            Map<String, Object> payload = buildRolePayload(
                    text(rolePlan, "name"),
                    text(rolePlan, "permissions"),
                    text(rolePlan, "raw_permissions"),
                    text(rolePlan, "color"),
                    text(rolePlan, "hoist"),
                    text(rolePlan, "mentionable"));
            operations.add(ensureRoleInternal(guildId, roles, payload, false, reason));
        }
    }

    private void applyChannels(String guildId, JsonNode channels, JsonNode channelPlans, int type, String reason, List<Object> operations) {
        if (channelPlans == null || channelPlans.isNull()) {
            return;
        }
        if (!channelPlans.isArray()) {
            throw new IllegalArgumentException("channel plans must be JSON arrays");
        }
        for (JsonNode channelPlan : channelPlans) {
            Map<String, Object> payload = baseChannelPayload(text(channelPlan, "name"), type);
            putNullableSnowflake(payload, "parent_id", text(channelPlan, "parent_id"), "parent_id");
            putString(payload, "topic", text(channelPlan, "topic"));
            putInteger(payload, "position", text(channelPlan, "position"), "position");
            putBoolean(payload, "nsfw", text(channelPlan, "nsfw"), "nsfw");
            putInteger(payload, "rate_limit_per_user", text(channelPlan, "rate_limit_per_user"), "rate_limit_per_user");
            putInteger(payload, "bitrate", text(channelPlan, "bitrate"), "bitrate");
            putInteger(payload, "user_limit", text(channelPlan, "user_limit"), "user_limit");
            putNullable(payload, "rtc_region", text(channelPlan, "rtc_region"));
            putInteger(payload, "video_quality_mode", text(channelPlan, "video_quality_mode"), "video_quality_mode");
            operations.add(ensureChannelInternal(guildId, channels, payload, type, false, reason));
        }
    }

    private void applyCommunity(String guildId, JsonNode guild, JsonNode communityPlan, String reason, List<Object> operations) {
        if (communityPlan == null || communityPlan.isNull()) {
            return;
        }
        if (!communityPlan.isObject()) {
            throw new IllegalArgumentException("community must be a JSON object");
        }
        Map<String, Object> payload = buildCommunityPayload(
                guild,
                text(communityPlan, "rules_channel_id"),
                text(communityPlan, "public_updates_channel_id"),
                text(communityPlan, "safety_alerts_channel_id"),
                text(communityPlan, "preferred_locale"),
                text(communityPlan, "description"),
                text(communityPlan, "enable_community"));
        if (!payload.isEmpty()) {
            discordApiClient.request("PATCH", "/guilds/" + guildId, Map.of(), payload, reason);
            operations.add(done("updated", "community", payload));
        }
    }

    private void applyOnboarding(String guildId, JsonNode onboardingPlan, String reason, List<Object> operations) {
        if (onboardingPlan == null || onboardingPlan.isNull()) {
            return;
        }
        if (!onboardingPlan.isObject()) {
            throw new IllegalArgumentException("onboarding must be a JSON object");
        }
        Map<String, Object> payload = buildOnboardingPayload(
                optionalJsonArrayString(onboardingPlan, "prompts"),
                optionalDelimitedString(onboardingPlan, "default_channel_ids"),
                text(onboardingPlan, "enabled"),
                text(onboardingPlan, "mode"));
        if (!payload.isEmpty()) {
            discordApiClient.request("PUT", "/guilds/" + guildId + "/onboarding", Map.of(), payload, reason);
            operations.add(done("updated", "onboarding", payload));
        }
    }

    private Map<String, JsonNode> readLayoutState(String guildId) {
        Map<String, JsonNode> state = new LinkedHashMap<>();
        state.put("guild", getJson("/guilds/" + guildId, Map.of()));
        state.put("roles", getJson("/guilds/" + guildId + "/roles", Map.of()));
        state.put("channels", getJson("/guilds/" + guildId + "/channels", Map.of()));
        return state;
    }

    private Map<String, Object> ensureRoleInternal(String guildId, JsonNode roles, Map<String, Object> payload, boolean dryRun, String reason) {
        JsonNode existing = findByNameAndType(roles, payload.get("name").toString(), null);
        if (existing != null) {
            return done("unchanged", "role", existing);
        }
        if (dryRun) {
            return planned("role", payload);
        }
        JsonNode created = discordApiClient.request("POST", "/guilds/" + guildId + "/roles", Map.of(), payload, reason).jsonBody();
        return done("created", "role", created == null ? payload : created);
    }

    private Map<String, Object> ensureChannelInternal(String guildId, JsonNode channels, Map<String, Object> payload, int type, boolean dryRun, String reason) {
        JsonNode existing = findByNameAndType(channels, payload.get("name").toString(), type);
        if (existing != null) {
            return done("unchanged", channelKind(type), existing);
        }
        if (dryRun) {
            return planned(channelKind(type), payload);
        }
        JsonNode created = discordApiClient.request("POST", "/guilds/" + guildId + "/channels", Map.of(), payload, reason).jsonBody();
        return done("created", channelKind(type), created == null ? payload : created);
    }

    private Map<String, Object> buildRolePayload(String name,
                                                 String permissions,
                                                 String rawPermissions,
                                                 String color,
                                                 String hoist,
                                                 String mentionable) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", requireValue(name, "name"));
        String bitfield = permissionParser.permissionsBitfieldFromNamesOrRaw(permissions, rawPermissions);
        if (!"0".equals(bitfield) || permissions != null || rawPermissions != null) {
            payload.put("permissions", bitfield);
        }
        putInteger(payload, "color", color, "color");
        putBoolean(payload, "hoist", hoist, "hoist");
        putBoolean(payload, "mentionable", mentionable, "mentionable");
        return payload;
    }

    private Map<String, Object> baseChannelPayload(String name, int type) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", requireValue(name, "name"));
        payload.put("type", type);
        return payload;
    }

    private Map<String, Object> buildCommunityPayload(JsonNode guild,
                                                      String rulesChannelId,
                                                      String publicUpdatesChannelId,
                                                      String safetyAlertsChannelId,
                                                      String preferredLocale,
                                                      String description,
                                                      String enableCommunity) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putNullableSnowflake(payload, "rules_channel_id", rulesChannelId, "rulesChannelId");
        putNullableSnowflake(payload, "public_updates_channel_id", publicUpdatesChannelId, "publicUpdatesChannelId");
        putNullableSnowflake(payload, "safety_alerts_channel_id", safetyAlertsChannelId, "safetyAlertsChannelId");
        putString(payload, "preferred_locale", preferredLocale);
        putString(payload, "description", description);
        Boolean shouldEnableCommunity = parseNullableBoolean(enableCommunity, "enableCommunity");
        if (Boolean.TRUE.equals(shouldEnableCommunity)) {
            if (rulesChannelId == null || rulesChannelId.isBlank() || publicUpdatesChannelId == null || publicUpdatesChannelId.isBlank()) {
                throw new IllegalArgumentException("Enabling COMMUNITY requires rulesChannelId and publicUpdatesChannelId before mutation");
            }
            LinkedHashSet<String> features = new LinkedHashSet<>();
            JsonNode existing = guild.path("features");
            if (existing.isArray()) {
                existing.forEach(feature -> features.add(feature.asText()));
            }
            features.add("COMMUNITY");
            payload.put("features", new ArrayList<>(features));
        }
        return payload;
    }

    private Map<String, Object> buildOnboardingPayload(String promptsJson, String defaultChannelIds, String enabled, String mode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putJsonArray(payload, "prompts", promptsJson, "promptsJson");
        List<String> defaultChannels = parseDelimitedSnowflakes(defaultChannelIds, "defaultChannelIds");
        if (!defaultChannels.isEmpty() || defaultChannelIds != null) {
            payload.put("default_channel_ids", defaultChannels);
        }
        Boolean parsedEnabled = parseNullableBoolean(enabled, "enabled");
        if (parsedEnabled != null) {
            payload.put("enabled", parsedEnabled);
        }
        putInteger(payload, "mode", mode, "mode");
        return payload;
    }

    private JsonNode getJson(String path, Map<String, String> query) {
        JsonNode json = discordApiClient.request("GET", path, query, null, null).jsonBody();
        return json == null ? objectMapper.nullNode() : json;
    }

    private JsonNode parseJson(String json, String fieldName) {
        try {
            return objectMapper.readTree(requireValue(json, fieldName));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
    }

    private void rejectDestructivePlan(JsonNode node) {
        if (node.isObject()) {
            for (Map.Entry<String, JsonNode> field : node.properties()) {
                String key = field.getKey().toLowerCase();
                if (key.equals("delete") || key.equals("deletes") || key.equals("remove") || key.equals("removes") || key.equals("destroy")) {
                    throw new IllegalArgumentException("Guild layout plans cannot contain delete or remove operations");
                }
                if ((key.equals("action") || key.equals("operation") || key.equals("op")) && isDestructiveAction(field.getValue())) {
                    throw new IllegalArgumentException("Guild layout plans cannot contain delete or remove operations");
                }
                rejectDestructivePlan(field.getValue());
            }
            return;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                rejectDestructivePlan(item);
            }
        }
    }

    private boolean isDestructiveAction(JsonNode node) {
        if (!node.isTextual()) {
            return false;
        }
        String action = node.asText().trim().toLowerCase();
        return action.equals("delete") || action.equals("remove") || action.equals("destroy");
    }

    private JsonNode findByNameAndType(JsonNode array, String name, Integer type) {
        if (array == null || !array.isArray()) {
            return null;
        }
        for (JsonNode item : array) {
            if (!name.equals(item.path("name").asText())) {
                continue;
            }
            if (type == null || item.path("type").asInt(-1) == type) {
                return item;
            }
        }
        return null;
    }

    private void putString(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, value.trim());
        }
    }

    private void putNullable(Map<String, Object> payload, String key, String value) {
        if (value != null) {
            payload.put(key, value.isBlank() ? null : value.trim());
        }
    }

    private void putNullableSnowflake(Map<String, Object> payload, String key, String value, String name) {
        if (value != null) {
            payload.put(key, value.isBlank() ? null : requireSnowflake(value, name));
        }
    }

    private void putInteger(Map<String, Object> payload, String key, String value, String name) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            payload.put(key, Integer.parseInt(value.trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be an integer");
        }
    }

    private void putBoolean(Map<String, Object> payload, String key, String value, String name) {
        Boolean parsed = parseNullableBoolean(value, name);
        if (parsed != null) {
            payload.put(key, parsed);
        }
    }

    private Boolean parseNullableBoolean(String value, String name) {
        if (value == null || value.isBlank()) {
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

    private boolean parseBoolean(String value, boolean defaultValue, String name) {
        Boolean parsed = parseNullableBoolean(value, name);
        return parsed == null ? defaultValue : parsed;
    }

    private void putJsonArray(Map<String, Object> payload, String key, String json, String fieldName) {
        if (json == null) {
            return;
        }
        JsonNode node = json.isBlank() ? objectMapper.createArrayNode() : parseJson(json, fieldName);
        if (!node.isArray()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON array");
        }
        payload.put(key, node);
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

    private JsonNode findPermissionOverwrite(JsonNode channel, String overwriteId, int type) {
        JsonNode overwrites = channel.path("permission_overwrites");
        if (!overwrites.isArray()) {
            return null;
        }
        for (JsonNode overwrite : overwrites) {
            if (!overwriteId.equals(overwrite.path("id").asText())) {
                continue;
            }
            if (overwrite.path("type").asInt(-1) == type || overwrite.path("type").asText().equals(Integer.toString(type))) {
                return overwrite;
            }
        }
        return null;
    }

    private String permissionValue(String names, String raw, JsonNode existing, String field) {
        if ((names != null && !names.isBlank()) || (raw != null && !raw.isBlank())) {
            return permissionParser.permissionsBitfieldFromNamesOrRaw(names, raw);
        }
        if (existing != null && existing.has(field) && !existing.get(field).isNull()) {
            return existing.get(field).asText("0");
        }
        return "0";
    }

    private boolean overwriteMatches(JsonNode existing, Map<String, Object> payload) {
        if (existing == null) {
            return false;
        }
        return existing.path("allow").asText("0").equals(payload.get("allow"))
                && existing.path("deny").asText("0").equals(payload.get("deny"));
    }
    private int parseOverwriteType(String value) {
        String normalized = requireValue(value, "overwriteType").toLowerCase();
        if (normalized.equals("role") || normalized.equals("0")) {
            return 0;
        }
        if (normalized.equals("member") || normalized.equals("1")) {
            return 1;
        }
        throw new IllegalArgumentException("overwriteType must be role, member, 0, or 1");
    }

    private String requireSnowflake(String value, String name) {
        String trimmed = requireValue(value, name);
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must be a Discord snowflake");
        }
        return trimmed;
    }

    private String requireValue(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
        return value.trim();
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isTextual()) {
            return value.asText();
        }
        return value.toString();
    }

    private String optionalDelimitedString(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isArray()) {
            List<String> values = new ArrayList<>();
            for (JsonNode item : value) {
                values.add(item.asText());
            }
            return String.join(",", values);
        }
        if (value.isTextual()) {
            return value.asText();
        }
        return value.toString();
    }
    private String optionalJsonArrayString(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isArray()) {
            throw new IllegalArgumentException(field + " must be a JSON array");
        }
        return value.toString();
    }

    private Map<String, Object> planned(String resource, Object desired) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "planned");
        result.put("resource", resource);
        result.put("desired", desired);
        return result;
    }

    private Map<String, Object> done(String status, String resource, Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", status);
        result.put("resource", resource);
        result.put("value", value);
        return result;
    }

    private String channelKind(int type) {
        return switch (type) {
            case CATEGORY_TYPE -> "category";
            case VOICE_TYPE -> "voice_channel";
            default -> "text_channel";
        };
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize response", e);
        }
    }
}
