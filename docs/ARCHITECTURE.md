# MatDPI architecture and implementation plan

## Source baselines inspected

- Shroudly repository: `umutxyp/Shroudly`, default branch `main`.
- Android source is under `android/`; the inspected Android Gradle module uses Kotlin, Android Gradle Plugin, NDK/ndk-build, and a native Shroudly core plus hev-socks5-tunnel.
- Shroudly's Android VPN service is `ShroudlyVpnService.kt`. Its engine wrapper is `Engine.kt`; its current Tor fallback is wired into engine arguments and separate Tor-related classes/settings.
- Proton's official Android repository is `ProtonVPN/android-app`, default branch `master`, and declares GPL-3.0. Its build is a multi-module project with a substantial Proton Core included build; it is not a small embeddable SDK.

## Non-negotiable design rules

1. **One TUN owner:** MatDPI must have one Android `VpnService` controlling the active TUN. Do not launch the Proton app's independent VPN service while MatDPI's VPN is active.
2. **No fake Proton support:** a UI toggle is not integration. A Proton mode is only enabled when a real, authenticated, tested data path exists.
3. **No Tor remnants:** remove Tor runtime/native binaries, bridge assets, fallback configuration, UI, app-routing entries, permissions and stale documentation.
4. **License first:** Shroudly is MIT; Proton Android is GPL-3.0. Reusing Proton source can make the combined derivative subject to GPL-3.0. Review each imported component and all transitive dependencies before copying.
5. **No secret material in Git:** credentials, private keys, signing keys and user tokens must never be committed.

## Proposed packet path

```
Android apps
    |
single MatDPI VpnService / TUN
    |
MatDPI routing + policy layer
    |-------------------------------|
DPI-resistant Shroudly core     Proton transport adapter (not yet implemented)
    |                               |
local SOCKS / tunnel bridge      supported Proton protocol/session
    |                               |
hev-socks5-tunnel / native I/O   encrypted remote tunnel
    |-------------------------------|
            Android network
```

This is a target architecture, not a claim that the Proton adapter already exists. The exact integration boundary must be established from Proton's current service, protocol and core APIs. If those components cannot safely run behind MatDPI's single TUN, use a supported local-proxy/forwarding design or keep the modes mutually exclusive rather than pretending they can be combined.

## Work sequence

### Phase 1 — source audit
- Import the Android project with its upstream MIT notices.
- Record exact upstream commit and file provenance.
- Inventory every Tor reference across Kotlin, native code, Gradle, assets, manifests, resources and workflows.
- Identify the minimum Android app and engine modules needed; do not blindly import desktop/web code.

### Phase 2 — Tor removal
- Remove Tor-specific classes, binaries, bridge assets and dependencies.
- Remove Tor options from settings, app routing, engine arguments, UI and translations.
- Replace Tor fallback with an explicit no-fallback result until another real backend is implemented.
- Add a CI check that fails if prohibited Tor identifiers or artifacts remain in shipped Android sources.

### Phase 3 — Proton feasibility and licensing
- Map Proton's current connection lifecycle, protocol selection, tunnel implementation, account/session requirements and dependencies.
- Determine whether a supported library or module boundary can be embedded behind MatDPI's TUN.
- Complete GPL-3.0 and third-party notices before importing covered code.
- Do not embed proprietary credentials or depend on undocumented/private APIs.

### Phase 4 — interface and reliability
- Persian RTL-first design, accessible typography and layouts.
- Light/dark themes, clear connected/connecting/error states.
- Diagnostics that redact domains, credentials and sensitive network details.
- Unit tests for routing policy, state transitions and fallback behavior.

### Phase 5 — validation
- Build debug APK with a reproducible Gradle/NDK toolchain.
- Run unit tests, lint, dependency/license checks and Tor-remnant checks.
- Test on real Android devices and networks before claiming Proton connectivity or release readiness.

## Current limitations

This initial commit only establishes project documentation. It does not contain the Shroudly Android source, Proton source, a functional VPN service, or a buildable APK. Those steps require file-by-file source transfer, code review, license handling and actual Android build/test execution.
