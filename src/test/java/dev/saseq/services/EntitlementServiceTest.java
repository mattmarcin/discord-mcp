package dev.saseq.services;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EntitlementServiceTest {
    @Test
    void listEntitlementsBuildsFilters() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        EntitlementService service = new EntitlementService(client);

        service.listEntitlements("123", "456", "11,22", "33", "44", "50", "555", "true", "false");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/applications/123/entitlements");
        assertThat(request.query()).containsEntry("user_id", "456");
        assertThat(request.query()).containsEntry("sku_ids", "11,22");
        assertThat(request.query()).containsEntry("before", "33");
        assertThat(request.query()).containsEntry("after", "44");
        assertThat(request.query()).containsEntry("limit", "50");
        assertThat(request.query()).containsEntry("guild_id", "555");
        assertThat(request.query()).containsEntry("exclude_ended", "true");
        assertThat(request.query()).containsEntry("exclude_deleted", "false");
    }
}