package dev.saseq.services.support;

import net.dv8tion.jda.api.Permission;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.Locale;
import java.util.Map;

@Component
public class PermissionParser {
    private static final Map<String, Permission> DISCORD_PERMISSION_NAMES = Map.ofEntries(
            Map.entry("CREATE_INSTANT_INVITE", Permission.CREATE_INSTANT_INVITE),
            Map.entry("KICK_MEMBERS", Permission.KICK_MEMBERS),
            Map.entry("BAN_MEMBERS", Permission.BAN_MEMBERS),
            Map.entry("ADMINISTRATOR", Permission.ADMINISTRATOR),
            Map.entry("MANAGE_CHANNELS", Permission.MANAGE_CHANNEL),
            Map.entry("MANAGE_GUILD", Permission.MANAGE_SERVER),
            Map.entry("ADD_REACTIONS", Permission.MESSAGE_ADD_REACTION),
            Map.entry("VIEW_AUDIT_LOG", Permission.VIEW_AUDIT_LOGS),
            Map.entry("PRIORITY_SPEAKER", Permission.PRIORITY_SPEAKER),
            Map.entry("STREAM", Permission.VOICE_STREAM),
            Map.entry("VIEW_CHANNEL", Permission.VIEW_CHANNEL),
            Map.entry("SEND_MESSAGES", Permission.MESSAGE_SEND),
            Map.entry("SEND_TTS_MESSAGES", Permission.MESSAGE_TTS),
            Map.entry("MANAGE_MESSAGES", Permission.MESSAGE_MANAGE),
            Map.entry("EMBED_LINKS", Permission.MESSAGE_EMBED_LINKS),
            Map.entry("ATTACH_FILES", Permission.MESSAGE_ATTACH_FILES),
            Map.entry("READ_MESSAGE_HISTORY", Permission.MESSAGE_HISTORY),
            Map.entry("MENTION_EVERYONE", Permission.MESSAGE_MENTION_EVERYONE),
            Map.entry("USE_EXTERNAL_EMOJIS", Permission.MESSAGE_EXT_EMOJI),
            Map.entry("VIEW_GUILD_INSIGHTS", Permission.VIEW_GUILD_INSIGHTS),
            Map.entry("CONNECT", Permission.VOICE_CONNECT),
            Map.entry("SPEAK", Permission.VOICE_SPEAK),
            Map.entry("MUTE_MEMBERS", Permission.VOICE_MUTE_OTHERS),
            Map.entry("DEAFEN_MEMBERS", Permission.VOICE_DEAF_OTHERS),
            Map.entry("MOVE_MEMBERS", Permission.VOICE_MOVE_OTHERS),
            Map.entry("USE_VAD", Permission.VOICE_USE_VAD),
            Map.entry("CHANGE_NICKNAME", Permission.NICKNAME_CHANGE),
            Map.entry("MANAGE_NICKNAMES", Permission.NICKNAME_MANAGE),
            Map.entry("MANAGE_ROLES", Permission.MANAGE_ROLES),
            Map.entry("MANAGE_WEBHOOKS", Permission.MANAGE_WEBHOOKS),
            Map.entry("MANAGE_GUILD_EXPRESSIONS", Permission.MANAGE_GUILD_EXPRESSIONS),
            Map.entry("USE_APPLICATION_COMMANDS", Permission.USE_APPLICATION_COMMANDS),
            Map.entry("REQUEST_TO_SPEAK", Permission.REQUEST_TO_SPEAK),
            Map.entry("MANAGE_EVENTS", Permission.MANAGE_EVENTS),
            Map.entry("MANAGE_THREADS", Permission.MANAGE_THREADS),
            Map.entry("CREATE_PUBLIC_THREADS", Permission.CREATE_PUBLIC_THREADS),
            Map.entry("CREATE_PRIVATE_THREADS", Permission.CREATE_PRIVATE_THREADS),
            Map.entry("USE_EXTERNAL_STICKERS", Permission.MESSAGE_EXT_STICKER),
            Map.entry("SEND_MESSAGES_IN_THREADS", Permission.MESSAGE_SEND_IN_THREADS),
            Map.entry("USE_EMBEDDED_ACTIVITIES", Permission.USE_EMBEDDED_ACTIVITIES),
            Map.entry("MODERATE_MEMBERS", Permission.MODERATE_MEMBERS),
            Map.entry("VIEW_CREATOR_MONETIZATION_ANALYTICS", Permission.VIEW_CREATOR_MONETIZATION_ANALYTICS),
            Map.entry("USE_SOUNDBOARD", Permission.VOICE_USE_SOUNDBOARD),
            Map.entry("CREATE_GUILD_EXPRESSIONS", Permission.CREATE_GUILD_EXPRESSIONS),
            Map.entry("CREATE_EVENTS", Permission.CREATE_SCHEDULED_EVENTS),
            Map.entry("USE_EXTERNAL_SOUNDS", Permission.VOICE_USE_EXTERNAL_SOUNDS),
            Map.entry("SEND_VOICE_MESSAGES", Permission.MESSAGE_ATTACH_VOICE_MESSAGE),
            Map.entry("SET_VOICE_CHANNEL_STATUS", Permission.VOICE_SET_STATUS),
            Map.entry("SEND_POLLS", Permission.MESSAGE_SEND_POLLS),
            Map.entry("USE_EXTERNAL_APPS", Permission.USE_EXTERNAL_APPLICATIONS),
            Map.entry("PIN_MESSAGES", Permission.PIN_MESSAGES),
            Map.entry("BYPASS_SLOWMODE", Permission.BYPASS_SLOWMODE)
    );

    public String permissionsBitfieldFromNamesOrRaw(String permissionNames, String rawBitfield) {
        boolean hasNames = permissionNames != null && !permissionNames.isBlank();
        boolean hasRaw = rawBitfield != null && !rawBitfield.isBlank();
        if (hasNames && hasRaw) {
            throw new IllegalArgumentException("Cannot specify both raw bitfield and permission names for the same field");
        }
        if (hasRaw) {
            return parseRaw(rawBitfield).toString();
        }
        if (!hasNames) {
            return BigInteger.ZERO.toString();
        }

        BigInteger result = BigInteger.ZERO;
        for (String permissionName : permissionNames.split(",")) {
            String normalized = normalizePermissionName(permissionName);
            Permission permission = resolvePermission(normalized, permissionName.trim());
            result = result.or(BigInteger.valueOf(permission.getRawValue()));
        }
        return result.toString();
    }

    private Permission resolvePermission(String normalized, String original) {
        Permission discordPermission = DISCORD_PERMISSION_NAMES.get(normalized);
        if (discordPermission != null) {
            return discordPermission;
        }
        try {
            Permission jdaPermission = Permission.valueOf(normalized);
            if (jdaPermission == Permission.UNKNOWN) {
                throw new IllegalArgumentException("Invalid permission name: " + original);
            }
            return jdaPermission;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid permission name: " + original);
        }
    }

    private BigInteger parseRaw(String rawBitfield) {
        try {
            BigInteger parsed = new BigInteger(rawBitfield.trim());
            if (parsed.signum() < 0) {
                throw new IllegalArgumentException("Invalid permission bitfield: " + rawBitfield);
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid permission bitfield: " + rawBitfield);
        }
    }

    private String normalizePermissionName(String permissionName) {
        if (permissionName == null || permissionName.isBlank()) {
            throw new IllegalArgumentException("Invalid permission name: " + permissionName);
        }
        return permissionName.trim()
                .replaceAll("([a-z])([A-Z])", "$1_$2")
                .replaceAll("[^A-Za-z0-9]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_|_$", "")
                .toUpperCase(Locale.ROOT);
    }
}
