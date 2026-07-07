package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberAdminServiceTest {
    @Test
    void searchMembersRequiresQuery() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient();
        MemberAdminService service = new MemberAdminService(client, new GuildResolver("guild"));

        assertThatThrownBy(() -> service.searchMembers("guild", " ", "10"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("query cannot be null");
        assertThat(client.records).isEmpty();
    }

    @Test
    void getRoleMemberCountsUsesCompleteDiscordEndpoint() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{\"role1\":2,\"role2\":1}");
        MemberAdminService service = new MemberAdminService(client, new GuildResolver("guild"));

        String result = service.getRoleMemberCounts("guild", "role1,role2,role3");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/guilds/guild/roles/member-counts");
        assertThat(request.query()).isEmpty();
        assertThat(result).contains("role1: 2");
        assertThat(result).contains("role2: 1");
        assertThat(result).contains("role3: 0");
    }
}