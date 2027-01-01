# Proton VPN integration feasibility

## Inspected upstream revisions

| Component | Revision | License observed |
|---|---|---|
| `ProtonVPN/android-app` | `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8` | GPL-3.0 repository metadata |
| `ProtonVPN/protun` | `1829b00a27071ae3a3ad3f6c791add88c5c6eaec` | GPL-3.0 headers and LICENSE |
| `ProtonVPN/android-vpn-rust` | `425d0fac7409a3607f52f372973d45816d957eaf` | GPL-3.0 |
| `ProtonVPN/wireguard-android` | `26822ec4034fe69ed19490b346f69a28c17c0a77` | Apache-2.0 repository metadata |

These are pinned observations, not a claim that the current default branches
will remain at these revisions.

## What the official Android app does

The official Android client is a full multi-module application (2,824 files
at the inspected revision), not a small drop-in SDK. It selects between two
backend implementations:

- **WireGuard:** Proton's `WireguardBackend` invokes
  `GoBackend.setState(UP)`. The inspected Proton GoBackend starts its own
  `VpnService`, builds a `VpnService.Builder`, calls `builder.establish()`,
  detaches that TUN FD and passes it to native `wgTurnOn(..., tunFd, ...)`.
  Its ordinary `setState` API does not accept a pre-existing TUN FD.
- **ProTun:** the app's `ProTunBackend` constructs a Proton connection config
  (peers, session key, allowed IP routes, DNS, MTU and mode) and calls
  `ProtonVpnCore.connectionManager.connect(config)`. The stock Android
  wrapper starts `ProTunVpnService`, whose `EstablishTunImpl` also calls
  `VpnService.Builder.establish()` before passing the FD to Rust.

Neither stock app-level backend can simply be started alongside MatDPI's
existing VPN service. However, the low-level ProTun API contains a more useful
integration point, described below.

## Confirmed shared-TUN entry point in ProTun

The official `ProtonVPN/protun` source at
`1829b00a27071ae3a3ad3f6c791add88c5c6eaec` exposes a public Unix constructor
in:

- `src/api/connection_unix.rs`: `Connection::unix_connect(..., tun_fd:
  Option<i32>, ...)`, exported through UniFFI when the `unix`/`android`
  features are enabled. Its source documentation explicitly says the
  connection takes ownership of the supplied TUN file descriptor.
- `src/connection/mio/tun_unix.rs`: wraps the raw descriptor using
  `File::from_raw_fd(fd)`, confirming that Rust owns and closes that FD.
- `src/api/connection_unix.rs`: also exports
  `OnSocketFdAvailableCallback`; its documentation says Android uses this
  callback to protect the VPN peer socket from being routed back into the TUN.
- `vpn-core-android/vpn-core-rust/build.gradle.kts`: enables the Rust
  `android` and `uniffi` features and generates Kotlin bindings.
- The stock wrapper's `ConnectionManager.kt` demonstrates the standard
  lifecycle: create the TUN, call `detachFd()`, pass that raw FD to
  `Connection.unixConnect`, then use `updateUnixTun(TunStreamInfo.TunFd(...))`
  when the interface is replaced.

This means a custom MatDPI-owned `VpnService` can, in principle, build its
single TUN, detach its FD and give that FD to ProTun's low-level constructor.
The stock `ProTunVpnService` does not need to be the TUN owner for this
architecture. This is a real source-level integration boundary, not a
hypothetical SOCKS adapter.

### Required adapter contract

A MatDPI ProTun adapter would have to:

1. Configure the single MatDPI `VpnService.Builder` with ProTun's interface
   addresses, routes, DNS, MTU and app include/exclude rules before calling
   `establish()`. The Rust `InitialConnectionConfig` carries peers and
   connection mode; in the stock Android implementation, interface setup is
   performed by the Kotlin `EstablishTun` use case.
2. Transfer ownership exactly once: call `ParcelFileDescriptor.detachFd()`
   and pass the returned raw FD to `Connection.unixConnect`. Do not close or
   reuse that descriptor in the MatDPI service after transfer.
3. Implement `OnSocketFdAvailableCallback` by calling the owning
   `VpnService.protect(socketFd)`, so Proton's encrypted peer sockets remain
   outside the TUN they carry.
4. Implement `PersistentCache` for Proton's sensitive cache entries
   (certificate, private key and API session), using encrypted/secure storage.
5. Keep references to the callbacks and native connection for their full
   lifecycle. Call the connection's disconnect-and-wait path before service
   teardown; handle FD replacement through `updateUnixTun`, network changes,
   process/service death and reconnect.
6. Build the Kotlin UniFFI binding from the matching pinned ProTun source and
   verify that the generated API exposes the expected constructor/callback
   signatures. Do not mix an arbitrary generated AAR with another Rust source
   revision.

## Important limit: ProTun and the DPI tunnel are alternative TUN consumers

The shared-FD API does **not** make two independent packet engines safely
consume the same TUN simultaneously.

Shroudly's path hands the TUN FD to `hev-socks5-tunnel`, which reads packets
and converts them into local SOCKS connections for the C DPI engine. ProTun's
path hands the TUN FD to `Connection.unix_connect`, whose Rust engine reads
and writes the IP packets and encrypts traffic to Proton peers.

One FD must have one clear packet-processing owner. Therefore the realistic
first implementation is two exclusive modes under the **same MatDPI
VpnService**:

- **DPI mode:** TUN FD -> hev-socks5-tunnel -> Shroudly C engine.
- **Proton mode:** TUN FD -> ProTun Rust connection -> Proton peer.

Switching modes means stopping the current consumer, releasing its FD and
sockets, then establishing or transferring the TUN to the next consumer. A
smart selector can compare modes sequentially using health/latency/throughput
measurements; it must not claim simultaneous dual-tunnel operation. This
design does not yet prove that Shroudly DPI transformations can be chained
inside ProTun's encrypted peer transport. That would be a separate, deeper
network-layer project and is not exposed as a ready-made API here.

## Proton account, key and peer data are separate work

The low-level ProTun constructor is only the transport engine. It does not
replace Proton's account/authentication and server-configuration layer.

The official app source shows that the ProTun path also needs:

- a Proton account/session and a current X25519 client private key (the app
  obtains it through `CertificateRepository.getX25519Key(sessionId)`);
- a valid set of peer records containing entry IPs, peer public keys,
  supported ports/transports and server identity (the app builds these in
  `PreparePeersForConnectionProTun`);
- a secure persistent cache and correct key/certificate refresh behavior;
- connection-state, event, socket-protection and network-change handling.

The app's account, API and server-selection implementation is substantial.
No assumption is made that an arbitrary third-party client may reuse Proton's
service endpoints or account flow without checking Proton's applicable API
terms and policies. That must be investigated before implementing login or
embedding credentials.

## Recommended integration decision

- Do **not** integrate the stock Proton `VpnService` or stock WireGuard
  `GoBackend` as a second VPN service.
- Prefer evaluating the low-level ProTun `Connection.unix_connect` API for a
  Proton mode owned by MatDPI's existing service.
- Keep the Shroudly DPI mode separate and mutually exclusive with ProTun until
  an actual supported packet-level chaining design exists.
- Do not display Proton as connected until authentication, valid peer data,
  protected sockets, data flow and teardown have all been tested.

## Licensing

The Proton Android app, ProTun and Android Rust wrapper carry GPL-3.0 notices
or metadata. Importing or linking these components requires a component-level
license and dependency review, preserving notices and meeting the applicable
corresponding-source obligations. The inspected Proton WireGuard fork declares
Apache-2.0 separately. Do not assume one repository's top-level license
covers every dependency.

## Current MatDPI implementation status (2027-01-01)

The repository now has a real source integration path, beyond a source-only pin:

- The official ProTUN Android SDK is built as two AARs in its own Gradle 8.14.3 invocation and consumed by the MatDPI app. The MatDPI app's Gradle 9.7.1 / AGP 9.4.1 graph does not include the upstream Gradle project directly.
- A build script creates a temporary Cargo.lock and pins a compatible Proton dependency family. This was necessary because the unpinned Proton registry ranges resolved incompatible `proton-os-interface` versions and produced Rust trait errors.
- The app initializes `ProtonVpnCore` from its Application class, provides a notification factory and an AES-GCM Android Keystore cache cipher.
- A manual WireGuard profile is parsed, encrypted at rest and mapped to `InitialConfig` / `ConnectionMode.NoLocalAgent`. The current adapter rejects unsupported PresharedKey profiles and requires the SDK's fixed `10.2.0.2/32` tunnel address.
- Settings has VPN permission handling and Proton connect/disconnect controls.
- Proton and Shroudly are exclusive VPN modes. The Shroudly VPN or proxy service is stopped before Proton starts; the stock ProTUN service owns the TUN. This is not a shared-TUN design.

The following remain unverified or out of scope:

- The Proton AAR build and MatDPI Kotlin/unit-test CI must pass before source/build integration is confirmed.
- No APK is built, as requested.
- No physical-device test has confirmed packet flow, DNS, IPv4/IPv6, reconnection, service revocation or disconnect cleanup.
- No Proton account login, subscription validation, server discovery, automatic key refresh, Stealth or WireGuard TCP flow is implemented. The current path is manual WireGuard UDP profile import only.
- GPL-3.0 distribution obligations still require review.

Do not describe Proton as fully functional or production-ready until CI and device-level connection tests pass.
