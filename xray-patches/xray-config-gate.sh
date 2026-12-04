#!/usr/bin/env bash
# xray -test acceptance gate (E9), part 2 of 2 — validates the configs
# dumped by XrayConfigGateDumpTest against the real core.
#
# Why this exists: the KeepTop fallbackTag accident (3cf20a8) shipped a
# config the unit tests all approved — they only asserted the JSON shape —
# and the core refused it at runtime, so the VPN never connected once.
# `xray -test` is the check that would have caught it: it loads the
# config the way core.New does.
#
# Needs: git, Go (fetches go1.27.4 via GOTOOLCHAIN), network — the same
# requirements as build-libxray.sh, which the cloud builder already
# satisfies. It builds the host xray CLI from the SAME pinned Xray-core
# version and the SAME Xray-core patches as the AAR, so the gate tests
# the dialect the app actually ships, not upstream vanilla.
#
# Usage:
#   ./gradlew :app:testDebugUnitTest --tests "*XrayConfigGateDumpTest*"
#   bash xray-patches/xray-config-gate.sh [config-dir]
# Config dir defaults to app/build/xray-gate-configs. Exits non-zero if
# any config fails `xray -test`.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
WORK="${WORK:-$ROOT/build/xray-gate-src}"
VERSION=v26.11.9
CONFIG_DIR="${1:-$ROOT/app/build/xray-gate-configs}"

export GOTOOLCHAIN=go1.27.4
export PATH="$(go env GOPATH)/bin:$PATH"

mkdir -p "$WORK"
cd "$WORK"
[ -d Xray-core ] || git clone --depth 1 --branch "$VERSION" https://github.com/XTLS/Xray-core.git
git -C Xray-core checkout -- .
git -C Xray-core clean -fdq
for patch in "$HERE"/0*.patch; do
  git -C Xray-core apply "$patch"
done

(cd Xray-core && go build -o "$WORK/xray" ./main)

# The generated configs reference geoip:/geosite: rules, and `xray -test`
# resolves the .dat files via XRAY_LOCATION_ASSET — which defaults to the
# directory of the xray binary, NOT the working directory (verified
# 2026-12-04: without the variable it stat'ed $WORK/geoip.dat and all four
# configs failed). Stage the ones the app ships in GATE_DIR and point the
# variable at it, so a missing-dat failure can never masquerade as a bad config.
GATE_DIR="$(mktemp -d)"
trap 'rm -rf "$GATE_DIR"' EXIT
cp "$ROOT/app/src/main/assets/xray/arm64-v8a/geoip.dat" "$GATE_DIR/"
cp "$ROOT/app/src/main/assets/xray/arm64-v8a/geosite.dat" "$GATE_DIR/"

shopt -s nullglob
configs=("$CONFIG_DIR"/*.json)
if [ "${#configs[@]}" -eq 0 ]; then
  echo "no configs in $CONFIG_DIR — run XrayConfigGateDumpTest first" >&2
  exit 1
fi
fail=0
for config in "${configs[@]}"; do
  cp "$config" "$GATE_DIR/config.json"
  if (cd "$GATE_DIR" && XRAY_LOCATION_ASSET="$GATE_DIR" "$WORK/xray" -test -config config.json); then
    echo "PASS: $(basename "$config")"
  else
    echo "FAIL: $(basename "$config")" >&2
    fail=1
  fi
done
exit "$fail"
