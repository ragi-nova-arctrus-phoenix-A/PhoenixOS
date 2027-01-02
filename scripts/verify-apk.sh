#!/usr/bin/env bash
set -euo pipefail

APK_PATH="${1:-}"
if [[ -z "$APK_PATH" || ! -f "$APK_PATH" ]]; then
  echo "Usage: bash scripts/verify-apk.sh path/to/phoenixos.apk" >&2
  exit 2
fi

ANDROID_SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [[ -z "$ANDROID_SDK_ROOT" || ! -d "$ANDROID_SDK_ROOT/build-tools" ]]; then
  echo "ANDROID_SDK_ROOT (or ANDROID_HOME) must point to an installed Android SDK." >&2
  exit 2
fi

latest_tool() {
  find "$ANDROID_SDK_ROOT/build-tools" -mindepth 2 -maxdepth 2 -type f -name "$1" -print \
    | sort -V | tail -n 1
}

APKSIGNER="$(latest_tool apksigner)"
AAPT="$(latest_tool aapt)"
ZIPALIGN="$(latest_tool zipalign)"
if [[ -z "$APKSIGNER" || -z "$AAPT" || -z "$ZIPALIGN" ]]; then
  echo "Android build-tools apksigner, aapt and zipalign are required." >&2
  exit 2
fi

echo "[1/6] Checking APK ZIP integrity"
unzip -t "$APK_PATH" >/dev/null

echo "[2/6] Verifying APK signature"
"$APKSIGNER" verify --verbose --print-certs "$APK_PATH"

echo "[3/6] Checking package and Android SDK requirements"
BADGING="$("$AAPT" dump badging "$APK_PATH")"
grep -Fq "package: name='app.socialos'" <<<"$BADGING" || {
  echo "Unexpected application ID; expected app.socialos." >&2
  exit 1
}
grep -Fq "sdkVersion:'26'" <<<"$BADGING" || {
  echo "Unexpected minSdkVersion; expected 26." >&2
  exit 1
}
grep -Fq "targetSdkVersion:'35'" <<<"$BADGING" || {
  echo "Unexpected targetSdkVersion; expected 35." >&2
  exit 1
}
grep -Fq "versionCode='2' versionName='0.2.0'" <<<"$BADGING" || {
  echo "Unexpected release version; expected versionCode 2 / versionName 0.2.0." >&2
  exit 1
}
PERMISSIONS="$("$AAPT" dump permissions "$APK_PATH")"
if grep -Fq "android.permission.INTERNET" <<<"$PERMISSIONS"; then
  echo "The APK requests INTERNET permission; the local-only release must not include it." >&2
  exit 1
fi

echo "[4/6] Checking standalone ARM64 native runtime"
NATIVE_ABIS="$(unzip -Z1 "$APK_PATH" | awk -F/ '$1 == "lib" { print $2 }' | sort -u | paste -sd, -)"
if [[ "$NATIVE_ABIS" != "arm64-v8a" ]]; then
  echo "Expected a single-ABI ARM64 APK; found native ABI set: ${NATIVE_ABIS:-none}." >&2
  exit 1
fi
APK_ENTRIES="$(unzip -Z1 "$APK_PATH")"
grep -Fxq "lib/arm64-v8a/libphoenix-llama.so" <<<"$APK_ENTRIES" || {
  echo "The GGUF native runtime library is missing from the APK." >&2
  exit 1
}
grep -Fxq "assets/licenses/llama.cpp-MIT.txt" <<<"$APK_ENTRIES" || {
  echo "The bundled llama.cpp MIT license notice is missing from the APK." >&2
  exit 1
}
grep -Fxq "assets/licenses/llama.cpp-third-party-notices.txt" <<<"$APK_ENTRIES" || {
  echo "The bundled llama.cpp third-party notices are missing from the APK." >&2
  exit 1
}

echo "[5/6] Checking Android ZIP alignment"
"$ZIPALIGN" -c -v 4 "$APK_PATH"

echo "[6/6] Reporting final package size"
BYTES="$(wc -c < "$APK_PATH" | tr -d ' ')"
MIB="$((BYTES / 1024 / 1024))"
echo "Verified app.socialos v0.2.0 (2) · minSdk 26 · targetSdk 35 · ARM64 + GGUF native runtime present · ${MIB} MiB"
