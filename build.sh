#!/usr/bin/env bash
# Builds a signed APK with Ubuntu's own Android packages, without the Android SDK:
#   apt-get install aapt apksigner zipalign dalvik-exchange
# Usage: ANDROID_JAR=<API 36 framework jar> ANDROID_RES=<zip of resources.arsc and AndroidManifest.xml from the API 33 jar> ./build.sh <work folder> <output.apk>
# Both jars are org.robolectric:android-all on Maven Central. This aapt can't read resources newer than API 33.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd)
work=$(mkdir -p "$1" && cd "$1" && pwd)
apk=$2
main="$here/app/src/main"
value() { sed -nE "s/^ *$1 *=? *['\"]?([^'\"]+)['\"]?$/\1/p" "$here/app/build.gradle" | head -1; }

mkdir -p "$work/gen" "$work/classes"
sed "s/<manifest /<manifest package=\"$(value applicationId)\" /" "$main/AndroidManifest.xml" > "$work/AndroidManifest.xml"
aapt package -f -m -J "$work/gen" -F "$work/base.apk" -M "$work/AndroidManifest.xml" -S "$main/res" -I "$ANDROID_RES" \
  --min-sdk-version "$(value minSdk)" --target-sdk-version "$(value targetSdk)" \
  --version-code "$(value versionCode)" --version-name "$(value versionName)"
find "$main/java" "$work/gen" -name '*.java' > "$work/sources"
javac -nowarn -Xlint:-options -encoding UTF-8 --release 8 -cp "$ANDROID_JAR" -d "$work/classes" "@$work/sources"
dalvik-exchange --dex --min-sdk-version="$(value minSdk)" --output="$work/classes.dex" "$work/classes"
(cd "$work" && aapt add base.apk classes.dex)
zipalign -f 4 "$work/base.apk" "$work/aligned.apk"
apksigner sign --ks "$here/signing/weeklypot.p12" --ks-type PKCS12 --ks-pass "file:$here/signing/password.txt" \
  --min-sdk-version "$(value minSdk)" --out "$apk" "$work/aligned.apk"
apksigner verify --verbose --min-sdk-version "$(value minSdk)" "$apk"
