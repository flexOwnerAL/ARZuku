#!/usr/bin/env bash
# Package an already assembled app with a key you hold. apksigner prompts for passwords.
set -euo pipefail
repo=$(cd -- "$(dirname -- "$0")/.." && pwd)
: "${1:?Usage: tools/package.sh KEYSTORE [ALIAS]}"
ks=$1
alias=()
[[ $# -lt 2 ]] || alias=(--ks-key-alias "$2")
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
: "${sdk:?set ANDROID_HOME}"
: "${JAVA_HOME:?set JAVA_HOME to JDK 17}"
export PATH="$JAVA_HOME/bin:$PATH"
bt="$sdk/build-tools/35.0.0"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
apk="$repo/app/build/outputs/apk/release/app-release-unsigned.apk"
jar="$repo/app/build/generated/arz-assets/arz-core.jar"
if [[ ! -f $apk || ! -f $jar ]]; then echo 'Run ./gradlew :app:assembleRelease first.' >&2; exit 1; fi
"$bt/zipalign" -f 4 "$apk" "$work/aligned.apk"
"$bt/apksigner" sign --ks "$ks" "${alias[@]}" --out "$work/ARZuku.apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose "$work/ARZuku.apk"
cp -- "$jar" "$work/arz-core.jar"
cp -- "$repo/start-usb.sh" "$repo/README.md" "$work/"
mkdir -p "$repo/dist"
(cd "$work" && zip -q "$work/ARZuku-usb-v0.1.0.zip" ARZuku.apk arz-core.jar start-usb.sh README.md)
mv -- "$work/ARZuku-usb-v0.1.0.zip" "$repo/dist/"
