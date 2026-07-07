package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdvancedMessageServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void sendRichMessageIncludesAllowedMentionsAndEmbeds() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedMessageService service = new AdvancedMessageService(client, objectMapper);

        service.sendRichMessage(
                "channel",
                "hello",
                "[{\"title\":\"Title\"}]",
                "{\"parse\":[]}",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null);

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/channel/messages");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("content", "hello");
        assertThat((JsonNode) payload.get("embeds")).isNotNull();
        assertThat(((JsonNode) payload.get("embeds")).isArray()).isTrue();
        assertThat((JsonNode) payload.get("allowed_mentions")).isNotNull();
        assertThat(((JsonNode) payload.get("allowed_mentions")).isObject()).isTrue();
    }

    @Test
    void bulkDeleteRejectsTooManyIds() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedMessageService service = new AdvancedMessageService(client, objectMapper);
        String ids = IntStream.range(0, 101)
                .mapToObj(Integer::toString)
                .collect(Collectors.joining(","));

        assertThatThrownBy(() -> service.bulkDeleteMessages("channel", ids, "audit reason"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("2 to 100");
        assertThat(client.records).isEmpty();
    }

    @Test
    void pinMessageUsesCurrentEndpoint() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        AdvancedMessageService service = new AdvancedMessageService(client, objectMapper);

        service.pinMessage("channel", "message", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.path()).isEqualTo("/channels/channel/messages/pins/message");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
    }
}
