#!/usr/bin/env bash
# ReelLink Android APK build (no Gradle — aapt2 + javac + d8 + apksigner).
# Requires: JDK 17, Android SDK platform 34 + build-tools 34.0.0.
# Produces: ReelLink-<version>.apk (single signed APK).
set -euo pipefail

VERSION_NAME="${1:-1.1.0}"
VERSION_CODE="${2:-2}"
BT="${ANDROID_HOME:-$HOME/android-sdk}/build-tools/34.0.0"
AJ="${ANDROID_HOME:-$HOME/android-sdk}/platforms/android-34/android.jar"
cd "$(dirname "$0")"

mkdir -p build/compiled build/classes build/dex
# Icons come from the web app's icon set.
for d in mdpi hdpi xhdpi xxhdpi xxxhdpi; do mkdir -p "res/mipmap-$d"; done
cp ../icons/icon-192.png res/mipmap-mdpi/ic_launcher.png
cp ../icons/icon-192.png res/mipmap-hdpi/ic_launcher.png
cp ../icons/icon-192.png res/mipmap-xhdpi/ic_launcher.png
cp ../icons/icon-512.png res/mipmap-xxhdpi/ic_launcher.png
cp ../icons/icon-512.png res/mipmap-xxxhdpi/ic_launcher.png

"$BT/aapt2" compile --dir res -o build/compiled/res.zip
"$BT/aapt2" link -o build/reellink-unsigned.apk -I "$AJ" \
  --manifest AndroidManifest.xml \
  --min-sdk-version 24 --target-sdk-version 34 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  build/compiled/res.zip

javac -source 17 -target 17 -cp "$AJ" -d build/classes \
  src/com/noctsaku/reellink/MainActivity.java

"$BT/d8" --lib "$AJ" --min-api 24 --output build/dex \
  build/classes/com/noctsaku/reellink/*.class

(cd build/dex && zip -q ../reellink-unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/reellink-unsigned.apk build/reellink-aligned.apk

# Sign with the project release key (generate once, keep it safe):
#   keytool -genkeypair -keystore release.keystore -alias reellink \
#     -keyalg RSA -keysize 2048 -validity 10000
"$BT/apksigner" sign --ks release.keystore \
  --out "ReelLink-$VERSION_NAME.apk" build/reellink-aligned.apk

"$BT/apksigner" verify "ReelLink-$VERSION_NAME.apk"
echo "Built ReelLink-$VERSION_NAME.apk"
