package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SoundboardServiceTest {
    @Test
    void createSoundboardSoundValidatesVolumeRange() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        SoundboardService service = new SoundboardService(client, new GuildResolver("123"));

        assertThatThrownBy(() -> service.createGuildSoundboardSound(
                null,
                "Chime",
                dataUri(new byte[]{1, 2, 3}),
                "1.5",
                null,
                null,
                "audit"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("volume must be between 0 and 1");
        assertThat(client.records).isEmpty();
    }

    @Test
    void createSoundboardSoundRejectsOversizedFile() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        SoundboardService service = new SoundboardService(client, new GuildResolver("123"));
        byte[] oversized = new byte[(512 * 1024) + 1];
        Arrays.fill(oversized, (byte) 1);

        assertThatThrownBy(() -> service.createGuildSoundboardSound(
                null,
                "Chime",
                dataUri(oversized),
                "1",
                null,
                null,
                "audit"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("512 KiB");
        assertThat(client.records).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendSoundboardSoundBuildsVoiceChannelRoute() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        SoundboardService service = new SoundboardService(client, new GuildResolver("123"));

        service.sendSoundboardSound("789", "456", "123");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/789/send-soundboard-sound");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("sound_id", "456");
        assertThat(payload).containsEntry("source_guild_id", "123");
    }

    private String dataUri(byte[] bytes) {
        return "data:audio/ogg;base64," + Base64.getEncoder().encodeToString(bytes);
    }
}
