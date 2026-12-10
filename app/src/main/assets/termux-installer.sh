#!/system/bin/sh
# ARZuku Offline installer, executed with bash in Termux. Author: @flexOwnerAL.
set -eu
umask 077
if [ -z "${PREFIX:-}" ] || [ ! -x "$PREFIX/bin/bash" ] || [ ! -d "$PREFIX/bin" ]; then
    printf '%s\n' 'Запусти этот файл через bash в Termux.' >&2
    exit 1
fi
target=$PREFIX/bin/arz
if [ -e "$target" ] || [ -L "$target" ]; then
    printf '%s\n' 'Команда arz уже установлена. Старый файл не изменён.' >&2
    exit 1
fi
work=$(mktemp -d "$PREFIX/bin/.arz-install.XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
{
    printf '#!%s/bin/bash\n' "$PREFIX"
    cat <<'ARZ_COMMAND'
# ARZuku Offline 0.2.0 — @flexOwnerAL
set -eu
usage() {
    cat <<'ARZ_HELP'
ARZuku Offline 0.2.0
  arz doctor                 показать обычный UID и наличие системного su
  arz -- команда [аргументы] выполнить команду, не повышая права Termux
  arz root                   открыть root-оболочку (нужен ранее настроенный root)
  arz root -- команда        выполнить команду через системный su

Для root выдай разрешение Termux в менеджере root. Чтобы отозвать его,
открой тот же менеджер. SU — не ADB: это права root, а не ADB shell.
ARZ_HELP
}
find_su() {
    local f
    for f in /system/bin/su /system/xbin/su; do
        if [[ -x $f ]]; then printf '%s\n' "$f"; return 0; fi
    done
    return 1
}
case ${1:-help} in
    help|-h|--help) usage ;;
    --version) printf '%s\n' 'ARZuku Offline 0.2.0' ;;
    doctor)
        printf 'UID Termux: %s\n' "$(id -u)"
        if su_bin=$(find_su); then
            printf 'Системный su: %s. Проверь разрешение: arz root -- id\n' "$su_bin"
        else
            printf '%s\n' 'Системный su не виден. Без root доступны только права Termux.'
        fi
        ;;
    --)
        shift
        if [[ $# == 0 ]]; then usage >&2; exit 64; fi
        exec -- "$@"
        ;;
    root)
        shift
        if ! su_bin=$(find_su); then
            printf '%s\n' 'Системный su не виден. Нужен уже настроенный root с доступом для Termux.' >&2
            exit 69
        fi
        # Run the system shell, not a command resolved from the Termux toolchain.
        export PATH=/system/bin:/system/xbin
        unset ENV BASH_ENV CDPATH LD_PRELOAD LD_LIBRARY_PATH
        if [[ $# == 0 ]]; then exec "$su_bin"; fi
        if [[ $1 != -- || $# == 1 ]]; then usage >&2; exit 64; fi
        shift
        # Escape each argument for the Android shell interpreting the su -c string.
        if [[ -z $1 || $1 == -* ]]; then usage >&2; exit 64; fi
        cmd='PATH=/system/bin:/system/xbin; export PATH; command'
        for arg; do
            arg=${arg//\'/\'\\\'\'}
            cmd+=" '$arg'"
        done
        exec "$su_bin" -c "$cmd"
        ;;
    *) usage >&2; exit 64 ;;
esac
ARZ_COMMAND
} > "$work/arz"
chmod 700 "$work/arz"
# Atomic and does not clobber any command installed concurrently.
if ! ln -T -- "$work/arz" "$target"; then
    printf '%s\n' 'Не удалось создать arz. Старый файл не изменён.' >&2
    exit 1
fi
printf '%s\n' 'Готово. Для проверки: arz doctor'
