# Android integration findings

Inspected against Shroudly `main` at `f1ea5579197ff7e25641c913223aac0697dd5bbf`.

## Existing Shroudly Android data path

The inspected Android service documents and implements this general path:

```
other Android apps
  -> Android VPN interface (TUN fd)
  -> hev-socks5-tunnel
  -> local SOCKS5 listener
  -> shroudly-core JNI engine
  -> network
```

Relevant upstream files:

- `android/app/src/main/java/me/codeshare/shroudly/ShroudlyVpnService.kt`
- `android/app/src/main/java/me/codeshare/shroudly/Engine.kt`
- `android/app/src/main/java/me/codeshare/shroudly/EngineNative.kt`
- `android/app/src/main/java/me/codeshare/shroudly/Tun2Socks.kt`
- `android/app/src/main/java/me/codeshare/shroudly/TunnelConfig.kt`
- `android/app/src/main/cpp/Android.mk`
- `android/app/src/main/cpp/engine_jni.c`

The Android app builds native targets `shroudlycore_jni` and `hev-socks5-tunnel`. The latter is a separately pinned third-party source tree fetched by an upstream script. Therefore copying only Kotlin files would not produce a complete app.

## Tor is coupled into more than a screen

The initial source scan found Tor-related behavior in at least:

- VPN service preference-change handling and restart logic (`torLastResort`, `torYes`).
- Engine argument construction and fallback event handling.
- Tor route state, Tor app routing, Tor approval and bridge parsing.
- Tor/Snowflake runtime and assets.
- Gradle packaging of `libtor.so` and `liblyrebird.so`.
- Tests, generated app lists, resources and user-facing settings.

Removing only `TorRoute.kt` or hiding the Tor screen would leave dangling references and potentially ship Tor artifacts. A complete removal must be done as one reviewed change across service, engine protocol, UI, resources, build scripts, native libraries and tests.

## Proton integration decision

The current Shroudly TUN path is already owned by `ShroudlyVpnService`. Proton's Android app has its own service and tunnel lifecycle. Starting Proton's independent VPN service while MatDPI owns the TUN is not a valid integration.

Before any Proton code is imported, identify a supported Proton Core/transport boundary that can operate as an outbound transport behind MatDPI's existing packet path. If Proton requires ownership of Android's TUN, the only honest first implementation is mutually exclusive VPN modes, not simultaneous routing. No Proton adapter is implemented in this repository yet.

## Next engineering tasks

1. Transfer the complete Android project and every required native/third-party input from the pinned Shroudly revision, excluding Tor-only artifacts only after dependency tracing.
2. Rebrand package/application IDs and app metadata without damaging JNI package/class registration.
3. Remove Tor service/engine protocol hooks and all UI/settings/resources/tests in one coherent patch.
4. Add compile-time and CI source-hygiene checks; expand beyond keyword scanning to inspect native binaries and dependency graphs.
5. Review Proton's exact modules and GPL-3.0 obligations before deciding whether integration is feasible.
6. Only after source work, run static checks and tests. Do not generate an APK unless explicitly requested.

## Validation status

No Android build, APK build, emulator run, or device test was performed. The source findings above come from reading the upstream source files only.
