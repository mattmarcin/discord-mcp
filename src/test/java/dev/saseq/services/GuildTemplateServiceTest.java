package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GuildTemplateServiceTest {
    @Test
    void syncGuildTemplateUsesPutRoute() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        GuildTemplateService service = new GuildTemplateService(client, new GuildResolver("123"));

        service.syncGuildTemplate(null, "abc123");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.path()).isEqualTo("/guilds/123/templates/abc123");
        assertThat(request.body()).isNull();
        assertThat(request.auditLogReason()).isNull();
    }
}
