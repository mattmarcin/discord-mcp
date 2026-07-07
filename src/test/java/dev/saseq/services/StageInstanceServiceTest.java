package dev.saseq.services;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StageInstanceServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void createStageInstanceUsesPrivacyLevel() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        StageInstanceService service = new StageInstanceService(client);

        service.createStageInstance("789", "Weekly AMA", "2", "true", "123456789", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/stage-instances");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("channel_id", "789");
        assertThat(payload).containsEntry("topic", "Weekly AMA");
        assertThat(payload).containsEntry("privacy_level", 2);
        assertThat(payload).containsEntry("send_start_notification", true);
        assertThat(payload).containsEntry("guild_scheduled_event_id", "123456789");
    }
}
