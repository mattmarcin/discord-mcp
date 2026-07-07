package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WelcomeScreenServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void modifiesWelcomeChannels() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        WelcomeScreenService service = new WelcomeScreenService(client, new GuildResolver("guild"), new ObjectMapper());

        service.modifyWelcomeScreen(
                "guild",
                "true",
                "[{\"channel_id\":\"10\",\"description\":\"Read rules\",\"emoji_name\":\"wave\"}]",
                "Start here",
                "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/guild/welcome-screen");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = payload(request);
        assertThat(payload).containsEntry("enabled", true);
        assertThat(payload).containsEntry("description", "Start here");
        List<Map<String, Object>> channels = (List<Map<String, Object>>) payload.get("welcome_channels");
        assertThat(channels).hasSize(1);
        assertThat(channels.get(0)).containsEntry("channel_id", "10");
        assertThat(channels.get(0)).containsEntry("description", "Read rules");
        assertThat(channels.get(0)).containsEntry("emoji_name", "wave");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(RecordingDiscordApiClient.RecordedRequest request) {
        return (Map<String, Object>) request.body();
    }
}

