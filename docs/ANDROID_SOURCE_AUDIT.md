# Android source audit and Tor-removal map

## Pinned upstream snapshot

This audit is based on the Android subtree of Shroudly commit
`f1ea5579197ff7e25641c913223aac0697dd5bbf` in
[`umutxyp/Shroudly`](https://github.com/umutxyp/Shroudly). It is a source inventory,
not a claim that the source has been imported into MatDPI.

The pinned Android subtree contains **476 files** (562 tree entries including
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

The Android project is not just `app/src/main`: it also needs the Gradle
wrapper and settings, root/app build files, manifests, resources, tests, native
build definitions, and the separately fetched/pinned hev-socks5-tunnel source.
The upstream native build defines `shroudlycore_jni` and
`hev-socks5-tunnel`; copying Kotlin alone would not create a functional VPN.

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

The exact file list is only the first layer. Removing these files before
removing their callers would break the application.

## Confirmed integration points that need code changes

GitHub code search against the pinned revision also found Tor-related symbols
inside these retained-looking components:

- VPN lifecycle and fallback: `ShroudlyVpnService.kt`,
  `ShroudlyProxyService.kt`, `Engine.kt`, `EngineEvent.kt`.
- Engine command protocol and connection lists: `Conns.kt`.
  This includes the `APP-TOR` and `TOR_AGAIN` command/event path.
- User settings and screens: `MainActivity.kt`, `SettingsActivity.kt`,
  `RoutesPage.kt`, `ConnectionsActivity.kt`, `Wide.kt`.
- Reports and diagnostics: `Report.kt`, `ReportActivity.kt`,
  `Diagnostics.kt`.
- App-policy/notice behavior: `TorAsk.kt`, `TorNotice.kt`,
  `LiteOffer.kt`, `Protection.kt`.
- Debug controls: `src/debug/java/me/codeshare/shroudly/DebugControlActivity.kt`.
- Build packaging: `app/build.gradle.kts`, which explicitly handles
  `libtor.so` and `liblyrebird.so`.
- UI resources: `res/layout/activity_main.xml`,
  `res/layout/activity_settings.xml`, and localized
  `res/values*/strings.xml` files.
- Generation script: `android/scripts/gen-raw-apps.js`, which documents
  generating the Tor app list as well as raw-app data.

These names are an initial, query-backed impact list, not an exhaustive
allowlist. During import, every Kotlin, XML, resource, Gradle, native, asset,
test, and generated file must be scanned and reviewed. References that use
indirect names such as "last resort" or generic fallback state also need
manual tracing.

## Required removal order

1. Trace the VPN service state machine, engine arguments/events, and command
   protocol. Define an explicit no-fallback result before deleting Tor callers.
2. Remove Tor preferences, approval state, bridge/Snowflake startup, notices,
   app routing and connection-list commands.
3. Remove Tor-only classes, assets, bridge data, tests, generated app entries,
   localized strings, and build packaging rules.
4. Inspect the final manifest, Gradle dependency graph, native outputs and
   packaged artifacts. Remove any Tor/lyrebird libraries and transitive
   dependencies rather than merely excluding one APK variant.
5. Run the source and binary audit in CI. A clean keyword scan is a guardrail,
   not proof that all runtime behavior has been removed.

## Package and native integration warning

The Kotlin package observed in this snapshot is
`me.codeshare.shroudly`. Rebranding package/application IDs must be coordinated
with manifest components, resource references, JNI class/method registration,
native build definitions, tests, and deep links. A blind global rename can
silently break JNI or Android component resolution.

## Proton baseline and status

The official Proton Android repository inspected for this project is
`ProtonVPN/android-app`, default branch `master`, pinned for this inspection
at `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8`. Its repository metadata declares
GPL-3.0. No Proton source or functional adapter has been imported into MatDPI.
Its VPN service cannot simply be started as a second independent VPN while
MatDPI owns Android's VPN interface; any integration must use one coherent TUN
owner or explicitly separate, mutually exclusive modes.

## MatDPI status

At the time this audit was added, MatDPI still contains project documentation
and hygiene tooling only. The Android source tree, Proton source, and functional
VPN service have **not** been imported. No APK or Android build was produced.
