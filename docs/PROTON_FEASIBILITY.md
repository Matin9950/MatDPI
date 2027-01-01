# Proton VPN integration feasibility

## Inspected upstream baseline

Repository: `ProtonVPN/android-app`
Branch: `master`
Commit inspected: `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8`
License metadata: GPL-3.0

At this revision the repository tree contains **2,824 files** and is a complete
Android client, not a small transport-only SDK. Its Gradle settings include
the full app plus baseline-profile, observability, testing and tooling modules.
The settings also apply Proton's `include-core-build` plugin (version
`1.3.0`), whose configuration resolves Proton Core source/build from
`ProtonMail/protoncore_android` by default, with optional commit/branch pins.

The app's own source shows two backend implementations selected by
`ProtonVpnBackendProvider`:

- `WireguardBackend`: uses WireGuard's `GoBackend`, a
  `WireguardWrapperService : GoBackend.VpnService()`, and a separate
  `BIND_VPN_SERVICE` service declaration in Proton's manifest.
- `ProTunBackend`: uses Proton's
  `ProtonVpnCore.connectionManager.connect(config)` and disconnect lifecycle,
  plus Proton-specific peers, session identity, certificates, allowed IPs and
  packet-capture integration.

Both are constructed as implementations of Proton's internal app-level
`VpnBackend` abstraction, selected by Proton's
`ProtonVpnBackendProvider`. The app also depends on Proton-specific
WireGuard, GoVPN library and Proton VPN Core artifacts. This makes extraction
a dependency/lifecycle exercise, not a matter of adding one Maven dependency.

The Proton WireGuard backend uses the fork
`ProtonVPN/wireguard-android`, inspected at commit
`26822ec4034fe69ed19490b346f69a28c17c0a77` on
`release/1.0.20211029` (repository metadata: Apache-2.0). In that
`GoBackend`, `setState(UP)` starts its `VpnService`, creates a
`VpnService.Builder`, configures addresses/routes/DNS, calls
`builder.establish()`, detaches the resulting TUN file descriptor, and passes
it to the native `wgTurnOn(..., tunFd, ...)` entry point. The inspected
backend API does not accept a pre-existing TUN file descriptor in place of
creating its own.

## Relevance to MatDPI

The inspected Proton application source exposes its own VPN backend lifecycle.
The WireGuard path explicitly owns a `VpnService` through
`WireguardWrapperService`. The inspected app-level ProTun backend calls
ProtonVpnCore's connection manager with Proton tunnel configuration. Its
`ConnectionParamsProTun` creates an `InitialConfig` containing an
`InterfaceConfig` with allowed IP routes (normally full-tunnel routes
`0.0.0.0/0` and `::/0`, subject to user split-tunnel settings), DNS and MTU,
then selects `ConnectionMode.NoLocalAgent`. This is a VPN interface/tunnel
configuration, not an exposed local SOCKS5 listener. The source inspected
does not show a public API that accepts packets from MatDPI's already-
established TUN.

Therefore, the following are **not established**:

- that either Proton backend can be used as an outbound transport behind
  MatDPI's existing TUN;
- that Proton Core offers a supported TUN-less or local-proxy integration API;
- that the Android application backends can be extracted without importing
  substantial Proton app/core infrastructure;
- that a reliable, supported session/authentication flow can be embedded in a
  differently branded app using only a small subset of source.

This is not proof that integration is impossible. It means the inspected
application-level source does not establish a safe drop-in adapter.

## Required next investigation before code import

1. Inspect the exact public API and implementation of
   `me.proton.vpn.core.api.ProtonVpnCore` in the matching Proton Core release
   (`proton-vpn-core-version = 37.0.0` in the inspected app's version catalog,
   plus the matching internal core artifact/build pin).
2. Determine who creates and owns the Android TUN in ProTun mode, how
   `VpnService.Builder.establish()` is reached, and whether a supported
   packet-injection/forwarding API exists.
3. The inspected WireGuard GoBackend does not accept an external TUN fd through
   its public `setState` path. Any adaptation must deliberately change that
   contract, prove ownership and shutdown behavior, and avoid establishing a
   second Android VPN. Also inspect ProtonVpnCore's implementation behind
   `ConnectionMode.NoLocalAgent` to establish where its TUN is created and
   whether it has a documented packet-injection/forwarding boundary. Do not
   fork or patch it on assumption alone.
4. Identify whether Proton's authentication, certificates, server metadata,
   session and configuration APIs are intended for reuse by third-party
   clients, and what service/API terms apply in addition to the source license.
5. Produce a small technical proof-of-concept **without building an APK**:
   API-level design, lifecycle proof, and source-level unit tests only.
6. If no supported shared-TUN boundary is available, keep Proton and MatDPI
   as mutually exclusive VPN modes, or do not claim Proton engine integration.
   Never attempt to start both VPN services as if Android allowed both to own
   the device TUN.

## Licensing

The Proton Android repository declares GPL-3.0. Any covered source imported
into MatDPI needs GPL-3.0-compliant distribution, notices and corresponding
source obligations. The matching Proton Core implementation and every
transitive dependency must be reviewed separately; do not assume the app's
top-level license alone describes every included component.

## Current status

No Proton source, library dependency, backend, service, authentication code,
or adapter has been added to MatDPI. No Proton tunnel has been started or
tested. The next safe milestone is to establish the Core/TUN boundary before
choosing an integration architecture.
