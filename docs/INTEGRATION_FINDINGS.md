# Integration findings

Inspected against Shroudly `umutxyp/Shroudly` at
`f1ea5579197ff7e25641c913223aac0697dd5bbf`.

## Shroudly Android packet path

```
other Android apps
  -> Android VPN interface (TUN fd)
  -> hev-socks5-tunnel
  -> local SOCKS5 listener
  -> shroudly-core JNI engine
  -> network
```

Relevant upstream files include `ShroudlyVpnService.kt`, `Engine.kt`,
`EngineNative.kt`, `Tun2Socks.kt`, `TunnelConfig.kt`,
`android/app/src/main/cpp/Android.mk` and `engine_jni.c`.

## Root native engine is required

Android `Android.mk` defines
`SHROUDLY_CORE := ../../../../../core/src` and compiles this shared C engine
into `libshroudlycore_jni.so`. The Android subtree is incomplete without the
root `core/src` inputs, required headers, version metadata and separately
pinned hev-socks5-tunnel fetch process.

## Tor is coupled into Android and shared C

Tor behavior exists in Android service state, engine arguments/events, app
routing, connection lists, settings, diagnostics, translations, test classes,
Snowflake/bridge assets and Gradle native-library packaging.

It also exists in shared C: per-app routing in `appof.*`, per-host and
IP-range routing in `conns.*`, and the Tor-only fallback scheduler/route
behavior in `engine.*`. Remove that fallback without deleting the user's
separate `upstream_kind` / `--upstream-file` path or normal DPI ladder.
Preserve `BLOCK`, `ONLY` and app attribution.

See [ANDROID_SOURCE_AUDIT.md](ANDROID_SOURCE_AUDIT.md) for affected files and
the removal order.

## Proton: low-level shared-TUN integration is feasible

The official Proton app's stock WireGuard and ProTun backends establish their
own TUN through a `VpnService.Builder`. However, the public UniFFI-exported
ProTun API in `ProtonVPN/protun` provides
`Connection.unix_connect(config, tun_fd, ...)`; the source explicitly states
that it takes ownership of the supplied descriptor. Its Android socket
callback exists so the host `VpnService` can protect Proton's peer sockets.

This creates a credible integration route: MatDPI's one VPN service can
establish the only TUN and supply its detached FD to ProTun. The stock
`ProTunVpnService` should not be used as a second TUN owner in that design.

There is an important limit: Shroudly's hev adapter and ProTun's Rust engine
are competing consumers of raw IP packets. The same TUN FD must not be handed
to both at once. The initial design therefore uses mutually exclusive DPI and
Proton modes under the same MatDPI service. A combined DPI-plus-Proton
transport has not been demonstrated.

ProTun also requires valid Proton peer information, account/session and
X25519 key material, protected peer sockets, encrypted persistent cache,
network-change events and clean FD teardown. The low-level engine is not an
account/login or server-selection implementation by itself.

See [PROTON_FEASIBILITY.md](PROTON_FEASIBILITY.md) for exact revisions,
API signatures and adapter requirements.

## Validation status

No Android build, APK build, emulator run or device test was performed.
The GitHub Actions source-hygiene workflow has validated its shell syntax.
Its actual Android/core scan remains deferred until the corresponding source
directories are imported.
