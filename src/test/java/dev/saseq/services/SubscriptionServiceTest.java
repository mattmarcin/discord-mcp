package dev.saseq.services;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubscriptionServiceTest {
    @Test
    void getSubscriptionUsesSkuAndSubscriptionIds() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        SubscriptionService service = new SubscriptionService(client);

        service.getSubscription("123", "456");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/skus/123/subscriptions/456");
        assertThat(request.query()).isEmpty();
    }
    @Test
    void listSubscriptionsRequiresUserIdForBotTokenQueries() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        SubscriptionService service = new SubscriptionService(client);

        assertThatThrownBy(() -> service.listSubscriptions("123", null, null, null, " "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("userId cannot be null");
        assertThat(client.records).isEmpty();
    }
}