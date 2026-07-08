package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleServiceAdvancedTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void modifyRolePositionsSendsJsonArrayAndAuditReason() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("[]");
        RoleService service = new RoleService(null, client, new GuildResolver("guild"), objectMapper);

        service.modifyRolePositions("guild", "[{\"id\":\"123\",\"position\":2}]", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/guild/roles");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        JsonNode payload = (JsonNode) request.body();
        assertThat(payload.isArray()).isTrue();
        assertThat(payload.get(0).get("id").asText()).isEqualTo("123");
        assertThat(payload.get(0).get("position").asInt()).isEqualTo(2);
    }

    @Test
    void modifyRolePositionsRejectsInvalidIdsBeforeMutation() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("[]");
        RoleService service = new RoleService(null, client, new GuildResolver("guild"), objectMapper);

        assertThatThrownBy(() -> service.modifyRolePositions("guild", "[{\"id\":\"role1\",\"position\":2}]", "audit reason"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id must be a Discord snowflake");
        assertThat(client.records).isEmpty();
    }

    @Test
    void modifyRolePositionsRejectsMissingPositionBeforeMutation() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("[]");
        RoleService service = new RoleService(null, client, new GuildResolver("guild"), objectMapper);

        assertThatThrownBy(() -> service.modifyRolePositions("guild", "[{\"id\":\"123\"}]", "audit reason"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("requires position");
        assertThat(client.records).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void editRoleAdvancedSendsRestOnlyFields() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        RoleService service = new RoleService(null, client, new GuildResolver("guild"), objectMapper);

        service.editRoleAdvanced(
                "guild",
                "123",
                "Mods",
                "8",
                "16711680",
                "{\"primary_color\":16711680}",
                "true",
                "false",
                " ",
                "\u2B50",
                "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/guild/roles/123");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = (Map<String, Object>) request.body();
        assertThat(payload).containsEntry("name", "Mods");
        assertThat(payload).containsEntry("permissions", "8");
        assertThat(payload).containsEntry("color", 16711680);
        assertThat(payload).containsEntry("hoist", true);
        assertThat(payload).containsEntry("mentionable", false);
        assertThat(payload).containsEntry("icon", null);
        assertThat(payload).containsEntry("unicode_emoji", "\u2B50");
        assertThat(((JsonNode) payload.get("colors")).get("primary_color").asInt()).isEqualTo(16711680);
    }

    @Test
    void editRoleAdvancedRejectsEmptyPayload() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        RoleService service = new RoleService(null, client, new GuildResolver("guild"), objectMapper);

        assertThatThrownBy(() -> service.editRoleAdvanced("guild", "123", null, null, null, null, null, null, null, null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("At least one role field");
        assertThat(client.records).isEmpty();
    }
}