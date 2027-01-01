# Android and shared-core source audit

## Pinned upstream snapshot

This audit is based on Shroudly commit
`f1ea5579197ff7e25641c913223aac0697dd5bbf` in
[`umutxyp/Shroudly`](https://github.com/umutxyp/Shroudly). It is a source inventory,
not a claim that the source has been imported into MatDPI.

The Android subtree contains **476 files** (562 tree entries including
directories). Its file inventory is:

| File type | Count |
|---|---:|
| Kotlin (`.kt`) | 168 |
| Android XML (`.xml`) | 213 |
| PNG assets | 62 |
| JavaScript (`.js`) | 7 |
| Gradle Kotlin scripts (`.kts`) | 3 |
| Properties | 3 |
| Shell scripts | 3 |
| C source | 2 |
| Makefiles | 2 |
| Other (Markdown, JAR, HTML, text, batch, ProGuard, gitignore) | 13 |

**The Android tree is not a self-contained source package.** Its native
`Android.mk` reaches outside `android/` and compiles every `.c` file from
the repository's `core/src/` directory. The pinned `core/` tree contains
84 files (49 C sources, 29 headers, 3 Python files, 2 Markdown files, and
one file without an extension); `core/src/` contains the engine inputs used
by the Android build. The Android Gradle configuration also reads the root
`package.json` for version information.

The native build produces `shroudlycore_jni` and `hev-socks5-tunnel`.
The latter is fetched separately by `android/scripts/fetch-hev.js`, from a
pinned upstream commit with a recorded tree hash. That fetch script and its
pin must be retained or deliberately replaced. Copying only
`android/app/src/main` or only Kotlin files would not create a complete VPN.

## Confirmed Tor-specific Android files

These are direct Tor components or their closely coupled data/tests and must
not be copied into the Tor-free product:

- `app/src/main/java/me/codeshare/shroudly/TorRoute.kt`
- `app/src/main/java/me/codeshare/shroudly/TorAsk.kt`
- `app/src/main/java/me/codeshare/shroudly/TorNotice.kt`
- `app/src/main/java/me/codeshare/shroudly/TorAppsList.kt`
- `app/src/main/java/me/codeshare/shroudly/Snowflake.kt`
- `app/src/main/java/me/codeshare/shroudly/BridgeScan.kt`
- `app/src/main/java/me/codeshare/shroudly/BridgeStore.kt`
- `app/src/main/assets/snowflake/bridge.js`
- `app/src/main/assets/snowflake/proxy.html`
- `app/src/main/assets/snowflake/proxy.js`
- `app/src/test/java/me/codeshare/shroudly/TorRouteTest.kt`
- `app/src/test/java/me/codeshare/shroudly/TorAskTest.kt`
- `app/src/test/java/me/codeshare/shroudly/SnowflakeFilesTest.kt`
- `app/src/test/java/me/codeshare/shroudly/BridgeStoreTest.kt`

## Tor is also implemented in the shared C engine

This is a critical finding: Tor is not only an Android-service feature. The
native `core/src` engine contains Tor-specific routing and command semantics:

- `core/src/appof.c` and `appof.h`: per-application Tor selection
  (`APP-TOR`, `APP-UNTOR`, `APP-TOR-CLEAR`), helper functions such as
  `appof_tor()`, and the `tor` flag in application-list JSON.
- `core/src/conns.c` and `conns.h`: host and IP-range routing lists
  (`TOR`, `UNTOR`, `TOR-CLEAR`), `CONN_TOR`, and Tor route reporting in
  connection-list JSON. The separate `BLOCK` and `ONLY` policies are not
  Tor and must be preserved.
- `core/src/engine.c` and `engine.h`: fallback-proxy lifecycle,
  Tor-specific app/host routing, UDP/QUIC policy, fallback events/stats,
  and the last-resort background search path.
- `core/src/doh.c`: remaining Tor mentions found in this pass are comments
  describing former fallback behavior; those comments must be cleaned too.

The C engine's fallback transport is represented generically as SOCKS5/HTTP,
but in this upstream design it is used as the device-local Tor last resort.
Do **not** delete every generic proxy function blindly: the user's configured
`upstream_kind` / `--upstream-file` path is a separate feature. The removal
must distinguish the Tor-only fallback path from the supported own-server
upstream path and keep the normal DPI-technique ladder intact.

## Confirmed integration points that need code changes

GitHub code search against the pinned revision found Tor-related behavior in
these Android callers and product surfaces:

- VPN lifecycle and fallback: `ShroudlyVpnService.kt`,
  `ShroudlyProxyService.kt`, `Engine.kt`, `EngineEvent.kt`.
- Engine command protocol and connection lists: `Conns.kt`, including
  `APP-TOR` and `TOR_AGAIN`.
- User settings and screens: `MainActivity.kt`, `SettingsActivity.kt`,
  `RoutesPage.kt`, `ConnectionsActivity.kt`, `Wide.kt`.
- Reports and diagnostics: `Report.kt`, `ReportActivity.kt`,
  `Diagnostics.kt`.
- App-policy/notice behavior: `LiteOffer.kt`, `Protection.kt`,
  `TorAsk.kt`, `TorNotice.kt`.
- Debug controls: `src/debug/java/me/codeshare/shroudly/DebugControlActivity.kt`.
- Build packaging: `app/build.gradle.kts`, which explicitly handles
  `libtor.so` and `liblyrebird.so`.
- UI resources: `res/layout/activity_main.xml`,
  `res/layout/activity_settings.xml`, and localized
  `res/values*/strings.xml` files.
- Generation script: `android/scripts/gen-raw-apps.js`, which also documents
  generating the Tor app list.

This is an initial, query-backed impact list, not an exhaustive allowlist.
During import, every Kotlin, C, header, XML, resource, Gradle, native, asset,
test, generated file, and workflow must be scanned. Indirect names such as
"last resort" and generic fallback state need manual tracing.

## Required removal order

1. Trace the C engine configuration, state, command parser, event/JSON
   protocol, and Android service state machine. Map the Tor fallback separately
   from the user's own-server upstream.
2. Remove Tor app-selection and host/IP-range commands and state from
   `appof.*`, `conns.*`, and their JNI/Android callers; preserve app
   attribution, `BLOCK`, `ONLY`, and ordinary connection reporting.
3. Remove Tor fallback scheduling/routing from `engine.*` and Android
   service lifecycle without deleting the independent upstream server path or
   the DPI-technique ladder.
4. Remove Tor preferences, approval state, bridge/Snowflake startup, notices,
   app routing, localized strings, generated entries, tests, assets, and
   build packaging rules.
5. Inspect manifests, Gradle dependency resolution, downloaded third-party
   sources, native symbols and packaged artifacts. Remove Tor/lyrebird libraries
   and transitive dependencies rather than excluding one APK variant.
6. Run source and binary audits in CI, then add behavior tests for normal
   routing, own-server routing, app attribution, UDP/QUIC and service restart.
   A clean keyword scan is a guardrail, not proof by itself.

## Package and native integration warning

The Kotlin package observed in this snapshot is
`me.codeshare.shroudly`. The native JNI exports include names such as
`Java_me_codeshare_shroudly_EngineNative_run`, while hev's JNI build uses
`PKGNAME/CLSNAME` for `Tun2Socks`. Rebranding package/application IDs must
be coordinated with manifest components, resource references, JNI method
registration, native build definitions, ProGuard rules, tests, and deep links.
A blind global rename can silently break JNI or Android component resolution.

## Proton baseline and status

The official Proton Android repository inspected for this project is
`ProtonVPN/android-app`, default branch `master`, pinned for this inspection
at `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8`. Its repository metadata declares
GPL-3.0. No Proton source or functional adapter has been imported into MatDPI.
Its VPN service cannot simply be started as a second independent VPN while
MatDPI owns Android's VPN interface; any integration must use one coherent TUN
owner or explicitly separate, mutually exclusive modes.

## MatDPI status

At the time of this audit, MatDPI contains project documentation and hygiene
tooling only. The Android source tree, shared C engine, hev source tree, Proton
source, and functional VPN service have **not** been imported. No APK or
Android build was produced.
