package dev.saseq.services.support;

import net.dv8tion.jda.api.Permission;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PermissionParserTest {
    private final PermissionParser parser = new PermissionParser();

    @Test
    void parsesCsvPermissionNames() {
        String bitfield = parser.permissionsBitfieldFromNamesOrRaw("VIEW_CHANNEL,SEND_MESSAGES", null);

        BigInteger expected = BigInteger.valueOf(Permission.VIEW_CHANNEL.getRawValue())
                .or(BigInteger.valueOf(Permission.MESSAGE_SEND.getRawValue()));
        assertThat(bitfield).isEqualTo(expected.toString());
    }

    @Test
    void acceptsLegacyJdaPermissionNames() {
        String bitfield = parser.permissionsBitfieldFromNamesOrRaw("MESSAGE_SEND,VOICE_CONNECT", null);

        BigInteger expected = BigInteger.valueOf(Permission.MESSAGE_SEND.getRawValue())
                .or(BigInteger.valueOf(Permission.VOICE_CONNECT.getRawValue()));
        assertThat(bitfield).isEqualTo(expected.toString());
    }

    @Test
    void preservesRawBitfieldCompatibility() {
        assertThat(parser.permissionsBitfieldFromNamesOrRaw(null, "12345678901234567890"))
                .isEqualTo("12345678901234567890");
    }

    @Test
    void rejectsUnknownPermissionName() {
        assertThatThrownBy(() -> parser.permissionsBitfieldFromNamesOrRaw("VIEW_CHANNEL,NOT_REAL", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid permission name: NOT_REAL");
    }

    @Test
    void rejectsUnknownJdaPlaceholder() {
        assertThatThrownBy(() -> parser.permissionsBitfieldFromNamesOrRaw("UNKNOWN", null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid permission name: UNKNOWN");
    }

    @Test
    void parsesPermissionAboveLongRange() {
        BigInteger highPermission = BigInteger.ONE.shiftLeft(70);

        assertThat(parser.permissionsBitfieldFromNamesOrRaw(null, highPermission.toString()))
                .isEqualTo(highPermission.toString());
    }

    @Test
    void rejectsBothNamesAndRaw() {
        assertThatThrownBy(() -> parser.permissionsBitfieldFromNamesOrRaw("VIEW_CHANNEL", "1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Cannot specify both");
    }
}
