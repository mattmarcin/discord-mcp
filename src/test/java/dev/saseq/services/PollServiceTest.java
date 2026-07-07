package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PollServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void createPollMessageBuildsPollPayload() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        PollService service = new PollService(client, objectMapper);

        service.createPollMessage(
                "channel",
                "{\"question\":{\"text\":\"Deploy?\"},\"answers\":[{\"poll_media\":{\"text\":\"Yes\"}}],\"duration\":24}",
                "vote now",
                "{\"parse\":[]}");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/channel/messages");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("content", "vote now");
        assertThat((JsonNode) payload.get("poll")).isNotNull();
        assertThat(((JsonNode) payload.get("poll")).isObject()).isTrue();
        assertThat((JsonNode) payload.get("allowed_mentions")).isNotNull();
    }

    @Test
    void endPollUsesExpireEndpoint() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        PollService service = new PollService(client, objectMapper);

        service.endPoll("channel", "message");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/channel/polls/message/expire");
    }
}
