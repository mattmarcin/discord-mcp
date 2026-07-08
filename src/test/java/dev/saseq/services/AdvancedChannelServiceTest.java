package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdvancedChannelServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void followAnnouncementChannelUsesWebhookChannelId() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedChannelService service = new AdvancedChannelService(client, new GuildResolver("guild"), objectMapper);

        service.followAnnouncementChannel("announcements", "target", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/announcements/followers");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        assertThat((Map<String, Object>) request.body()).containsEntry("webhook_channel_id", "target");
    }

    @Test
    @SuppressWarnings("unchecked")
    void bulkUpdateChannelPositionsSupportsLockPermissions() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedChannelService service = new AdvancedChannelService(client, new GuildResolver("guild"), objectMapper);

        service.bulkUpdateChannelPositions(
                null,
                "[{\"id\":\"123\",\"position\":2,\"lock_permissions\":true,\"parent_id\":\"456\"}]",
                "ignored audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/guild/channels");
        assertThat(request.auditLogReason()).isNull();
        List<Map<String, Object>> payload = (List<Map<String, Object>>) request.body();
        assertThat(payload).hasSize(1);
        assertThat(payload.get(0)).containsEntry("id", "123");
        assertThat(payload.get(0)).containsEntry("position", 2);
        assertThat(payload.get(0)).containsEntry("lock_permissions", true);
        assertThat(payload.get(0)).containsEntry("parent_id", "456");
    }

    @Test
    void bulkUpdateChannelPositionsRejectsCoercedValuesBeforeMutation() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedChannelService service = new AdvancedChannelService(client, new GuildResolver("guild"), objectMapper);

        assertThatThrownBy(() -> service.bulkUpdateChannelPositions(
                null,
                "[{\"id\":\"123\",\"position\":\"abc\",\"lock_permissions\":\"nope\"}]",
                null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("position must be an integer");
        assertThat(client.records).isEmpty();
    }

    @Test
    void bulkUpdateChannelPositionsRejectsInvalidIdsBeforeMutation() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedChannelService service = new AdvancedChannelService(client, new GuildResolver("guild"), objectMapper);

        assertThatThrownBy(() -> service.bulkUpdateChannelPositions(
                null,
                "[{\"id\":\"channel\",\"position\":2}]",
                null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id must be a Discord snowflake");
        assertThat(client.records).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void createMediaChannelBuildsGuildMediaPayload() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedChannelService service = new AdvancedChannelService(client, new GuildResolver("guild"), objectMapper);

        service.createMediaChannel(
                null,
                "clips",
                "parent",
                "3",
                "Share clips",
                "true",
                "5",
                "1440",
                "10",
                "1",
                "2",
                "[{\"name\":\"tag\",\"moderated\":false}]",
                "{\"emoji_name\":\"fire\"}",
                "[]",
                "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/guilds/guild/channels");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("type", 16);
        assertThat(payload).containsEntry("name", "clips");
        assertThat(payload).containsEntry("parent_id", "parent");
        assertThat(payload).containsEntry("nsfw", true);
        assertThat(payload).containsEntry("default_auto_archive_duration", 1440);
        assertThat(payload).containsEntry("default_thread_rate_limit_per_user", 10);
        assertThat((JsonNode) payload.get("available_tags")).isNotNull();
        assertThat(((JsonNode) payload.get("available_tags")).isArray()).isTrue();
        assertThat((JsonNode) payload.get("default_reaction_emoji")).isNotNull();
    }
}