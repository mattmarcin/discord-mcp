package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GuildSettingsServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void buildsModifyGuildPayloadWithCommunityFields() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"features\":[\"VERIFIED\",\"NEWS\"]}", "{}");
        GuildSettingsService service = new GuildSettingsService(client, new GuildResolver("guild"));

        service.editGuildSettings(
                "guild",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "rules",
                "updates",
                "safety",
                "en-US",
                "COMMUNITY,DISCOVERABLE",
                "Server description",
                "true",
                "audit reason");

        assertThat(client.records).hasSize(2);
        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/guild");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = payload(request);
        assertThat(payload).containsEntry("rules_channel_id", "rules");
        assertThat(payload).containsEntry("public_updates_channel_id", "updates");
        assertThat(payload).containsEntry("safety_alerts_channel_id", "safety");
        assertThat(payload).containsEntry("preferred_locale", "en-US");
        assertThat(payload).containsEntry("description", "Server description");
        assertThat(payload).containsEntry("premium_progress_bar_enabled", true);
        assertThat((List<String>) payload.get("features")).containsExactly("VERIFIED", "NEWS", "COMMUNITY", "DISCOVERABLE");
    }

    @Test
    void rejectsImmutableGuildFeatureBeforeMutation() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        GuildSettingsService service = new GuildSettingsService(client, new GuildResolver("guild"));

        assertThatThrownBy(() -> service.editGuildSettings(
                "guild",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "VERIFIED",
                null,
                null,
                "audit"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported mutable guild feature: VERIFIED");
        assertThat(client.records).isEmpty();
    }

    @Test
    void rejectsCommunityEnableWithoutRequiredChannels() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        GuildSettingsService service = new GuildSettingsService(client, new GuildResolver("guild"));

        assertThatThrownBy(() -> service.setCommunityFeatures("guild", "true", null, "updates", null, null, null, "audit"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rulesChannelId")
                .hasMessageContaining("publicUpdatesChannelId");
        assertThat(client.records).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(RecordingDiscordApiClient.RecordedRequest request) {
        return (Map<String, Object>) request.body();
    }
}
