package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AutoModerationServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void createRuleSendsTriggerAndActionMetadata() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AutoModerationService service = new AutoModerationService(client, new GuildResolver("guild"), new ObjectMapper());

        service.createAutoModerationRule(
                "guild",
                "Block links",
                "1",
                "1",
                "{\"keyword_filter\":[\"bad\"]}",
                "[{\"type\":1,\"metadata\":{\"channel_id\":\"log\"}}]",
                "true",
                "role1,role2",
                "channel1",
                "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/guilds/guild/auto-moderation/rules");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = payload(request);
        assertThat(payload).containsEntry("name", "Block links");
        assertThat(payload).containsEntry("event_type", 1);
        assertThat(payload).containsEntry("trigger_type", 1);
        assertThat(payload).containsEntry("enabled", true);
        assertThat((java.util.List<?>) payload.get("exempt_roles")).isEqualTo(java.util.List.of("role1", "role2"));
        assertThat((java.util.List<?>) payload.get("exempt_channels")).isEqualTo(java.util.List.of("channel1"));
        assertThat(((JsonNode) payload.get("trigger_metadata")).get("keyword_filter").get(0).asText()).isEqualTo("bad");
        assertThat(((JsonNode) payload.get("actions")).get(0).get("metadata").get("channel_id").asText()).isEqualTo("log");
    }

    @Test
    void editRuleDoesNotSendCreateOnlyTriggerType() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AutoModerationService service = new AutoModerationService(client, new GuildResolver("guild"), new ObjectMapper());

        service.editAutoModerationRule("guild", "rule", null, "1", null, "[]", null, null, null, "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/guild/auto-moderation/rules/rule");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        assertThat(payload(request)).containsEntry("event_type", 1);
        assertThat(payload(request)).doesNotContainKey("trigger_type");
    }

    @Test
    void deleteRuleSendsAuditReason() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("");
        AutoModerationService service = new AutoModerationService(client, new GuildResolver("guild"), new ObjectMapper());

        service.deleteAutoModerationRule("guild", "rule", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("DELETE");
        assertThat(request.path()).isEqualTo("/guilds/guild/auto-moderation/rules/rule");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(RecordingDiscordApiClient.RecordedRequest request) {
        return (Map<String, Object>) request.body();
    }
}