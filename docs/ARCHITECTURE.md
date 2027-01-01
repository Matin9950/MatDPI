# MatDPI architecture and implementation plan

## Source baselines inspected

- Shroudly: `umutxyp/Shroudly`, pinned at
  `f1ea5579197ff7e25641c913223aac0697dd5bbf`.
- Android application: `android/`, Kotlin, Android Gradle Plugin, NDK/ndk-build,
  one `VpnService`, and the hev-socks5-tunnel packet adapter.
- Shared native engine: repository-root `core/src/`. The Android
  `Android.mk` compiles this C engine into `libshroudlycore_jni.so`.
- Android build inputs also include root version metadata and the separately
  pinned hev source-fetch process.
- Tor exists in both the Android app and shared C engine; see
  [ANDROID_SOURCE_AUDIT.md](ANDROID_SOURCE_AUDIT.md).
- Proton app baseline: `ProtonVPN/android-app` at
  `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8`.
- Proton low-level engine: `ProtonVPN/protun` at
  `1829b00a27071ae3a3ad3f6c791add88c5c6eaec`. Its UniFFI-exported
  `Connection.unix_connect` accepts an existing TUN FD and takes ownership.
  See [PROTON_FEASIBILITY.md](PROTON_FEASIBILITY.md).

## Non-negotiable design rules

1. **One VPN owner:** one MatDPI `VpnService` owns the device's active TUN.
   Do not start Proton's stock VPN service as a second independent VPN.
2. **One packet consumer per TUN:** never give the same TUN FD to hev and
   ProTun simultaneously. They are separate packet-processing engines.
3. **No fake Proton support:** show Proton as available only after valid
   account/session data, peer setup, socket protection and live data flow exist.
4. **No Tor remnants:** remove Tor runtime/native binaries, bridge and
   Snowflake assets, fallback configuration, per-app and per-domain/IP Tor
   routing, C-engine command/event protocol, UI, resources, dependencies,
   tests and stale Android-facing documentation.
5. **Preserve non-Tor functions:** keep the DPI technique ladder, the user's
   own-server `upstream_kind` / `--upstream-file` path, app attribution,
   connection reporting, `BLOCK` and `ONLY` policies. Distinguish the
   Tor-only fallback path from the user's own-server upstream.
6. **License first:** Shroudly is MIT; Proton app/ProTun Android components
   carry GPL-3.0 notices; Proton's WireGuard fork declares Apache-2.0.
   Review the exact files and transitive dependencies before importing.
7. **No secrets in Git:** never commit credentials, private keys, signing keys,
   account tokens or VPN session secrets.
8. **No APK build in this work:** source changes, static checks and tests may
   be prepared; do not generate or publish an APK unless explicitly requested.

## Target packet architecture

One service owns the VPN permission, TUN setup and lifecycle. The packet
consumer is selected exclusively:

```
Android apps
     |
MatDPI VpnService (single owner)
     |
   one TUN FD
     |
     +-- DPI mode: hev-socks5-tunnel -> local SOCKS -> Shroudly C engine
     |
     +-- Proton mode: ProTun Connection.unix_connect(existing TUN FD)
                      -> encrypted Proton peer
```

This design can select between DPI and Proton modes without two competing
Android VPN services. It does **not** mean both engines can read the same TUN
at once, and it does not yet establish a combined DPI-plus-Proton transport.
A mode switch must cleanly stop the active consumer before transferring or
re-establishing the TUN for the next one.

## Work sequence

### Phase 1 — source transfer and provenance

- Transfer the complete Android project plus required root `core/src/`
  inputs, build metadata, wrapper and pinned third-party fetch process.
- Preserve Shroudly MIT attribution and record exact commit/file provenance.
- Exclude desktop/web-only source and do not import Tor-connected runtime code
  into the final main branch.
- Inventory Kotlin, C, headers, Gradle, native, asset, manifest, resource,
  generated-data, test and workflow references before modification.

### Phase 2 — Tor removal

- Remove Tor classes, binaries, bridge/Snowflake assets and dependencies.
- Remove Tor state/commands from `appof.*`, `conns.*`, `engine.*` and all
  JNI/Android callers.
- Remove Tor fallback scheduling/routing while preserving the independent
  user-configured upstream server path and normal DPI technique ladder.
- Remove Tor UI, app/domain routing, events, strings, build rules and tests.
- Run the source-and-binary hygiene audit over both `android/` and `core/`.

### Phase 3 — Proton shared-TUN adapter

- Integrate the pinned ProTun Rust crate with its matching UniFFI-generated
  Kotlin bindings; do not use a mismatched prebuilt AAR.
- Keep MatDPI's service as the only TUN owner and pass the detached FD to
  `Connection.unix_connect`.
- Implement the `protect(socketFd)` callback, encrypted persistent cache,
  peer/session/key acquisition, network-change handling and graceful teardown.
- Start with a mutually exclusive Proton mode; keep DPI mode as a separate
  mutually exclusive packet consumer.
- Review GPL-3.0, Apache-2.0 and all transitive dependency obligations.

### Phase 4 — interface and reliability

- Persian RTL-first UI, accessible typography, light/dark themes and clear
  connection/error states.
- Show the active engine honestly; don't show a Proton connection when only
  the MatDPI TUN is active.
- Diagnostics must redact domains, credentials, peer secrets and sensitive
  network details.
- Unit-test state transitions, own-server behavior, app attribution, UDP/QUIC,
  TUN FD ownership, socket protection, network switches and service restarts.

### Phase 5 — validation

- Run static analysis, lint, unit tests, dependency/license checks and
  Tor-remnant source/binary audits without generating an APK.
- Verify JNI symbols, UniFFI bindings, ABIs, native library pins and FD
  ownership/shutdown behavior.
- Do not claim Proton connectivity until account authentication, peer setup,
  protected sockets and real packet flow have been tested on Android hardware.

## Current limitations

MatDPI currently contains project documentation and source-hygiene tooling
only. Shroudly Android/core sources, hev, Proton/ProTun code and a functional
VPN service have not been imported. The shared-TUN ProTun constructor is
confirmed from upstream source, but the MatDPI adapter and account/session
layer do not exist yet. No Android build, APK build, emulator run or device
test has been performed.
