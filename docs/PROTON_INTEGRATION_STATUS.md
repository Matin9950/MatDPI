# Proton engine preparation

MatDPI pins the official [ProtonVPN/protun](https://github.com/ProtonVPN/protun)
source at `1829b00a27071ae3a3ad3f6c791add88c5c6eaec` as a submodule in
`third_party/proton-protun`.

The `Proton core verification` workflow builds the upstream Rust UniFFI
library and Android SDK AARs using the upstream Gradle wrapper. It deliberately
does not build a MatDPI APK. This isolates the upstream SDK's AGP/Kotlin/Gradle
toolchain from MatDPI's newer toolchain and gives us a reproducible build
artifact check before wiring the SDK into the app.

## What this does and does not provide

- It verifies that the pinned official ProTUN Android SDK can be built.
- It does not provide Proton account authentication, API access, server
  discovery, subscription checks, or peer/private-key provisioning. Those
  are required to create a real `InitialConfig` and establish a Proton
  connection; they must not be replaced with fabricated peer data.
- The current MatDPI service owns its VPN interface and runs hev plus the
  Shroudly engine. The stock Proton SDK service also owns a VPN interface.
  The two engines therefore need an explicit exclusive-mode lifecycle; they
  must never be started concurrently. A shared-TUN implementation using
  ProTUN's lower-level Unix API is a separate integration path and is not
  claimed by this build-verification workflow.
- ProTUN is GPL-3.0. Preserve its license and source-distribution obligations
  when distributing a combined application.

No Proton connection UI or success state should be exposed until account
provisioning and a real connection path are implemented and tested.
