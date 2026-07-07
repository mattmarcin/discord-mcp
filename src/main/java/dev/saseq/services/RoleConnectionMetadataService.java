package dev.saseq.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class RoleConnectionMetadataService {
    private final DiscordApiClient discordApiClient;
    private final ObjectMapper objectMapper;

    public RoleConnectionMetadataService(DiscordApiClient discordApiClient, ObjectMapper objectMapper) {
        this.discordApiClient = discordApiClient;
        this.objectMapper = objectMapper;
    }

    @Tool(name = "get_application_role_connection_metadata", description = "Get application role connection metadata records")
    public String getApplicationRoleConnectionMetadata(@ToolParam(description = "Discord application ID") String applicationId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        return discordApiClient.request("GET", "/applications/" + resolvedApplicationId + "/role-connections/metadata", Map.of(), null, null).body();
    }

    @Tool(name = "update_application_role_connection_metadata", description = "Replace application role connection metadata records")
    public String updateApplicationRoleConnectionMetadata(
            @ToolParam(description = "Discord application ID") String applicationId,
            @ToolParam(description = "JSON array of up to 5 role connection metadata records") String recordsJson) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        JsonNode records = parseRecords(recordsJson);
        return discordApiClient.request("PUT", "/applications/" + resolvedApplicationId + "/role-connections/metadata", Map.of(), records, null).body();
    }

    private JsonNode parseRecords(String recordsJson) {
        JsonNode records;
        try {
            records = objectMapper.readTree(requireValue(recordsJson, "recordsJson"));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("recordsJson must be valid JSON");
        }
        if (!records.isArray()) {
            throw new IllegalArgumentException("recordsJson must be a JSON array");
        }
        if (records.size() > 5) {
            throw new IllegalArgumentException("Discord supports at most 5 role connection metadata records");
        }
        for (JsonNode record : records) {
            validateRecord(record);
        }
        return records;
    }

    private void validateRecord(JsonNode record) {
        if (!record.isObject()) {
            throw new IllegalArgumentException("Each metadata record must be a JSON object");
        }
        validateKey(record.path("key").asText(null));
        validateType(record.path("type"));
        validateText(record.path("name").asText(null), "name", 1, 100);
        validateText(record.path("description").asText(null), "description", 1, 200);
    }

    private void validateKey(String key) {
        validateText(key, "key", 1, 50);
        if (!key.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("key must contain only lowercase letters, numbers, and underscore");
        }
    }

    private void validateType(JsonNode typeNode) {
        if (!typeNode.isIntegralNumber()) {
            throw new IllegalArgumentException("type must be an integer from 1 through 8");
        }
        int type = typeNode.asInt();
        if (type < 1 || type > 8) {
            throw new IllegalArgumentException("type must be an integer from 1 through 8");
        }
    }

    private void validateText(String value, String name, int min, int max) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
        int length = value.trim().length();
        if (length < min || length > max) {
            throw new IllegalArgumentException(name + " must be between " + min + " and " + max + " characters");
        }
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
}