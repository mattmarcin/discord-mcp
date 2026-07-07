package dev.saseq.services;

import dev.saseq.services.support.DiscordApiClient;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class SkuService {
    private final DiscordApiClient discordApiClient;

    public SkuService(DiscordApiClient discordApiClient) {
        this.discordApiClient = discordApiClient;
    }

    @Tool(name = "list_skus", description = "List SKUs for a Discord application")
    public String listSkus(@ToolParam(description = "Discord application ID") String applicationId) {
        String resolvedApplicationId = requireSnowflake(applicationId, "applicationId");
        return discordApiClient.request("GET", "/applications/" + resolvedApplicationId + "/skus", Map.of(), null, null).body();
    }

    private String requireSnowflake(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be null");
        }
        String trimmed = value.trim();
        if (!trimmed.matches("\\d+")) {
            throw new IllegalArgumentException(name + " must be a Discord snowflake");
        }
        return trimmed;
    }
}