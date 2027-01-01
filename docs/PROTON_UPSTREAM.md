# Official ProtonVPN Android integration source

## Upstream sources

MatDPI previously pinned the complete ProtonVPN Android application:

- App source: https://github.com/ProtonVPN/android-app
- Existing pin: `c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8`
- Existing submodule path: `third_party/protonvpn-android`

For the embeddable Android tunnel engine, the primary upstream to evaluate and integrate is:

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
