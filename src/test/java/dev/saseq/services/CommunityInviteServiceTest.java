package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommunityInviteServiceTest {
    @Test
    @SuppressWarnings("unchecked")
    void createRoleGrantingInviteAddsRoleIds() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"code\":\"abc\"}");
        InviteService service = new InviteService(null, client, new ObjectMapper());

        service.createRoleGrantingInvite(null, "123", "456,789", "0", "5", "true", "true", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/123/invites");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = payload(request);
        assertThat(payload).containsEntry("max_age", 0);
        assertThat(payload).containsEntry("max_uses", 5);
        assertThat(payload).containsEntry("temporary", true);
        assertThat(payload).containsEntry("unique", true);
        assertThat((List<String>) payload.get("role_ids")).containsExactly("456", "789");
    }

    @Test
    void createRoleGrantingInviteRejectsInvalidRoleIdsBeforeMutation() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"code\":\"abc\"}");
        InviteService service = new InviteService(null, client, new ObjectMapper());

        assertThatThrownBy(() -> service.createRoleGrantingInvite(null, "123", "role1", null, null, null, null, "audit reason"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("roleIds must contain Discord snowflakes");
        assertThat(client.records).isEmpty();
    }

    @Test
    void createTargetedInviteBuildsCsvMultipart() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"code\":\"abc\"}");
        InviteService service = new InviteService(null, client, new ObjectMapper());

        service.createTargetedInvite(null, "123", "456,789\n101112", "3600", "10", "false", "true", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.multipart()).isTrue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/channels/123/invites");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        assertThat(request.fields().get("payload_json")).contains("\"max_age\":3600");
        assertThat(request.fields().get("payload_json")).contains("\"max_uses\":10");
        assertThat(request.fields().get("payload_json")).contains("\"temporary\":false");
        assertThat(request.fields().get("payload_json")).contains("\"unique\":true");
        assertThat(new String(request.files().get("target_users_file"), StandardCharsets.UTF_8))
                .isEqualTo("user_id\n456\n789\n101112\n");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(RecordingDiscordApiClient.RecordedRequest request) {
        return (Map<String, Object>) request.body();
    }
}