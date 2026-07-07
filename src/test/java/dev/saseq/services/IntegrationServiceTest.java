package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IntegrationServiceTest {
    @Test
    void listGuildIntegrationsUsesManageGuildRoute() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("[]");
        IntegrationService service = new IntegrationService(client, new GuildResolver("guild"));

        service.listGuildIntegrations("guild");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/guilds/guild/integrations");
    }

    @Test
    void deleteGuildIntegrationSendsAuditReason() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("");
        IntegrationService service = new IntegrationService(client, new GuildResolver("guild"));

        service.deleteGuildIntegration("guild", "integration", "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("DELETE");
        assertThat(request.path()).isEqualTo("/guilds/guild/integrations/integration");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
    }
}
