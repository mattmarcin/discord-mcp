package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ApplicationService {
    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    public ApplicationService(DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "get_current_application", description = "Get the bot application's current OAuth2 application object")
    public String getCurrentApplication() {
        return discordApiClient.request("GET", "/applications/@me", Map.of(), null, null).body();
    }

    @Tool(name = "edit_current_application", description = "Edit fields on the bot application's current application object")
    public String editCurrentApplication(
            @ToolParam(description = "Custom install URL", required = false) String customInstallUrl,
            @ToolParam(description = "Application description", required = false) String description,
            @ToolParam(description = "Role connections verification URL", required = false) String roleConnectionsVerificationUrl,
            @ToolParam(description = "Install params JSON object", required = false) String installParamsJson,
            @ToolParam(description = "Integration types config JSON object", required = false) String integrationTypesConfigJson,
            @ToolParam(description = "Application flags integer", required = false) String flags,
            @ToolParam(description = "Icon image data URI or blank to clear", required = false) String icon,
            @ToolParam(description = "Cover image data URI or blank to clear", required = false) String coverImage,
            @ToolParam(description = "Interactions endpoint URL or blank to clear", required = false) String interactionsEndpointUrl,
            @ToolParam(description = "Comma-separated application tags, max 5 tags and 20 characters each", required = false) String tags,
            @ToolParam(description = "Event webhooks URL or blank to clear", required = false) String eventWebhooksUrl,
            @ToolParam(description = "Event webhooks status integer", required = false) String eventWebhooksStatus,
            @ToolParam(description = "Event webhooks types JSON array", required = false) String eventWebhooksTypesJson) {
        Map<String, Object> payload = new LinkedHashMap<>();
        putNullable(payload, "custom_install_url", customInstallUrl);
        putString(payload, "description", description);
        putNullable(payload, "role_connections_verification_url", roleConnectionsVerificationUrl);
        putJson(payload, "install_params", installParamsJson, "installParamsJson", false);
        putJson(payload, "integration_types_config", integrationTypesConfigJson, "integrationTypesConfigJson", false);
        putInteger(payload, "flags", flags, "flags");
        putNullable(payload, "icon", icon);
        putNullable(payload, "cover_image", coverImage);
        putNullable(payload, "interactions_endpoint_url", interactionsEndpointUrl);
        putTags(payload, tags);
        putNullable(payload, "event_webhooks_url", eventWebhooksUrl);
        putInteger(payload, "event_webhooks_status", eventWebhooksStatus, "eventWebhooksStatus");
        putJson(payload, "event_webhooks_types", eventWebhooksTypesJson, "eventWebhooksTypesJson", true);
        if (payload.isEmpty()) {
            throw new IllegalArgumentException("At least one application field must be provided");
        }
        return discordApiClient.request("PATCH", "/applications/@me", Map.of(), payload, null).body();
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

    private void putInteger(Map<String, Object> payload, String key, String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            payload.put(key, Integer.parseInt(value.trim()));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(fieldName + " must be an integer");
        }
    }

    private void putJson(Map<String, Object> payload, String key, String json, String fieldName, boolean requireArray) {
        if (json == null || json.isBlank()) {
            return;
        }
        JsonNode node = parseJson(json, fieldName);
        if (requireArray && !node.isArray()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON array");
        }
        if (!requireArray && !node.isObject()) {
            throw new IllegalArgumentException(fieldName + " must be a JSON object");
        }
        payload.put(key, node);
    }

    private void putTags(Map<String, Object> payload, String tags) {
        if (tags == null) {
            return;
        }
        List<String> parsed = new ArrayList<>();
        if (!tags.isBlank()) {
            for (String tag : tags.split("[,\\r\\n]+")) {
                if (tag.isBlank()) {
                    continue;
                }
                String trimmed = tag.trim();
                if (trimmed.length() > 20) {
                    throw new IllegalArgumentException("application tags must be 20 characters or fewer");
                }
                parsed.add(trimmed);
            }
        }
        if (parsed.size() > 5) {
            throw new IllegalArgumentException("applications support at most 5 tags");
        }
        payload.put("tags", parsed);
    }

    private JsonNode parseJson(String json, String fieldName) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(fieldName + " must be valid JSON");
        }
    }
}