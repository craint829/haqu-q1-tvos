#!/bin/bash
# Rebuild the two APKs that let the launcher switch Clash's tunnel in the background, with no Clash UI.
#
#   1. clash-tvbridge.apk   Clash for Android with TunService exported and android:sharedUserId set
#   2. vpnbridge.apk        tiny app in the same shared UID that starts/stops the tunnel
#
# Both are signed with the same key, because sharing a UID requires an identical signing key.
# See docs/VPN-BACKGROUND.md for why this shape is necessary.
#
# The keystore is NOT in the repository: this script creates one on first use and keeps it in
# dist/tvbridge.jks. Keep that file if you want to ship updates without uninstalling first.
#
# usage: ./rebuild.sh <original-clash.apk> [output-dir]
#
# Needs: Android SDK (build-tools with aapt2, d8, zipalign, apksigner; a platform android.jar) and a JDK.
#   ANDROID_SDK_ROOT or ANDROID_HOME   where the SDK lives (default: ~/Library/Android/sdk)
#   JAVA_HOME                          where the JDK lives (default: whatever `java` resolves to)
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
src="${1:-}"
out="${2:-$here/dist}"

[ -n "$src" ] && [ -f "$src" ] || { echo "usage: $0 <original-clash.apk> [output-dir]" >&2; exit 1; }

sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
bt="$(ls -d "$sdk"/build-tools/* 2>/dev/null | sort -V | tail -1 || true)"
[ -n "$bt" ] || { echo "no build-tools under $sdk; set ANDROID_SDK_ROOT" >&2; exit 1; }
android_jar="$(ls "$sdk"/platforms/*/android.jar 2>/dev/null | sort -V | tail -1 || true)"
[ -n "$android_jar" ] || { echo "no platform android.jar under $sdk" >&2; exit 1; }

if [ -n "${JAVA_HOME:-}" ]; then
  javac="$JAVA_HOME/bin/javac"; keytool="$JAVA_HOME/bin/keytool"
else
  javac="$(command -v javac)"; keytool="$(command -v keytool)"
fi
[ -x "$javac" ] && [ -x "$keytool" ] || { echo "no JDK; set JAVA_HOME" >&2; exit 1; }

SHARED_UID="com.gathin.tvhome.shared"
KS="$out/tvbridge.jks"
KS_PASS="tvbridge"
KS_ALIAS="tvbridge"

mkdir -p "$out"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

if [ ! -f "$KS" ]; then
  echo "== creating a signing key (kept in $KS, never committed) =="
  "$keytool" -genkeypair -keystore "$KS" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias "$KS_ALIAS" -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=TV Bridge, OU=Home, O=Local, L=NA, S=NA, C=CN" >/dev/null
fi

echo "== 1/2 Clash: export TunService, add sharedUserId =="
python3 "$here/patch_manifest.py" "$src" "$work/clash-exported.apk" -
python3 "$here/add_shared_uid.py" "$work/clash-exported.apk" "$work/clash-shared-unsigned.apk" "$SHARED_UID"
"$bt/zipalign" -p -f 4 "$work/clash-shared-unsigned.apk" "$work/clash-shared-aligned.apk"
"$bt/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" --out "$out/clash-tvbridge.apk" "$work/clash-shared-aligned.apk"

echo "== 2/2 bridge app =="
mkdir -p "$work/classes" "$work/dex"
"$javac" -source 8 -target 8 -bootclasspath "$android_jar" -d "$work/classes" \
  "$here/bridge/src/com/gathin/tvhome/vpnbridge/ToggleReceiver.java" 2>&1 | grep -v 'bootstrap class path' || true
"$bt/d8" --lib "$android_jar" --output "$work/dex" \
  "$work/classes/com/gathin/tvhome/vpnbridge/ToggleReceiver.class"
"$bt/aapt2" link --manifest "$here/bridge/AndroidManifest.xml" -I "$android_jar" \
  --min-sdk-version 26 --target-sdk-version 28 -o "$work/bridge-res.apk"
python3 - "$work/bridge-res.apk" "$work/dex/classes.dex" "$work/bridge-unsigned.apk" <<'PY'
import sys, zipfile
src, dex, dst = sys.argv[1], sys.argv[2], sys.argv[3]
with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        zout.writestr(item, zin.read(item.filename))
    zout.write(dex, 'classes.dex')
PY
"$bt/zipalign" -p -f 4 "$work/bridge-unsigned.apk" "$work/bridge-aligned.apk"
"$bt/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" --out "$out/vpnbridge.apk" "$work/bridge-aligned.apk"

echo "== verify =="
for apk in "$out/clash-tvbridge.apk" "$out/vpnbridge.apk"; do
  "$bt/apksigner" verify --print-certs "$apk" | grep -m1 'SHA-256'
done
"$bt/aapt2" dump xmltree --file AndroidManifest.xml "$out/clash-tvbridge.apk" \
  | grep -E 'sharedUserId|TunService' || true

echo "done. Install with:"
echo "  adb uninstall com.github.kr328.clash && adb install $out/clash-tvbridge.apk"
echo "  adb install -r $out/vpnbridge.apk"
