package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.GuildResolver;
import dev.saseq.services.support.PermissionParser;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GuildPlanningServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void ensureRoleReturnsUnchangedForExistingMatch() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("[{\"id\":\"9\",\"name\":\"Member\"}]");
        GuildPlanningService service = service(client);

        String result = service.ensureRole(null, "Member", null, null, null, null, null, null, "audit");

        assertThat(result).contains("\"status\":\"unchanged\"");
        assertThat(client.records).hasSize(1);
        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/guilds/123/roles");
    }

    @Test
    void ensureRoleDryRunDoesNotMutate() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("[]");
        GuildPlanningService service = service(client);

        String result = service.ensureRole(null, "Member", null, null, null, null, null, "true", "audit");

        assertThat(result).contains("\"status\":\"planned\"");
        assertThat(client.records).hasSize(1);
        assertThat(client.last().method()).isEqualTo("GET");
    }

    @Test
    void previewGuildLayoutPlanDoesNotMutate() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        GuildPlanningService service = service(client);

        String result = service.previewGuildLayoutPlan(null, "{\"roles\":[{\"name\":\"Member\"}]}");

        assertThat(result).contains("\"status\":\"preview\"");
        assertThat(client.records).isEmpty();
    }

    @Test
    void applyGuildLayoutPlanRejectsDeletes() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        GuildPlanningService service = service(client);

        assertThatThrownBy(() -> service.applyGuildLayoutPlan(null, "{\"action\":\"delete\",\"roles\":[{\"id\":\"9\"}]}", "audit"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("delete or remove");
        assertThat(client.records).isEmpty();
    }

    @Test
    void applyGuildLayoutPlanReturnsBeforeAfterDiff() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(
                "{\"features\":[]}",
                "[]",
                "[]",
                "{\"id\":\"9\",\"name\":\"Member\"}",
                "{\"features\":[]}",
                "[{\"id\":\"9\",\"name\":\"Member\"}]",
                "[]");
        GuildPlanningService service = service(client);

        String result = service.applyGuildLayoutPlan(null, "{\"roles\":[{\"name\":\"Member\"}]}", "audit");

        assertThat(result).contains("\"before\"");
        assertThat(result).contains("\"after\"");
        assertThat(result).contains("\"diff\":\"changed\"");
        assertThat(client.records).hasSize(7);
        RecordingDiscordApiClient.RecordedRequest createRole = client.records.get(3);
        assertThat(createRole.method()).isEqualTo("POST");
        assertThat(createRole.path()).isEqualTo("/guilds/123/roles");
        assertThat(createRole.auditLogReason()).isEqualTo("audit");
    }


    @Test
    @SuppressWarnings("unchecked")
    void ensurePermissionOverwritePreservesExistingDenyWhenOnlyAllowChanges() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(
                "{\"permission_overwrites\":[{\"id\":\"456\",\"type\":0,\"allow\":\"0\",\"deny\":\"8\"}]}",
                "{}");
        GuildPlanningService service = service(client);

        service.ensurePermissionOverwrite("123", "456", "role", null, "16", null, null, null, "audit");

        assertThat(client.records).hasSize(2);
        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.path()).isEqualTo("/channels/123/permissions/456");
        assertThat(request.auditLogReason()).isEqualTo("audit");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("allow", "16");
        assertThat(payload).containsEntry("deny", "8");
    }
    private GuildPlanningService service(RecordingDiscordApiClient client) {
        return new GuildPlanningService(client, new GuildResolver("123"), objectMapper, new PermissionParser());
    }
}