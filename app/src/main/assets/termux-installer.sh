#!/usr/bin/env bash
# ARZuku offline installer; the app appends an embedded DEX and finish_install.
set -euo pipefail
umask 077
: "${PREFIX:?Запусти этот файл внутри Termux}"
if [[ -e "$PREFIX/bin/arz" || -L "$PREFIX/bin/arz" ]]; then
    grep -Fxq '# Installed by ARZuku' "$PREFIX/bin/arz" || { printf 'Файл arz уже существует и не принадлежит ARZuku. Ничего не перезаписано.\n' >&2; exit 2; }
fi
: "${HOME:?Не задан HOME}"
base="${XDG_CONFIG_HOME:-$HOME/.config}/arzuku"
mkdir -p -- "$base"
chmod 700 -- "$base"
work=$(mktemp -d "$base/.setup.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT

cat >"$work/arz" <<'ARZ_WRAPPER'
#!/data/data/com.termux/files/usr/bin/bash
# Installed by ARZuku
set -euo pipefail
umask 077
base="${ARZUKU_CONFIG:-${XDG_CONFIG_HOME:-$HOME/.config}/arzuku}"
if [[ ${1:-} == setup ]]; then
    tmp=$(mktemp -d "$base/.pair.XXXXXXXX")
    trap 'rm -rf -- "$tmp"' EXIT
    printf 'Вставь код подключения из ARZuku: ' >&2
    IFS= read -rs key </dev/tty
    printf '\n' >&2
    [[ $key =~ ^[0-9a-f]{64}$ ]] || { printf 'Неверный формат кода.\n' >&2; exit 2; }
    printf '%s\n' "$key" >"$tmp/token"
    unset key
    env -u LD_PRELOAD -u LD_LIBRARY_PATH CLASSPATH="$base/arz.jar" ARZUKU_CONFIG="$tmp" \
        /system/bin/app_process /system/bin io.github.flexowneral.arzuku.core.ArzMain doctor
    mv -f -- "$tmp/token" "$base/token"
    printf 'Готово: попробуй arz -- id\n'
    exit 0
fi
if [[ $# == 0 ]]; then set -- interactive; fi
case "${1:-}" in
  --version|--help) ;;
  *) [[ -s $base/token ]] || { printf 'Запусти arz setup и вставь код из ARZuku.\n' >&2; exit 2; } ;;
esac
exec env -u LD_PRELOAD -u LD_LIBRARY_PATH CLASSPATH="$base/arz.jar" ARZUKU_CONFIG="$base" \
    /system/bin/app_process /system/bin io.github.flexowneral.arzuku.core.ArzMain "$@"
ARZ_WRAPPER

finish_install() {
    chmod 400 -- "$work/arz.jar"
    chmod 700 -- "$work/arz"
    mv -f -- "$work/arz.jar" "$base/arz.jar"
    # Same volume and atomic rename: no partial installed wrapper.
    dest=$(mktemp "$PREFIX/bin/.arz.XXXXXXXX")
    install -m 700 -- "$work/arz" "$dest"
    mv -f -- "$dest" "$PREFIX/bin/arz"
    "$PREFIX/bin/arz" setup
}
