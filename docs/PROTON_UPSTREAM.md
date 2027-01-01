# Official ProtonVPN Android integration source

## Upstream sources

MatDPI now pins the official ProTUN repository as its engine source (rather than pinning the full consumer app):

- ProTUN: https://github.com/ProtonVPN/protun
- Pinned upstream commit: `1829b00a27071ae3a3ad3f6c791add88c5c6eaec`
- Submodule path: `third_party/proton-protun`
- Submodule mapping: `.gitmodules`

The full consumer app remains a reference for account/API integration and provisioning, not the embedded tunnel engine:

- App source: https://github.com/ProtonVPN/android-app

The primary engine source is:

- ProTUN: https://github.com/ProtonVPN/protun
- Reviewed upstream commit: `1829b00a27071ae3a3ad3f6c791add88c5c6eaec`
- Android SDK module: `vpn-core-android/`
- License: GPL-3.0 (read and preserve the exact upstream LICENSE and notices when vendoring or linking source).

The ProTUN repository contains the Android VPN core and Rust tunnel implementation. It is the relevant engine source; the full Android app remains useful as a reference for account/API integration and peer provisioning. Do not treat the full app submodule as an embeddable SDK.

## Integration requirements and current status

A source pin is not a working VPN integration. The SDK core requires provisioned connection material, including a client private key and peer configuration (server address/ports and server public key). The SDK alone does not provide the complete consumer-app experience: Proton account authentication, subscription checks, server discovery, or profile provisioning must be implemented using the appropriate official app/API layer.

MatDPI currently has its own Android `VpnService` and TUN lifecycle. ProTUN's Android service also owns a TUN. Android does not permit two independent VPN services to own the device VPN simultaneously. Therefore the initial safe integration must use mutually exclusive engine modes: stop and fully release one TUN before starting the other, and report connection state only from the actual selected engine. Do not run both services concurrently and do not add a decorative/fake Proton toggle.

Before enabling a user-facing Proton mode, implementation must:
1. Pin and verify the official ProTUN source and its transitive Rust/Android dependencies.
2. Resolve Gradle, Kotlin, AGP, NDK and Rust toolchain compatibility with this project.
3. Implement secure account/config provisioning or an explicitly documented supported import flow; never invent peer credentials.
4. Implement exclusive VPN lifecycle transitions, cancellation, error propagation and recovery.
5. Preserve GPL-3.0 obligations and all upstream notices for any linked or modified GPL code.
6. Add tests for lifecycle/state transitions and verify the resulting source/dependency graph.

No Proton connection is claimed to work until these requirements are implemented and tested. No APK or Android build is produced as part of this source documentation update.


## Build-system compatibility audit (2027-01-01)

The upstream Android SDK build scripts were inspected at the pinned commit. They are not yet included in MatDPI's Gradle project. The upstream standalone build declares AGP 8.13.2, Kotlin 2.0.21, NDK 28.1.13356709, compile SDK 36 and min SDK 25. MatDPI's Android app currently declares AGP 9.4.1, Kotlin 2.4.20 and NDK 28.2. This is a material toolchain mismatch; simply adding project(":vpn-core") or importing the upstream settings file is not a safe integration.

The upstream SDK is a multi-project build (:vpn-core, :vpn-core-rust, and :sample-app) with its own coreLibs version catalog. Its Rust module builds the root ProTUN crate with Cargo and UniFFI and requires the Rust Android Gradle plugin plus Android NDK toolchains. The sample app is not required in the embedded product and should not be included in MatDPI's production project. Any future composite-build or embedded-module approach must preserve the upstream catalog isolation, resolve plugin versions without overriding MatDPI's root plugins, and build only the two required library modules.

Current integration boundary: the submodule is pinned and documented, but no Gradle project dependency, SDK initialization, credential provisioning, VPN-service arbitration, or functional Proton UI has been added. This is intentional: until the toolchain and account/provisioning path are resolved, a visible connect control would falsely imply a working service. The next implementation gate is a reproducible build of the two upstream library modules in an isolated compatibility setup, followed by a lifecycle adapter; it is not an APK build.
