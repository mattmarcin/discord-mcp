package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import dev.saseq.services.support.DiscordApiResponse;
import dev.saseq.services.support.GuildResolver;
import dev.saseq.services.support.PermissionParser;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class OnboardingService {
    private static final int ONBOARDING_ADVANCED = 1;

    private final DiscordApiClient discordApiClient;
    private final GuildResolver guildResolver;
    private final ObjectMapper objectMapper;
    private final BigInteger administratorPermission;
    private final BigInteger viewChannelPermission;
    private final BigInteger sendMessagesPermission;

    public OnboardingService(DiscordApiClient discordApiClient,
                             GuildResolver guildResolver,
                             ObjectMapper objectMapper,
                             PermissionParser permissionParser) {
        this.discordApiClient = discordApiClient;
        this.guildResolver = guildResolver;
        this.objectMapper = objectMapper;
        this.administratorPermission = new BigInteger(permissionParser.permissionsBitfieldFromNamesOrRaw("ADMINISTRATOR", null));
        this.viewChannelPermission = new BigInteger(permissionParser.permissionsBitfieldFromNamesOrRaw("VIEW_CHANNEL", null));
        this.sendMessagesPermission = new BigInteger(permissionParser.permissionsBitfieldFromNamesOrRaw("SEND_MESSAGES", null));
    }

    @Tool(name = "get_onboarding", description = "Get the guild onboarding configuration")
    public String getOnboarding(@ToolParam(description = "Discord server ID", required = false) String guildId) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        return discordApiClient.request("GET", "/guilds/" + resolvedGuildId + "/onboarding", Map.of(), null, null).body();
    }

    @Tool(name = "validate_onboarding_plan", description = "Validate an onboarding plan before applying it")
    public String validateOnboardingPlan(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Onboarding prompts JSON array", required = false) String promptsJson,
            @ToolParam(description = "Comma-separated or newline-separated default channel IDs", required = false) String defaultChannelIds,
            @ToolParam(description = "Whether onboarding will be enabled", required = false) String enabled,
            @ToolParam(description = "Onboarding mode integer", required = false) String mode) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        OnboardingPlan plan = parsePlan(promptsJson, defaultChannelIds, enabled, mode);
        List<String> warnings = validatePlan(resolvedGuildId, plan);
        if (!warnings.isEmpty()) {
            return "Onboarding plan is valid for " + resolvedGuildId + ". Channels lacking @everyone VIEW_CHANNEL or SEND_MESSAGES: " + String.join(", ", warnings) + ".";
        }
        return "Onboarding plan is valid for " + resolvedGuildId + ".";
    }

    @Tool(name = "modify_onboarding", description = "Validate and modify the guild onboarding configuration")
    public String modifyOnboarding(
            @ToolParam(description = "Discord server ID", required = false) String guildId,
            @ToolParam(description = "Onboarding prompts JSON array", required = false) String promptsJson,
            @ToolParam(description = "Comma-separated or newline-separated default channel IDs", required = false) String defaultChannelIds,
            @ToolParam(description = "Whether onboarding is enabled", required = false) String enabled,
            @ToolParam(description = "Onboarding mode integer", required = false) String mode,
            @ToolParam(description = "Reason for audit log", required = false) String reason) {
        String resolvedGuildId = guildResolver.resolveGuildId(guildId);
        OnboardingPlan plan = parsePlan(promptsJson, defaultChannelIds, enabled, mode);
        validatePlan(resolvedGuildId, plan);
        Map<String, Object> payload = new LinkedHashMap<>();
        if (promptsJson != null) {
            payload.put("prompts", plan.prompts());
        }
        if (defaultChannelIds != null) {
            payload.put("default_channel_ids", plan.defaultChannelIds());
        }
        if (plan.enabled() != null) {
            payload.put("enabled", plan.enabled());
        }
        if (plan.mode() != null) {
            payload.put("mode", plan.mode());
        }
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one onboarding setting must be provided");
        }
        DiscordApiResponse response = discordApiClient.request("PUT", "/guilds/" + resolvedGuildId + "/onboarding", Map.of(), payload, reason);
        return "Updated onboarding for " + resolvedGuildId + ":\n" + response.body();
    }

    private OnboardingPlan parsePlan(String promptsJson, String defaultChannelIds, String enabled, String mode) {
        JsonNode prompts = parsePrompts(promptsJson);
        List<String> defaultChannels = parseDelimited(defaultChannelIds);
        Boolean parsedEnabled = parseOptionalBoolean(enabled, "enabled");
        Integer parsedMode = parseOptionalInteger(mode, "mode");
        return new OnboardingPlan(prompts, defaultChannels, parsedEnabled, parsedMode);
    }

    private List<String> validatePlan(String guildId, OnboardingPlan plan) {
        PromptReferences promptReferences = collectPromptReferences(plan.prompts());
        List<String> constraintChannelIds = constraintChannelIds(plan, promptReferences.channelIds());
        if (Boolean.TRUE.equals(plan.enabled()) && constraintChannelIds.size() < 7) {
            throw new IllegalArgumentException("Onboarding enabled requires at least 7 default or advanced-mode question channels before mutation");
        }
        if (constraintChannelIds.isEmpty() && promptReferences.roleIds().isEmpty()) {
            return List.of();
        }

        ValidationSnapshot snapshot = loadValidationSnapshot(guildId);
        Set<String> referencedChannelIds = new LinkedHashSet<>(plan.defaultChannelIds());
        referencedChannelIds.addAll(promptReferences.channelIds());
        List<String> missingChannels = referencedChannelIds.stream()
                .filter(channelId -> !snapshot.channels().containsKey(channelId))
                .toList();
        if (!missingChannels.isEmpty()) {
            throw new IllegalArgumentException("Onboarding references unknown channel IDs: " + String.join(", ", missingChannels));
        }

        List<String> missingRoles = promptReferences.roleIds().stream()
                .filter(roleId -> !snapshot.roles().contains(roleId))
                .toList();
        if (!missingRoles.isEmpty()) {
            throw new IllegalArgumentException("Onboarding references unknown role IDs: " + String.join(", ", missingRoles));
        }

        if (Boolean.TRUE.equals(plan.enabled())) {
            List<String> violatingChannelIds = constraintChannelIds.stream()
                    .filter(channelId -> !everyoneCanViewAndSend(guildId, snapshot.defaultRolePermissions(), snapshot.channels().get(channelId)))
                    .toList();
            int sendableChannels = constraintChannelIds.size() - violatingChannelIds.size();
            if (sendableChannels < 5) {
                throw new IllegalArgumentException("Onboarding enabled requires at least 5 default or advanced-mode question channels where @everyone has VIEW_CHANNEL and SEND_MESSAGES. Violating channel IDs: " + String.join(", ", violatingChannelIds));
            }
            return violatingChannelIds;
        }
        return List.of();
    }

    private List<String> constraintChannelIds(OnboardingPlan plan, List<String> promptChannelIds) {
        LinkedHashSet<String> channelIds = new LinkedHashSet<>(plan.defaultChannelIds());
        if (plan.mode() != null && plan.mode() == ONBOARDING_ADVANCED) {
            channelIds.addAll(promptChannelIds);
        }
        return List.copyOf(channelIds);
    }

    private ValidationSnapshot loadValidationSnapshot(String guildId) {
        DiscordApiResponse channelsResponse = discordApiClient.request("GET", "/guilds/" + guildId + "/channels", Map.of(), null, null);
        DiscordApiResponse rolesResponse = discordApiClient.request("GET", "/guilds/" + guildId + "/roles", Map.of(), null, null);
        if (channelsResponse.jsonBody() == null || !channelsResponse.jsonBody().isArray()) {
            throw new IllegalArgumentException("Discord channel list response was not an array");
        }
        if (rolesResponse.jsonBody() == null || !rolesResponse.jsonBody().isArray()) {
            throw new IllegalArgumentException("Discord role list response was not an array");
        }

        Map<String, JsonNode> channels = new LinkedHashMap<>();
        channelsResponse.jsonBody().forEach(channel -> channels.put(channel.path("id").asText(), channel));
        Set<String> roles = new LinkedHashSet<>();
        BigInteger defaultRolePermissions = null;
        for (JsonNode role : rolesResponse.jsonBody()) {
            String roleId = role.path("id").asText();
            roles.add(roleId);
            if (guildId.equals(roleId)) {
                defaultRolePermissions = parsePermissions(role.path("permissions").asText("0"));
            }
        }
        if (defaultRolePermissions == null) {
            throw new IllegalArgumentException("Could not find @everyone role permissions for guild " + guildId);
        }
        return new ValidationSnapshot(channels, roles, defaultRolePermissions);
    }

    private boolean everyoneCanViewAndSend(String guildId, BigInteger defaultRolePermissions, JsonNode channel) {
        if (hasPermission(defaultRolePermissions, administratorPermission)) {
            return true;
        }
        BigInteger permissions = defaultRolePermissions;
        JsonNode overwrites = channel.path("permission_overwrites");
        if (overwrites.isArray()) {
            for (JsonNode overwrite : overwrites) {
                if (guildId.equals(overwrite.path("id").asText()) && isRoleOverwrite(overwrite.path("type"))) {
                    BigInteger deny = parsePermissions(overwrite.path("deny").asText("0"));
                    BigInteger allow = parsePermissions(overwrite.path("allow").asText("0"));
                    permissions = permissions.andNot(deny).or(allow);
                }
            }
        }
        return hasPermission(permissions, viewChannelPermission) && hasPermission(permissions, sendMessagesPermission);
    }

    private PromptReferences collectPromptReferences(JsonNode prompts) {
        LinkedHashSet<String> channelIds = new LinkedHashSet<>();
        LinkedHashSet<String> roleIds = new LinkedHashSet<>();
        if (prompts == null || prompts.isNull()) {
            return new PromptReferences(List.of(), List.of());
        }
        if (!prompts.isArray()) {
            throw new IllegalArgumentException("promptsJson must be a JSON array");
        }
        for (JsonNode prompt : prompts) {
            JsonNode options = prompt.path("options");
            if (!options.isArray()) {
                continue;
            }
            for (JsonNode option : options) {
                addStringArray(option.path("channel_ids"), channelIds);
                addStringArray(option.path("role_ids"), roleIds);
            }
        }
        return new PromptReferences(List.copyOf(channelIds), List.copyOf(roleIds));
    }

    private void addStringArray(JsonNode node, Set<String> values) {
        if (!node.isArray()) {
            return;
        }
        for (JsonNode value : node) {
            if (!value.asText().isBlank()) {
                values.add(value.asText());
            }
        }
    }

    private JsonNode parsePrompts(String promptsJson) {
        if (promptsJson == null) {
            return null;
        }
        if (promptsJson.isBlank()) {
            return objectMapper.createArrayNode();
        }
        try {
            JsonNode prompts = objectMapper.readTree(promptsJson);
            if (!prompts.isArray()) {
                throw new IllegalArgumentException("promptsJson must be a JSON array");
            }
            return prompts;
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("promptsJson must be valid JSON");
        }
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

    private Boolean parseOptionalBoolean(String value, String name) {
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

    private Integer parseOptionalInteger(String value, String name) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " must be an integer");
        }
    }

    private BigInteger parsePermissions(String value) {
        if (value == null || value.isBlank()) {
            return BigInteger.ZERO;
        }
        return new BigInteger(value);
    }

    private boolean hasPermission(BigInteger permissions, BigInteger permission) {
        return permissions.and(permission).equals(permission);
    }

    private boolean isRoleOverwrite(JsonNode type) {
        if (type.isNumber()) {
            return type.asInt() == 0;
        }
        return type.asText().equals("0") || type.asText().equalsIgnoreCase("role");
    }

    private record OnboardingPlan(JsonNode prompts, List<String> defaultChannelIds, Boolean enabled, Integer mode) {
    }

    private record PromptReferences(List<String> channelIds, List<String> roleIds) {
    }

    private record ValidationSnapshot(Map<String, JsonNode> channels, Set<String> roles, BigInteger defaultRolePermissions) {
    }
}
