package me.codeshare.shroudly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Base64

class ProtonWireGuardProfileTest {
    private val key = Base64.getEncoder().encodeToString(ByteArray(32) { it.toByte() })
    private fun config(extraInterface: String = "", extraPeer: String = "") = """
        [Interface]
        PrivateKey = $key
        Address = 10.2.0.2/32, fd00::2/128
        DNS = 10.2.0.1, fd00::1
        $extraInterface

        [Peer]
        PublicKey = $key
        AllowedIPs = 0.0.0.0/0, ::/0
        Endpoint = 149.22.88.58:51820
        PersistentKeepalive = 25
        $extraPeer
    """.trimIndent()

    @Test fun parsesProtonWireGuardProfile() {
        val parsed = ProtonWireGuardProfile.parse(config())
        assertEquals(2, parsed.addresses.size)
        assertEquals(listOf("10.2.0.1", "fd00::1"), parsed.dns)
        assertEquals("149.22.88.58", parsed.peer.endpointHost)
        assertEquals(51820, parsed.peer.endpointPort)
        assertEquals(25, parsed.peer.keepalive)
        assertEquals(2, parsed.peer.allowedIps.size)
    }

    @Test fun acceptsHostnameEndpointAndOptionalDns() {
        val parsed = ProtonWireGuardProfile.parse(config().replace("149.22.88.58:51820", "wg.example.net:443")
            .replace("DNS = 10.2.0.1, fd00::1", ""))
        assertEquals("wg.example.net", parsed.peer.endpointHost)
        assertEquals(443, parsed.peer.endpointPort)
        assertEquals(emptyList<String>(), parsed.dns)
    }

    @Test fun rejectsTunnelAddressNotSupportedByPinnedProTun() {
        assertThrows(IllegalArgumentException::class.java) {
            ProtonWireGuardProfile.parse(config().replace("10.2.0.2/32", "10.2.0.3/32"))
        }
    }

    @Test fun rejectsPresharedKeyNotSupportedBySdkApi() {
        assertThrows(IllegalArgumentException::class.java) {
            ProtonWireGuardProfile.parse(config(extraPeer = "PresharedKey = $key"))
        }
    }

    @Test fun rejectsBadKey() {
        assertThrows(IllegalStateException::class.java) {
            ProtonWireGuardProfile.parse(config().replace("PrivateKey = $key", "PrivateKey = invalid"))
        }
    }

    @Test fun rejectsOutOfRangePrefix() {
        assertThrows(IllegalArgumentException::class.java) {
            ProtonWireGuardProfile.parse(config().replace("Address = 10.2.0.2/32, fd00::2/128", "Address = 10.2.0.2/33"))
        }
    }

    @Test fun rejectsUnknownInterfaceSetting() {
        assertThrows(IllegalArgumentException::class.java) {
            ProtonWireGuardProfile.parse(config(extraInterface = "Table = auto"))
        }
    }

    @Test fun rejectsInvalidPort() {
        assertThrows(IllegalArgumentException::class.java) {
            ProtonWireGuardProfile.parse(config().replace("149.22.88.58:51820", "149.22.88.58:70000"))
        }
    }
}
