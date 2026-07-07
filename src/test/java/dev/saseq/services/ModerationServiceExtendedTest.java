package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ModerationServiceExtendedTest {
    @Test
    @SuppressWarnings("unchecked")
    void bulkBanSendsPayloadAndAuditReasonAfterConfirm() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"banned_users\":[\"1\"],\"failed_users\":[]}");
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));

        service.bulkBan("guild", "1,2", "3600", "audit reason", "CONFIRM");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/guilds/guild/bulk-ban");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("user_ids", java.util.List.of("1", "2"));
        assertThat(payload).containsEntry("delete_message_seconds", 3600);
    }

    @Test
    void bulkBanRequiresConfirm() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));

        assertThatThrownBy(() -> service.bulkBan("guild", "1", "0", "audit", "yes"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CONFIRM");
        assertThat(client.records).isEmpty();
    }

    @Test
    void bulkBanRejectsMoreThanTwoHundredUsers() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));
        String userIds = IntStream.rangeClosed(1, 201)
                .mapToObj(String::valueOf)
                .collect(Collectors.joining(","));

        assertThatThrownBy(() -> service.bulkBan("guild", userIds, "0", "audit", "CONFIRM"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most 200");
        assertThat(client.records).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void beginPruneSendsJsonBodyAfterConfirm() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"pruned\":3}");
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));

        service.beginPrune("guild", "14", "true", "role1,role2", "audit reason", "CONFIRM");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/guilds/guild/prune");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        assertThat(request.query()).isEmpty();
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("days", 14);
        assertThat(payload).containsEntry("compute_prune_count", true);
        assertThat(payload).containsEntry("include_roles", java.util.List.of("role1", "role2"));
    }

    @Test
    void getPruneCountKeepsDiscordQueryShape() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"pruned\":3}");
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));

        service.getPruneCount("guild", "14", "role1,role2");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/guilds/guild/prune");
        assertThat(request.query()).containsEntry("days", "14");
        assertThat(request.query()).containsEntry("include_roles", "role1,role2");
    }

    @Test
    void beginPruneRequiresConfirm() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));

        assertThatThrownBy(() -> service.beginPrune("guild", "7", "true", null, "audit", "yes"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("CONFIRM");
        assertThat(client.records).isEmpty();
    }

    @Test
    void beginPruneRejectsInvalidComputeFlag() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        ModerationService service = new ModerationService(null, client, new GuildResolver("guild"));

        assertThatThrownBy(() -> service.beginPrune("guild", "7", "maybe", null, "audit", "CONFIRM"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("true or false");
        assertThat(client.records).isEmpty();
    }
}