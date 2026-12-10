#!/usr/bin/env bash
# Host checks: no Android, root or root manager needed. The simulated su never elevates.
set -euo pipefail
repo=$(cd -- "$(dirname -- "$0")/.." && pwd)
installer=$repo/app/src/main/assets/termux-installer.sh
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
export PREFIX=$work/termux
mkdir -p "$PREFIX/bin"
ln -s "$(command -v bash)" "$PREFIX/bin/bash"
# Same clipboard format as the Android app, exercised in an actual Bash process.
{
    printf "(arz_setup=\$(base64 -d <<'ARZ_SETUP'\n"
    base64 "$installer"
    printf 'ARZ_SETUP\n) && bash -c "$arz_setup")\n'
} > "$work/clipboard.sh"
bash "$work/clipboard.sh"
arz=$PREFIX/bin/arz
[[ -x $arz && $(stat -c %a "$arz") == 700 ]]
[[ $($arz --version) == 'ARZuku Offline 0.2.0' ]]
[[ $($arz -- id -u) == "$(id -u)" ]]
[[ $($arz -- printf '<%s>\n' "a'b" '$x' '') == "<a'b>"$'\n<$x>\n<>' ]]
ret=0; "$arz" -- sh -c 'exit 37' || ret=$?; [[ $ret == 37 ]]
ret=0; "$arz" root -- id || ret=$?; [[ $ret == 69 ]]
sha=$(sha256sum "$arz")
if bash "$installer"; then echo 'Existing command was overwritten' >&2; exit 1; fi
[[ $(sha256sum "$arz") == "$sha" ]]
mv "$arz" "$work/original"
ln -s "$work/nonexistent" "$arz"
if bash "$installer"; then echo 'Existing symlink was overwritten' >&2; exit 1; fi
[[ -L $arz && ! -e $arz ]]
rm -- "$arz"
# Point just the test installer at a fake system su and shell. Root branch exercises
# the actual production code, including shell quoting and propagation of exit status.
mkdir -p "$work/system/bin"
cat > "$work/system/bin/su" <<'MOCK'
#!/bin/sh
if [ "$#" -eq 0 ]; then printf '%s\n' 'mock interactive shell'; exit 0; fi
[ "$#" -eq 2 ] && [ "$1" = -c ] || exit 99
exec /bin/sh -c "$2"
MOCK
chmod 700 "$work/system/bin/su"
sed "s|/system/bin|$work/system/bin|g; s|/system/xbin|/bin:/usr/bin|g" "$installer" > "$work/mock-installer.sh"
bash "$work/mock-installer.sh"
"$arz" doctor | grep -Fx "Системный su: $work/system/bin/su. Проверь разрешение: arz root -- id"
[[ $($arz root) == 'mock interactive shell' ]]
actual=$($arz root -- printf '<%s>\n' "a'b" 'a b' '$HOME' ';exit 9' "\$(touch '$work/injected')" '' $'x\ny')
printf -v expected '<%s>\n' "a'b" 'a b' '$HOME' ';exit 9' "\$(touch '$work/injected')" '' $'x\ny'
[[ $actual == "${expected%$'\n'}" && ! -e $work/injected ]]
ret=0; "$arz" root -- /bin/sh -c 'exit 37' || ret=$?; [[ $ret == 37 ]]
ret=0; "$arz" root -- -p || ret=$?; [[ $ret == 64 ]]
printf '%s\n' 'PASS: clipboard, installation, stock mode, overwrite protection, simulated su and shell arguments.'
