package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WebhookServiceExtendedTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void editWebhookMessageUsesWebhookTokenRoute() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        WebhookService service = new WebhookService(null, client, objectMapper);

        service.editWebhookMessage(
                "webhook",
                "token",
                "message",
                "updated",
                null,
                null,
                null,
                null,
                null,
                "1234567890",
                "true");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/webhooks/webhook/token/messages/message");
        assertThat(request.query()).containsEntry("thread_id", "1234567890");
        assertThat(request.query()).containsEntry("with_components", "true");
        assertThat((Map<String, Object>) request.body()).containsEntry("content", "updated");
    }
}
