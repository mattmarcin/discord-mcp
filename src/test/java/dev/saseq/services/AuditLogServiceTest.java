package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AuditLogServiceTest {
    @Test
    void buildsFilteredAuditLogQuery() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AuditLogService service = new AuditLogService(client, new GuildResolver("guild"));

        service.getGuildAuditLog("guild", "user", "42", "before", "after", "50");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/guilds/guild/audit-logs");
        assertThat(request.query()).containsEntry("user_id", "user");
        assertThat(request.query()).containsEntry("action_type", "42");
        assertThat(request.query()).doesNotContainKey("target_id");
        assertThat(request.query()).containsEntry("before", "before");
        assertThat(request.query()).containsEntry("after", "after");
        assertThat(request.query()).containsEntry("limit", "50");
    }
}