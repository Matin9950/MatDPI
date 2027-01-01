# MatDPI architecture and implementation plan

## Source baselines inspected

- Shroudly repository: `umutxyp/Shroudly`, pinned Android/core snapshot
  `f1ea5579197ff7e25641c913223aac0697dd5bbf`.
- Android application: `android/`, Kotlin, Android Gradle Plugin, NDK/ndk-build,
  one `VpnService`, and the hev-socks5-tunnel packet adapter.
- Shared native engine: repository-root `core/src/`. The Android
  `Android.mk` compiles this C engine into `libshroudlycore_jni.so`; it is
  required source, not an optional desktop component.
- The Android build also reads the root `package.json` for version metadata
  and fetches a separately pinned hev-socks5-tunnel tree through
  `android/scripts/fetch-hev.js`.
- Tor behavior exists in both the Android application and the shared C engine.
  See [ANDROID_SOURCE_AUDIT.md](ANDROID_SOURCE_AUDIT.md) for the audited files
  and symbols.
- Proton's official Android repository is
  `ProtonVPN/android-app`, default branch `master`, inspected at
  `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8`. Its repository metadata
  declares GPL-3.0; it is a substantial multi-module project, not a small
  embeddable SDK.

## Non-negotiable design rules

1. **One TUN owner:** MatDPI must have one Android `VpnService` controlling
   the active TUN. Do not launch Proton's independent VPN service while
   MatDPI's VPN is active.
2. **No fake Proton support:** a UI toggle is not integration. A Proton mode
   is only enabled when a real, authenticated, reviewed data path exists.
3. **No Tor remnants:** remove Tor runtime/native binaries, bridge and
   Snowflake assets, fallback configuration, per-app and per-domain/IP Tor
   routing, C-engine command/event protocol, UI, resources, dependencies,
   tests, and stale Android-facing documentation.
4. **Preserve non-Tor functions:** keep the DPI technique ladder, the user's
   own-server `upstream_kind` / `--upstream-file` path, ordinary app
   attribution, connection reporting, `BLOCK` and `ONLY` policies unless
   a separate review proves a change is needed. The generic fallback proxy
   must not be confused with the user's own-server upstream.
5. **License first:** Shroudly is MIT; Proton Android is GPL-3.0. Reusing
   Proton source requires GPL-3.0 compliance, including corresponding-source
   and notice obligations. Review each imported component and transitive
   dependency before copying.
6. **No secret material in Git:** credentials, private keys, signing keys,
   account tokens and VPN session secrets must never be committed.
7. **No APK build in this work:** source changes, static checks and tests may
   be prepared; do not generate or publish an APK unless explicitly requested.

## Proposed packet path

```
Android apps
    |
single MatDPI VpnService / TUN
    |
MatDPI routing + policy layer
    |-------------------------------|
DPI-resistant Shroudly core     Proton transport adapter (not implemented)
    |                               |
local SOCKS / tunnel bridge      supported Proton protocol/session
    |                               |
hev-socks5-tunnel / native I/O   encrypted remote tunnel
    |-------------------------------|
            Android network
```

This is a target architecture, not a claim that the Proton adapter already
exists. The exact integration boundary must be established from Proton's
current service, protocol and core APIs. If those components cannot safely
run behind MatDPI's single TUN, use a supported local-proxy/forwarding design
or keep modes mutually exclusive rather than pretending they can be combined.

## Work sequence

### Phase 1 — source transfer and provenance

- Transfer the complete Android project plus the required root `core/src/`
  native engine inputs, version metadata, build scripts and pinned third-party
  fetch logic.
- Preserve MIT attribution and record exact upstream commit/file provenance.
- Do not copy desktop/web-only source or unrelated build systems.
- Inventory every Tor reference across Kotlin, C, headers, Gradle, native
  sources, assets, manifests, resources, generated data, tests and workflows.

### Phase 2 — Tor removal

- Remove Tor-specific classes, binaries, bridge/Snowflake assets and
  dependencies.
- Remove Tor state and commands from the C engine (`appof.*`, `conns.*`,
  `engine.*`) and their Android/JNI callers.
- Remove Tor fallback scheduling/routing while preserving the independent
  user-configured upstream server path and the normal DPI technique ladder.
- Remove Tor options from settings, app routing, engine events, UI,
  translations, build scripts and tests.
- Run the source-and-binary hygiene audit over both `android/` and `core/`.

### Phase 3 — Proton feasibility and licensing

- Map Proton's current connection lifecycle, protocol selection, tunnel
  implementation, account/session requirements and dependencies.
- Determine whether a supported module or protocol boundary can be embedded
  behind MatDPI's existing TUN.
- Complete GPL-3.0 and third-party notices before importing covered code.
- If Proton needs its own TUN owner, make the modes mutually exclusive. Do not
  present them as simultaneously active.

### Phase 4 — interface and reliability

- Persian RTL-first design, accessible typography and layouts.
- Light/dark themes and clear connected, connecting, disconnected and error
  states.
- Diagnostics that redact domains, credentials and sensitive network details.
- Unit tests for routing policy, state transitions, own-server behavior,
  app attribution, UDP/QUIC and service restart.

### Phase 5 — source validation

- Run static analysis, lint, unit tests, dependency/license checks and
  Tor-remnant checks without generating an APK.
- Verify native symbols, JNI names, ABI/page-size assumptions and the
  downloaded hev source pin.
- Test on real Android devices and networks before claiming Proton
  connectivity or release readiness. Packaging is outside the present scope.

## Current limitations

This repository currently contains project documentation and source-hygiene
tooling only. The Shroudly Android source, shared C engine, hev source tree,
Proton source and functional VPN service have not been imported. No Android
build, APK build, emulator run or device test has been performed.
