# Integration findings

Inspected against Shroudly `main` at
`f1ea5579197ff7e25641c913223aac0697dd5bbf`.

## Android packet path

The Android service implements this general path:

```
other Android apps
  -> Android VPN interface (TUN fd)
  -> hev-socks5-tunnel
  -> local SOCKS5 listener
  -> shroudly-core JNI engine
  -> network
```

Relevant upstream Android files:

- `android/app/src/main/java/me/codeshare/shroudly/ShroudlyVpnService.kt`
- `android/app/src/main/java/me/codeshare/shroudly/Engine.kt`
- `android/app/src/main/java/me/codeshare/shroudly/EngineNative.kt`
- `android/app/src/main/java/me/codeshare/shroudly/Tun2Socks.kt`
- `android/app/src/main/java/me/codeshare/shroudly/TunnelConfig.kt`
- `android/app/src/main/cpp/Android.mk`
- `android/app/src/main/cpp/engine_jni.c`

## Root native engine is a required Android input

The Android `Android.mk` defines
`SHROUDLY_CORE := ../../../../../core/src` and compiles the C source files
from that shared root directory into `libshroudlycore_jni.so`. The Android
subtree alone is therefore incomplete. The transfer must include the exact
root `core/src` inputs, required headers, root metadata read by Gradle, and
the separately pinned hev-socks5-tunnel source fetch process.

At the inspected upstream revision, the Android tree contains 476 files and
the root `core/src` directory contains the shared native engine inputs.
The hev third-party source is fetched by `android/scripts/fetch-hev.js` at a
pinned commit and verified by a recorded SHA-256. Do not copy only the Kotlin
screens or just `app/src/main`.

## Tor is coupled into the Android service and shared engine

Tor behavior exists in Android service state, engine arguments/events, app
routing, connection lists, settings, diagnostics, translations, test classes,
Snowflake/bridge assets and Gradle native-library packaging.

It also exists in the root shared C engine: per-app routing in `appof.*`,
per-host and IP-range routing in `conns.*`, and the generic fallback-proxy
scheduler and route behavior in `engine.*`. The Tor fallback must be removed
without deleting the separate user-configured own-server
`upstream_kind` / `--upstream-file` path or the regular DPI-technique ladder.
The `BLOCK` and `ONLY` policies and ordinary app attribution are also
separate features that must be preserved.

The exact affected source inventory and safe removal order are recorded in
[ANDROID_SOURCE_AUDIT.md](ANDROID_SOURCE_AUDIT.md).

## Native/third-party build inputs

The Android native build creates:

- `shroudlycore_jni`: the shared C engine plus JNI bridge.
- `hev-socks5-tunnel`: a separately fetched third-party tun2socks library.

The hev fetch script records a commit, submodule pins and a tree SHA-256.
Keep those checks or deliberately replace them with an equally reproducible
source acquisition process. A Tor-remnant audit should scan both Android
sources and shared native core sources, plus packaged binary contents.

## Proton assessment

The official Proton Android application is a full multi-module client with
WireGuard and ProTun backends. Its WireGuard backend uses a Proton-owned
`VpnService`; the ProTun backend uses ProtonVpnCore and Proton-specific
session/configuration infrastructure. The inspected application-level source
does not establish a supported local SOCKS or shared-TUN adapter for MatDPI.
See [PROTON_FEASIBILITY.md](PROTON_FEASIBILITY.md).

## Validation status

No Android build, APK build, emulator run or device test was performed.
The GitHub Actions source-hygiene workflow has validated its shell syntax.
Its actual Android/core scan remains deferred until the corresponding source
directories are imported.
