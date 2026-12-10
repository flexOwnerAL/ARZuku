#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")/.."
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mapfile -d '' -t files < <(find core/src -name '*.java' -print0)
"${JAVA_HOME:+$JAVA_HOME/bin/}javac" --release 8 -encoding UTF-8 -d "$work" "${files[@]}"
"${JAVA_HOME:+$JAVA_HOME/bin/}java" -cp "$work" io.github.flexowneral.arzuku.core.IntegrationTest
for script in start-usb.sh app/src/main/assets/termux-installer.sh tools/build-core.sh tools/package.sh; do
    bash -n "$script"
done
