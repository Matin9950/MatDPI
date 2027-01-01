# MatDPI

MatDPI is an Android network-circumvention client project focused on reliable DPI-resistant connectivity, a Persian-first polished interface, and a carefully integrated Proton VPN transport.

> **Development status:** repository bootstrap and architecture investigation. No working APK or Proton connection is claimed yet.

## Project goals

- Android-first Kotlin application, based on the Android implementation of [Shroudly](https://github.com/umutxyp/Shroudly), with upstream attribution and license notices preserved.
- Remove Tor completely from the MatDPI product: code, binaries, assets, dependencies, settings, UI, routing and documentation.
- Investigate and integrate supported Proton VPN open-source components from [ProtonVPN/android-app](https://github.com/ProtonVPN/android-app), subject to their GPL-3.0 licensing and dependency requirements.
- Keep a single Android `VpnService` / TUN owner. Do not start a second independent VPN service alongside the DPI engine.
- Deliver a Persian RTL-first, responsive interface with light and dark themes and a restrained glass-inspired visual system.
- Prefer measurable reliability, clear connection state, privacy and maintainability over cosmetic claims.

## Important technical constraints

Android does not permit two independent VPN applications to own the same device VPN interface simultaneously. A Proton transport cannot simply be started as a second VPN beside the Shroudly service. The packet path and lifecycle must be designed as one coherent service, or use an explicitly supported proxy/tunnel integration that does not compete for the TUN.

The official Proton Android application is GPL-3.0. Any reuse of its covered source code must comply with GPL-3.0, including corresponding-source and notice obligations. This repository will not copy Proton code until the exact components and their license implications have been reviewed.

## Current status

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the initial engineering plan and known constraints.
