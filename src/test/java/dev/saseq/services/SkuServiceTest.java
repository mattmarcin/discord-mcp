package dev.saseq.services;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SkuServiceTest {
    @Test
    void listSkusUsesApplicationRoute() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        SkuService service = new SkuService(client);

        service.listSkus("123");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/applications/123/skus");
        assertThat(request.query()).isEmpty();
    }
}