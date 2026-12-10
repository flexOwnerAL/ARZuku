#!/usr/bin/env bash
# Sign a locally assembled ARZuku APK with a key you hold. apksigner prompts for passwords.
set -euo pipefail
repo=$(cd -- "$(dirname -- "$0")/.." && pwd)
: "${1:?Usage: tools/package.sh KEYSTORE [ALIAS]}"
ks=$1
alias_args=()
[[ $# -lt 2 ]] || alias_args=(--ks-key-alias "$2")
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${sdk:?set ANDROID_HOME}"
: "${JAVA_HOME:?set JAVA_HOME to JDK 17}"
export PATH="$JAVA_HOME/bin:$PATH"
bt="$sdk/build-tools/35.0.0"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
apk="$repo/app/build/outputs/apk/release/app-release-unsigned.apk"
if [[ ! -f $apk ]]; then echo 'Run ./gradlew :app:assembleRelease first.' >&2; exit 1; fi
"$bt/zipalign" -f -P 16 4 "$apk" "$work/aligned.apk"
"$bt/apksigner" sign --ks "$ks" "${alias_args[@]}" --out "$work/ARZuku-Offline-0.2.0.apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$work/ARZuku-Offline-0.2.0.apk"
mkdir -p "$repo/dist"
cp -- "$work/ARZuku-Offline-0.2.0.apk" "$repo/dist/"
cp -- "$repo/app/src/main/assets/termux-installer.sh" "$repo/dist/arz-setup.sh"
(cd "$repo/dist" && sha256sum ARZuku-Offline-0.2.0.apk arz-setup.sh > SHA256SUMS.txt)
