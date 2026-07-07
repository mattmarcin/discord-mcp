package dev.saseq.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.saseq.services.support.GuildResolver;
import dev.saseq.services.support.PermissionParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OnboardingServiceTest {
    private static final String GUILD_ID = "guild";
    private static final String ADMINISTRATOR = "8";
    private static final String VIEW_AND_SEND = "3072";
    private static final String SEND_MESSAGES = "2048";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void validateOnboardingRequiresSevenDefaultChannelsWhenEnabled() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        OnboardingService service = service(client);

        assertThatThrownBy(() -> service.validateOnboardingPlan(GUILD_ID, "[]", "1,2,3,4,5,6", "true", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 7");
        assertThat(client.records).isEmpty();
    }

    @Test
    void validateOnboardingRequiresFiveEveryoneSendableChannelsWhenEnabled() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(channelsWithDeniedSend("1", "2", "3"), roles(VIEW_AND_SEND));
        OnboardingService service = service(client);

        assertThatThrownBy(() -> service.validateOnboardingPlan(GUILD_ID, "[]", defaultChannels(), "true", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least 5")
                .hasMessageContaining("1, 2, 3");
        assertThat(client.records).hasSize(2);
    }

    @Test
    void validateOnboardingReportsViolatingChannelIds() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(channelsWithDeniedSend("2", "4", "6"), roles(VIEW_AND_SEND));
        OnboardingService service = service(client);

        assertThatThrownBy(() -> service.validateOnboardingPlan(GUILD_ID, "[]", defaultChannels(), "true", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Violating channel IDs: 2, 4, 6");
    }

    @Test
    void validateAdvancedModeCountsQuestionChannelsTowardRequirements() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(channelsWithDeniedSend(), roles(VIEW_AND_SEND));
        OnboardingService service = service(client);
        String promptsJson = "[{\"id\":\"prompt1\",\"options\":[{\"id\":\"option1\",\"channel_ids\":[\"5\",\"6\",\"7\"]}]}]";

        String result = service.validateOnboardingPlan(GUILD_ID, promptsJson, "1,2,3,4", "true", "1");

        assertThat(result).contains("valid");
        assertThat(client.records).hasSize(2);
    }

    @Test
    void validateOnboardingTreatsAdministratorAsSendable() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(channelsWithDeniedSend("1", "2", "3", "4", "5", "6", "7"), roles(ADMINISTRATOR));
        OnboardingService service = service(client);

        String result = service.validateOnboardingPlan(GUILD_ID, "[]", defaultChannels(), "true", null);

        assertThat(result).contains("valid");
    }

    @Test
    void modifyOnboardingAcceptsPromptJson() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient(channelsWithDeniedSend(), roles(VIEW_AND_SEND, "role1"), "{}");
        OnboardingService service = service(client);
        String promptsJson = "[{\"id\":\"prompt1\",\"title\":\"Choose a role\",\"options\":[{\"id\":\"option1\",\"role_ids\":[\"role1\"],\"channel_ids\":[\"1\"]}]}]";

        service.modifyOnboarding(GUILD_ID, promptsJson, defaultChannels(), "true", "0", "audit reason");

        assertThat(client.records).hasSize(3);
        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PUT");
        assertThat(request.path()).isEqualTo("/guilds/guild/onboarding");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        Map<String, Object> payload = payload(request);
        assertThat(payload).containsEntry("enabled", true);
        assertThat(payload).containsEntry("mode", 0);
        assertThat((List<?>) payload.get("default_channel_ids")).isEqualTo(List.of("1", "2", "3", "4", "5", "6", "7"));
        JsonNode prompts = (JsonNode) payload.get("prompts");
        assertThat(prompts.get(0).get("id").asText()).isEqualTo("prompt1");
        assertThat(prompts.get(0).get("options").get(0).get("role_ids").get(0).asText()).isEqualTo("role1");
    }

    private OnboardingService service(RecordingDiscordApiClient client) {
        return new OnboardingService(client, new GuildResolver(GUILD_ID), objectMapper, new PermissionParser());
    }

    private String defaultChannels() {
        return IntStream.rangeClosed(1, 7)
                .mapToObj(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private String channelsWithDeniedSend(String... deniedChannelIds) {
        Set<String> denied = Set.of(deniedChannelIds);
        return IntStream.rangeClosed(1, 7)
                .mapToObj(id -> channelJson(String.valueOf(id), denied.contains(String.valueOf(id))))
                .collect(Collectors.joining(",", "[", "]"));
    }

    private String channelJson(String channelId, boolean denySendMessages) {
        if (!denySendMessages) {
            return "{\"id\":\"" + channelId + "\",\"permission_overwrites\":[]}";
        }
        return "{\"id\":\"" + channelId + "\",\"permission_overwrites\":[{\"id\":\"guild\",\"type\":0,\"allow\":\"0\",\"deny\":\"" + SEND_MESSAGES + "\"}]}";
    }

    private String roles(String everyonePermissions, String... extraRoleIds) {
        String extraRoles = Set.of(extraRoleIds).stream()
                .map(roleId -> ",{\"id\":\"" + roleId + "\",\"permissions\":\"0\"}")
                .collect(Collectors.joining());
        return "[{\"id\":\"guild\",\"permissions\":\"" + everyonePermissions + "\"}" + extraRoles + "]";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> payload(RecordingDiscordApiClient.RecordedRequest request) {
        return (Map<String, Object>) request.body();
    }
}
