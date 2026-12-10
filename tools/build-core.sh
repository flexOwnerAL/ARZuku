#!/usr/bin/env bash
set -euo pipefail
project=$(cd -- "$(dirname -- "$0")/.." && pwd)
output=${1:?pass absolute output jar path}
sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
: "${sdk:?set ANDROID_SDK_ROOT to the SDK with build-tools;35.0.0}"
: "${JAVA_HOME:?set JAVA_HOME to JDK 17}"
export PATH="$JAVA_HOME/bin:$PATH"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/classes" "$(dirname -- "$output")"
mapfile -d '' -t files < <(find "$project/core/src/main/java" -name '*.java' -print0)
"$JAVA_HOME/bin/javac" --release 8 -encoding UTF-8 -d "$work/classes" "${files[@]}"
"$JAVA_HOME/bin/jar" cf "$work/core.jar" -C "$work/classes" .
"$sdk/build-tools/35.0.0/d8" --lib "$sdk/platforms/android-35/android.jar" --min-api 26 --output "$work/arz-core.jar" "$work/core.jar"
mv -- "$work/arz-core.jar" "$output"
