package dev.saseq.services;

import dev.saseq.services.support.GuildResolver;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.ScheduledEvent;
import net.dv8tion.jda.api.managers.ScheduledEventManager;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScheduledEventServiceExtendedTest {
    @Test
    void getGuildScheduledEventSupportsWithUserCount() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        ScheduledEventService service = new ScheduledEventService(null, client, new GuildResolver("123"));

        service.getGuildScheduledEvent(null, "456", "true");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.path()).isEqualTo("/guilds/123/scheduled-events/456");
        assertThat(request.query()).containsEntry("with_user_count", "true");
        assertThat(request.auditLogReason()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void editScheduledEventStatusUsesRestPatchWithAuditReason() {
        RecordingDiscordApiClient client = new RecordingDiscordApiClient("{}");
        JDA jda = mock(JDA.class);
        Guild guild = mock(Guild.class);
        ScheduledEvent event = mock(ScheduledEvent.class);
        ScheduledEventManager manager = mock(ScheduledEventManager.class);
        when(jda.getGuildById("123")).thenReturn(guild);
        when(guild.getScheduledEventById("456")).thenReturn(event);
        when(event.getManager()).thenReturn(manager);
        when(event.getStatus()).thenReturn(ScheduledEvent.Status.SCHEDULED);
        when(event.getName()).thenReturn("Town Hall");
        when(event.getId()).thenReturn("456");
        ScheduledEventService service = new ScheduledEventService(jda, client, new GuildResolver("123"));

        service.editScheduledEvent("123", "456", "2", null, null, null, null, "audit reason");

        RecordingDiscordApiClient.RecordedRequest request = client.last();
        assertThat(request.method()).isEqualTo("PATCH");
        assertThat(request.path()).isEqualTo("/guilds/123/scheduled-events/456");
        assertThat(request.auditLogReason()).isEqualTo("audit reason");
        assertThat((Map<String, Object>) request.body()).containsEntry("status", 2);
        verify(manager, never()).setStatus(any());
        verify(manager, never()).complete();
    }

    @Test
    void rejectsInvalidStatusTransitionWhenKnown() {
        assertThatThrownBy(() -> ScheduledEventService.validateStatusTransition(1, 3))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid scheduled event status transition");
    }
}
