# Proton shared-TUN adapter design

This document records a possible future shared-TUN architecture discovered in Proton's public ProTUN core. It is not the architecture used by the current MatDPI integration.

## Pinned upstream evidence

- `ProtonVPN/protun`: `1829b00a27071ae3a3ad3f6c791add88c5c6eaec`
- `src/api/connection_unix.rs`: public UniFFI constructor
  `Connection.unix_connect(config, tun_fd, state_change_callback,
  event_callback, socket_fd_available_callback, cache)`.
- The constructor's documentation says the connection takes ownership of
  the supplied TUN FD.
- `src/connection/mio/tun_unix.rs`: `File::from_raw_fd(fd)` takes ownership
  in the native stream wrapper.
- `src/api/connection_unix.rs`: `OnSocketFdAvailableCallback` is specifically
  intended to let Android protect the server socket from routing via TUN.
- `vpn-core-android/vpn-core-rust/build.gradle.kts` enables the Rust
  `android` and `uniffi` features and generates Kotlin bindings.
- The stock Android service's `ConnectionManager.kt` establishes a TUN,
  calls `detachFd()`, and passes the resulting descriptor to
  `Connection.unixConnect`; it updates the descriptor with
  `updateUnixTun(TunStreamInfo.TunFd(...))` after interface replacement.

## Proposed MatDPI lifecycle

1. The MatDPI `VpnService` remains the only component that requests VPN
   permission and establishes the device TUN.
2. The selected engine mode configures the same `VpnService.Builder` and
   establishes the TUN once.
3. In Proton mode, call `ParcelFileDescriptor.detachFd()` and pass that
   descriptor to the UniFFI `Connection.unixConnect` constructor. Rust owns
   the descriptor after transfer; MatDPI must not close or reuse it.
4. Implement `OnSocketFdAvailableCallback` with the owning service's
   `protect(socketFd)` method.
5. Implement `PersistentCache` using encrypted storage for certificate,
   private-key and session entries. Never persist these values in Git or logs.
6. Retain callbacks and connection handles until a complete disconnect.
   Disconnect and join the native connection before service teardown.
7. On TUN replacement, pass a newly detached descriptor through
   `updateUnixTun(TunStreamInfo.TunFd(fd))` and preserve clear ownership.
8. Forward Android network changes through the ProTun connection's
   connectivity callback; protect every newly created peer socket.

## Required connection data

The low-level ProTun engine needs a valid `InitialConnectionConfig` with
peer records and a connection mode. Proton's stock application obtains:

- the X25519 private key through `CertificateRepository.getX25519Key(sessionId)`;
- peer endpoints, X25519 public keys, ports/transports and server identity
  through `PreparePeersForConnectionProTun` using server/API configuration;
- account/session state from Proton's wider authentication/client stack.

Therefore, integrating the transport constructor does not by itself provide
Proton login, API access, server selection, certificate refresh or peer
metadata. These must be implemented against officially permitted interfaces
and their service/API terms, with secure storage and license review.

## Exclusive engine modes

Only one engine can consume a TUN's IP packets:

- DPI: MatDPI TUN -> hev-socks5-tunnel -> Shroudly C engine.
- Proton: MatDPI TUN -> ProTun Rust connection -> Proton peer.

The first release must make these modes mutually exclusive. Stop the active
consumer, release its FD and sockets, then transfer/re-establish the TUN for
the next consumer. Do not share one FD with hev and ProTun concurrently.
This design does not demonstrate a way to chain Shroudly DPI packet
transformations into ProTun's encrypted tunnel.

## Acceptance criteria before enabling Proton mode

- Matching pinned Rust source and generated Kotlin UniFFI bindings.
- One TUN owner and exactly one FD owner at every state transition.
- Peer sockets protected so they cannot loop into the VPN TUN.
- Valid, refreshable account/session, key and peer configuration.
- Encrypted persistent cache and zero secrets in diagnostics/logs.
- Tested connect, reconnect, network switch, permission revoke, service kill,
  FD replacement and disconnect paths.
- Proven real packet flow on device before showing the mode as connected.
- GPL-3.0 and transitive dependency notices/source obligations reviewed.

## Status

The current MatDPI branch takes a different, simpler path: it builds the
official Android SDK as isolated AARs and uses the SDK's stock
`ProTunVpnService` as a mutually exclusive VPN mode. MatDPI stops its own
VPN or proxy service before starting Proton. The current adapter maps a
manually imported WireGuard UDP profile to the official SDK's
`InitialConfig`; it does not use the low-level shared-TUN API described
above.

This shared-TUN design remains a possible future optimization if MatDPI later
needs a single VPNService owner. It is not implemented. The SDK build,
Kotlin compilation and unit-test CI must pass before the current source
integration is considered verified. No APK or device connection test has
been performed.
