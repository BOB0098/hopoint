# Third-Party Notices

PurpleBear includes third-party open source components. Each component remains
under its own license.

## Removed in this version: mihomo

An earlier build bundled `libmihomo.so` (MetaCubeX/mihomo v1.19.34, GPL-3.0-only)
as a separate process for SSR / SSR-only transports. It has been removed: NodePick
ships Xray only. No mihomo code, binary or asset remains in this build, so the
GPL-3.0 text is no longer distributed and `LICENSES/GPL-3.0.txt` was deleted.

SSR nodes are still recognized on import so they can be listed with the reason
they cannot run; nothing executes them.

## Xray

- Project: XTLS/Xray-core
- Binding project: XTLS/libXray
- libXray version: v26.11.9 (`5a0f7d8d1c28b34afb5727b04b26a10f6dbac7e3`)
- Xray-core version: v26.11.9 (`676eaf66f8f0`)
- libXray license: MIT
- Xray-core license: Mozilla Public License 2.0
- Binding source: https://github.com/XTLS/libXray/tree/v26.11.9
- Source: https://github.com/XTLS/Xray-core/tree/v26.11.9
- Packaged AAR path: `app/libs/libXray.aar`
- Packaged AAR SHA-256: `a8ed80836125f508d9abede135e187c1a5c41217ab7a9b40e5b32b791a3ea8ed`
- Local patches: `xray-patches/` (applied to Xray-core, see below)

PurpleBear uses Xray as its main proxy core. See the upstream project for
source code and license details. The packaged AAR is built from the upstream
tags above plus two small Xray-core patches; together they are the complete
source change:

- `xray-patches/0001-process-lookup-original-target.patch`
  (`app/router/condition.go`): when sniffing has replaced a connection's
  destination with a domain, the `process` routing rule falls back to the
  original destination IP so Android can look up which app owns the
  connection (used for per-app nodes).
- `xray-patches/0002-direct-keeps-app-address.patch`
  (`proxy/freedom/freedom.go`): a sniffed connection that goes direct dials
  the IP address the app chose instead of looking the domain up again, so
  apps that pick a specific server (for example WeChat international's
  overseas image servers) reach it. If that address can't be reached (an
  IPv6 address on a network without IPv6, say), it falls back to the domain.

To reproduce the AAR, run `xray-patches/build-libxray.sh` (arm64-v8a only,
Android API 26, NDK 29.0.14206865, Go 1.27.4 and `golang.org/x/mobile` at
`197770444867` via `gomobile bind -trimpath`, with 16 KiB ELF load-segment
alignment).

## Tailscale

- Project: Tailscale
- Version: v1.104.7
- License: BSD 3-Clause
- Source: https://github.com/tailscale/tailscale/tree/v1.104.7
- Packaged bridge paths:
  - `app/src/main/jniLibs/arm64-v8a/libtailscalebridge.so`
  - `app/src/main/jniLibs/arm64-v8a/libtailscalebridgejni.so`
- Local bridge source: `tailscale-bridge/`

PurpleBear embeds a Tailscale userspace node and exposes its authenticated
loopback SOCKS5 listener to Xray. It does not embed Tailscale's Android VPN
service, so Xray remains the app's single Android `VpnService` and can coexist
with Tailnet routing. The BSD 3-Clause license text is included in:

- `LICENSES/Tailscale-BSD-3-Clause.txt`
- `app/src/main/assets/licenses/Tailscale-BSD-3-Clause.txt`

## Backdrop (Liquid Glass)

- Project: Kyant0/AndroidLiquidGlass, artifact `io.github.kyant0:backdrop`
- Version: 2.0.1
- License: Apache License 2.0
- Source: https://github.com/Kyant0/AndroidLiquidGlass

The bottom tab bar uses this library for backdrop blur and lens refraction.
`app/src/main/java/com/mallocgfw/app/ui/LiquidGlassTabBar.kt` is adapted from
the catalog sample (`LiquidBottomTabs`, `DampedDragAnimation`,
`InteractiveHighlight`, `inspectDragGestures`), Copyright Kyant0, used under
the Apache License 2.0.

## Geo data

- geoip.dat: v2fly/geoip `202611080027`
  (SHA-256 `eedb24b3b9fcba27e06b92c0428dab90d9496083091ae4cf39e11387fd99d0e2`)
- geosite.dat: v2fly/domain-list-community `20261118141523` (`dlc.dat`)
  (SHA-256 `a033da583af17f15c9743f0b29aa5c073e9c1b8018a99ab4e69bc9ed5248a086`)
- Packaged path: `app/src/main/assets/xray/arm64-v8a/`
