package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ThreadManagementServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void startThreadFromMessageBuildsRoute() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        ThreadManagementService service = new ThreadManagementService(client, objectMapper);

        service.startThreadFromMessage("channel", "message", "discussion", "1440", "30", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/channel/messages/message/threads");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("name", "discussion");
        assertThat(payload).containsEntry("auto_archive_duration", 1440);
        assertThat(payload).containsEntry("rate_limit_per_user", 30);
    }

    @Test
    void listArchivedThreadsSupportsBeforeCursor() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        ThreadManagementService service = new ThreadManagementService(client, objectMapper);

        service.listPrivateArchivedThreads("channel", "2026-07-07T12:34:56Z", "50");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/channels/channel/threads/archived/private");
        assertThat(request.query()).containsEntry("before", "2026-07-07T12:34:56Z");
        assertThat(request.query()).containsEntry("limit", "50");
    }
}
