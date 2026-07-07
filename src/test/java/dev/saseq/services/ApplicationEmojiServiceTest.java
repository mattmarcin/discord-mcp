package dev.saseq.services;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationEmojiServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void createApplicationEmojiUsesImageData() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        ApplicationEmojiService service = new ApplicationEmojiService(client);
        String image = "data:image/png;base64," + Base64.getEncoder().encodeToString("png".getBytes(StandardCharsets.UTF_8));

        service.createApplicationEmoji("123", "party", image);

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/applications/123/emojis");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("name", "party");
        assertThat(payload).containsEntry("image", image);
    }
}