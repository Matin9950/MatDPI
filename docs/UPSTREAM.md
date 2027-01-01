# Upstream provenance

## Shroudly

- Repository: https://github.com/umutxyp/Shroudly
- Ref inspected: `main`
- Commit inspected: `f1ea5579197ff7e25641c913223aac0697dd5bbf`
- License at inspected ref: MIT
- Android project root: `android/`
- Android Kotlin package observed: `me.codeshare.shroudly`
- Relevant files inspected: `android/app/build.gradle.kts`, `android/app/src/main/AndroidManifest.xml`, `ShroudlyVpnService.kt`, `Engine.kt`, `TorRoute.kt`, `TorAppsList.kt`, `Snowflake.kt`.

The inspected Android project contains 476 files under `android/`. It is not safe to import only a few Kotlin files: the Gradle project references native engine sources, generated resources, scripts, and third-party components. A complete, reproducible source import and Tor-removal pass is required.

## Proton VPN

- Repository: https://github.com/ProtonVPN/android-app
- Default branch observed: `master`
- License metadata observed: GPL-3.0
- This is a multi-module Android application and includes Proton Core. It must not be treated as a drop-in Android library.

## Import policy

1. Keep exact upstream commit IDs and preserve applicable copyright and license notices.
2. Do not copy Proton code until component-level license and architecture review is complete.
3. Do not import Tor source, Tor binaries, Snowflake proxy files, Tor bridge data, Tor-specific tests, or Tor-only dependencies into the shipped MatDPI app.
4. Never silently replace a missing Tor backend with a nonfunctional Proton placeholder.
5. Keep the upstream package/application identity out of MatDPI's user-facing branding; preserve attribution in legal notices.
