package me.codeshare.shroudly

import me.proton.vpn.core.api.ConnectionMode
import me.proton.vpn.core.api.InitialConfig
import me.proton.vpn.core.api.InterfaceConfig
import me.proton.vpn.core.api.IpNetworkPrefix
import me.proton.vpn.core.api.Peer
import me.proton.vpn.core.api.VpnProtocol
import java.net.Inet6Address
import java.net.InetAddress

/** Maps the supported Proton WireGuard profile subset to the official ProTUN SDK. */
fun ProtonWireGuardProfile.Parsed.toInitialConfig(): InitialConfig {
    require(peer.presharedKey == null) {
        "This ProTUN SDK revision does not expose WireGuard PresharedKey support."
    }
    require(addresses.any { it.address.hostAddress == "10.2.0.2" && it.length == 32 }) {
        "This ProTUN SDK revision assigns 10.2.0.2/32 to the tunnel; the profile address does not match."
    }
    val supportsIpv6 = addresses.any { it.address is Inet6Address } ||
        peer.allowedIps.any { it.address is Inet6Address }
    val endpointAddress = try {
        InetAddress.getByName(peer.endpointHost)
    } catch (e: Exception) {
        throw IllegalArgumentException("Could not resolve Proton endpoint.", e)
    }
    return InitialConfig(
        interfaceConfig = InterfaceConfig(
            supportInTunnelIPv6 = supportsIpv6,
            // ProTUN adds its own DNS addresses (10.2.0.1 and, for IPv6,
            // 2a07:b944::2:1); don't add duplicates from a standard .conf.
            customDns = dns.filterNot { server ->
                runCatching {
                    val ip = InetAddress.getByName(server)
                    ip == InetAddress.getByName("10.2.0.1") || ip == InetAddress.getByName("2a07:b944::2:1")
                }.getOrDefault(false)
            },
            routes = peer.allowedIps.map { IpNetworkPrefix(it.address, it.length) },
            mtu = mtu ?: 1460,
        ),
        peers = listOf(
            Peer(
                address = endpointAddress,
                ports = mapOf(VpnProtocol.WireGuardUdp to listOf(peer.endpointPort)),
                publicKeyX25519Base64 = peer.publicKey,
                priority = 0,
                id = "matdpi-proton-wireguard",
                exitLabel = null,
            )
        ),
        mode = ConnectionMode.NoLocalAgent(clientX25519PrivateKeyBase64 = privateKey),
    )
}
