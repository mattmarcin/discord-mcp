package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoiceStateServiceTest {
    @Test
    void modifyUserVoiceStateRequiresChannelId() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        VoiceStateService service = new VoiceStateService(client, new GuildResolver("123"));

        assertThatThrownBy(() -> service.modifyUserVoiceState(null, "456", " ", "true"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("channelId cannot be null");
        assertThat(client.records).isEmpty();
    }
    @Test
    @SuppressWarnings("unchecked")
    void modifyCurrentUserVoiceStateOmitsBlankChannelId() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        VoiceStateService service = new VoiceStateService(client, new GuildResolver("123"));

        service.modifyCurrentUserVoiceState(null, " ", "true", null);

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/123/voice-states/@me");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("suppress", true);
        assertThat(payload).doesNotContainKey("channel_id");
    }
}