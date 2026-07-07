package dev.saseq.services;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoleConnectionMetadataServiceTest {
    @Test
    void rejectsMoreThanFiveRecords() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        RoleConnectionMetadataService service = new RoleConnectionMetadataService(client, new ObjectMapper());
        String records = "[" +
                "{\"key\":\"a0\",\"type\":1,\"name\":\"A\",\"description\":\"D\"}," +
                "{\"key\":\"a1\",\"type\":1,\"name\":\"A\",\"description\":\"D\"}," +
                "{\"key\":\"a2\",\"type\":1,\"name\":\"A\",\"description\":\"D\"}," +
                "{\"key\":\"a3\",\"type\":1,\"name\":\"A\",\"description\":\"D\"}," +
                "{\"key\":\"a4\",\"type\":1,\"name\":\"A\",\"description\":\"D\"}," +
                "{\"key\":\"a5\",\"type\":1,\"name\":\"A\",\"description\":\"D\"}" +
                "]";

        assertThatThrownBy(() -> service.updateApplicationRoleConnectionMetadata("123", records))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most 5");
        assertThat(client.records).isEmpty();
    }
}