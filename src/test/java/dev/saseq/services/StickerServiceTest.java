package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StickerServiceTest {
    @Test
    void createGuildStickerUsesMultipartFile() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        StickerService service = new StickerService(client, new GuildResolver("123"));
        String file = Base64.getEncoder().encodeToString("png".getBytes(StandardCharsets.UTF_8));

        service.createGuildSticker(null, "Party", "Fun sticker", "party", file, "png", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.multipart()).isTrue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/guilds/123/stickers");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        assertThat(request.fields()).containsEntry("name", "Party");
        assertThat(request.fields()).containsEntry("description", "Fun sticker");
        assertThat(request.fields()).containsEntry("tags", "party");
        assertThat(request.files()).containsKey("file");
        assertThat(request.files().get("file")).containsExactly("png".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void rejectsStickerPathIdBeforeRequest() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        StickerService service = new StickerService(client, new GuildResolver("123"));

        assertThatThrownBy(() -> service.getSticker("not-a-snowflake"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("stickerId must be a Discord snowflake");
        assertThat(client.records).isEmpty();
    }

    @Test
    void rejectsStickerWithoutTags() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        StickerService service = new StickerService(client, new GuildResolver("123"));
        String file = Base64.getEncoder().encodeToString("png".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.createGuildSticker(null, "Party", "Fun sticker", " ", file, "png", "audit"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tags cannot be null");
        assertThat(client.records).isEmpty();
    }
}
