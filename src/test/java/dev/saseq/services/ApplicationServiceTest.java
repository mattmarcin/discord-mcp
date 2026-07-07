package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApplicationServiceTest {
    @Test
    void getCurrentApplicationUsesOauth2ApplicationsMe() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        ApplicationService service = new ApplicationService(client, new ObjectMapper());

        service.getCurrentApplication();

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/applications/@me");
        assertThat(request.query()).isEmpty();
        assertThat(request.body()).isNull();
    }
}