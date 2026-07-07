package dev.saseq.services.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GuildResolverTest {
    @Test
    void usesDefaultGuildIdWhenInputMissing() {
        GuildResolver resolver = new GuildResolver("123");

        assertThat(resolver.resolveGuildId(null)).isEqualTo("123");
        assertThat(resolver.resolveGuildId("")).isEqualTo("123");
        assertThat(resolver.resolveGuildId("   ")).isEqualTo("123");
    }

    @Test
    void usesProvidedGuildIdBeforeDefault() {
        GuildResolver resolver = new GuildResolver("123");

        assertThat(resolver.resolveGuildId("456")).isEqualTo("456");
    }

    @Test
    void rejectsMissingGuildIdWhenNoDefaultExists() {
        GuildResolver resolver = new GuildResolver("");

        assertThatThrownBy(() -> resolver.resolveGuildId(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("guildId cannot be null");
    }
}
