package dev.saseq.services.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GuildResolver {
    private final String defaultGuildId;

    public GuildResolver(@Value("${DISCORD_GUILD_ID:}") String defaultGuildId) {
        this.defaultGuildId = defaultGuildId == null ? "" : defaultGuildId.trim();
    }

    public String resolveGuildId(String guildId) {
        String resolved = guildId == null || guildId.isBlank() ? defaultGuildId : guildId.trim();
        if (resolved == null || resolved.isBlank()) {
            throw new IllegalArgumentException("guildId cannot be null");
        }
        return resolved;
    }
}
