# Official ProtonVPN Android source pin

MatDPI tracks the unmodified official ProtonVPN Android application source as a Git submodule.

- Upstream: https://github.com/ProtonVPN/android-app
- Pinned upstream commit: c27fe28ca9218b251dd3940a3cafaf58bc9b0ab8
- License: GNU GPL-3.0-or-later (see the upstream `LICENSE` file).
- Submodule path: `third_party/protonvpn-android`

## Integration status

This is an upstream source pin, not a claim that Proton is already an operational MatDPI transport. The upstream repository is a complete Android application, not a small embeddable VPN library. Its Gradle settings use Proton's Core build plugin to obtain the separate Proton Core source build, and the app owns its own VPN lifecycle and WireGuard backend.

A real MatDPI integration must adapt Proton's tunnel/backend behind MatDPI's existing single Android `VpnService`/TUN lifecycle, or provide mutually exclusive VPN modes. Starting Proton's service beside MatDPI's service is not a valid integration. No placeholder connection state or fake Proton toggle is introduced here.

No APK or Android build is produced by this source pin.
