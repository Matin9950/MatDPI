# Official ProtonVPN Android integration

## Upstream source and licensing

MatDPI uses the official Proton ProTUN repository as its engine source:

- Repository: https://github.com/ProtonVPN/protun
- Pinned commit: `1829b00a27071ae3a3ad3f6c791add88c5c6eaec`
- Submodule: `third_party/proton-protun`
- Android SDK: `vpn-core-android/`
- License: GPL-3.0. Preserve the upstream license and notices and review corresponding-source obligations before distributing a derived build.

The full consumer app, https://github.com/ProtonVPN/android-app, is not embedded. It remains a reference for Proton account authentication, server discovery and provisioning. The current MatDPI path uses a user-imported WireGuard profile, not Proton account login.

## Implemented MatDPI integration

### SDK build boundary

MatDPI uses AGP 9.4.1 / Gradle 9.7.1 while the pinned SDK uses AGP 8.13.2 / Gradle 8.14.3. The upstream modules are therefore built in a separate Gradle invocation and consumed as local AARs:

- `vpn-core-rust-release.aar`
- `vpn-core-release.aar`

The app Gradle graph invokes `android/scripts/build-proton-sdk.sh` (Linux/macOS) or `.bat` (Windows) before app preBuild when those AARs are missing. The script creates a temporary Cargo.lock and pins a compatible Proton Rust dependency set before building; it restores/removes the temporary lockfile afterward. The app itself does not include the upstream Gradle project and does not inherit its AGP/Kotlin plugin versions.

The pinned source declares broad Cargo ranges and has no Cargo.lock. Unconstrained resolution produced incompatible `proton-os-interface` trait versions. The build script therefore resolves the Proton 1.5.x dependency family explicitly (pvpnclient 1.5.1, BoringTun 3.0.0, Muon 2.4.1 and a unified proton-os-interface 0.2.x). This compatibility pin must remain reproducible and is verified by CI.

### Runtime and manual WireGuard profile

- `ShroudlyApp` initializes `ProtonVpnCore` in Application.onCreate, as required by the SDK for system-restored VPN services.
- The Proton persistent cache is encrypted with AES-GCM and Android Keystore.
- A pasted WireGuard `.conf` profile is validated and stored encrypted with AES-GCM and Android Keystore.
- `ProtonWireGuardAdapter` maps the imported profile into the official SDK's `InitialConfig`, using `ConnectionMode.NoLocalAgent`, a WireGuard UDP peer, AllowedIPs routes, DNS and MTU.
- The pinned SDK assigns the tunnel address `10.2.0.2/32`; the adapter rejects profiles that do not contain this address. It also rejects PresharedKey because this SDK API does not expose it.
- ProTUN adds its own DNS addresses; the adapter removes duplicate Proton DNS entries from the imported profile.
- Settings contains Connect/Disconnect controls and requests Android VPN permission before connecting.

The supplied configuration is WireGuard, not Proton Stealth. This integration does not currently implement Proton account login, subscription checks, server discovery, automatic profile refresh, Stealth, or WireGuard TCP. It is a manual WireGuard import path.

### VPN ownership and engine switching

Android permits one active VPNService/TUN per user. The stock ProTUN SDK service establishes its own TUN. MatDPI therefore does not start its own VPN service concurrently with ProTUN:

- Before Proton starts, MatDPI's Shroudly VPN service is stopped and its state is awaited.
- If Shroudly is running in proxy-only mode, the proxy service is also stopped so its unprotected sockets cannot be captured by Proton and loop.
- ProTUN then owns the active VPN interface.
- If Android revokes Proton because the user starts another VPN, MatDPI clears the Proton auto-restore flag.
- Disconnecting Proton releases its service; Shroudly can then be started separately.

This is exclusive service switching, not a shared-TUN adapter. The lower-level `Connection.unix_connect` API remains a possible future architecture, but it is not used by the current implementation.

## Validation status

CI checks source hygiene, Tor-remnant regressions, official ProTUN AAR compilation, MatDPI Kotlin compilation and unit tests. A successful CI run is required before claiming source/build integration is verified.

No MatDPI APK is built. No emulator or physical-device connection test has been completed. Until a device test confirms packet flow, DNS, IPv4/IPv6 routing, reconnection, VPN revocation and teardown, the Proton mode must not be described as production-ready or guaranteed to connect.

## Security and operational constraints

- Never log or commit WireGuard private keys, peer keys or Proton session material.
- Rotate any private key that has been exposed outside the device.
- The profile is encrypted at rest; the runtime cache uses a separate Keystore-backed cipher.
- PresharedKey profiles are rejected rather than silently misconfigured.
- Do not claim Stealth support for a WireGuard UDP profile.
- GPL-3.0 compliance must be reviewed before distributing the linked Proton AARs or app.
