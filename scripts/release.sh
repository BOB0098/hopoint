#!/usr/bin/env bash
# Builds a signed release and lays the upload files out in dist/.
# Run from the repository root: ./scripts/release.sh
set -euo pipefail

cd "$(dirname "$0")/.."

: "${JAVA_HOME:=/opt/jdk17}"
: "${ANDROID_HOME:=/opt/android-sdk}"
export JAVA_HOME ANDROID_HOME

if [ ! -f keystore.properties ]; then
  echo "keystore.properties is missing: the release would come out unsigned." >&2
  echo "See docs/RELEASE.md for the four keys it needs." >&2
  exit 1
fi

VERSION_NAME=$(grep -oP 'versionName = "\K[^"]+' app/build.gradle.kts | head -1)
VERSION_CODE=$(grep -oP 'versionCode = \K[0-9]+' app/build.gradle.kts | head -1)
APP_ID=$(grep -oP 'applicationId = "\K[^"]+' app/build.gradle.kts | head -1)

echo "== building $APP_ID $VERSION_NAME ($VERSION_CODE)"

echo "== unit tests"
./gradlew :app:testDebugUnitTest --no-daemon -q

echo "== go diff tests"
(cd go-core && go test ./...)

echo "== assembleRelease"
./gradlew :app:assembleRelease --no-daemon -q

APK="app/build/outputs/apk/release/app-release.apk"
[ -f "$APK" ] || { echo "no APK at $APK" >&2; exit 1; }

BT=$(ls -d "$ANDROID_HOME"/build-tools/*/ | head -1)
"${BT}apksigner" verify --verbose "$APK" >/dev/null || { echo "signature check failed" >&2; exit 1; }

OUT="dist/Hopoint-${VERSION_NAME}-arm64.apk"
mkdir -p dist
cp "$APK" "$OUT"
(cd dist && sha256sum "$(basename "$OUT")" > SHA256SUMS.txt)

echo
echo "== done"
echo "  $OUT  ($(stat -c%s "$OUT") bytes)"
"${BT}aapt2" dump badging "$OUT" | sed -n '1p'
echo
echo "Publish with:"
echo "  git tag v${VERSION_NAME} && git push origin v${VERSION_NAME}"
echo "  gh release create v${VERSION_NAME} dist/Hopoint-${VERSION_NAME}-arm64.apk dist/SHA256SUMS.txt \\"
echo "     --title \"Hopoint ${VERSION_NAME}\" --notes-file docs/releases/v${VERSION_NAME}.md"
