#!/usr/bin/env bash
# ARZuku v0.1.0 — only use the explicitly USB-scoped ADB target.
set -euo pipefail
here=$(cd -- "$(dirname -- "$0")" && pwd)
app=io.github.flexowneral.arzuku
state=/data/local/tmp/arzuku
apk="$here/ARZuku.apk"
jar="$here/arz-core.jar"
case ${MSYSTEM:-} in
  MSYS*|MINGW*|UCRT*|CLANG*)
    apk=$(cygpath -aw "$apk"); jar=$(cygpath -aw "$jar")
    # Windows adb needs the phone's absolute paths left untouched.
    export MSYS2_ARG_CONV_EXCL='*'
    ;;
esac
command -v adb >/dev/null || { echo 'Нужен adb (Android Platform Tools) в PATH.' >&2; exit 1; }
[[ $(adb -d get-state) == device ]] || { echo 'Подключи ровно один телефон по USB и подтверди отладку.' >&2; exit 1; }
[[ $(adb -d shell id -u | tr -d '\r') == 2000 ]] || { echo 'Нужен обычный режим ADB shell (UID 2000), не root.' >&2; exit 1; }
stop_old() {
    adb -d shell -T sh -s <<'ANDROID'
set -eu
state=/data/local/tmp/arzuku
if [ ! -e "$state" ]; then exit 0; fi
[ ! -L "$state" ] && [ "$(stat -c '%u:%a' "$state")" = '2000:700' ]
if [ -f "$state/ready" ]; then
    CLASSPATH="$state/arz-core.jar" /system/bin/app_process /system/bin io.github.flexowneral.arzuku.core.UsbAdminMain "$state"
    for i in 1 2 3 4 5; do [ ! -f "$state/ready" ] && break; sleep 1; done
    [ ! -f "$state/ready" ] || { echo 'ARZuku did not stop in time.' >&2; exit 1; }
fi
ANDROID
}
case ${1:-} in
  --stop) stop_old; echo 'ARZuku остановлен.'; exit 0;;
  '') ;;
  *) echo 'Использование: bash start-usb.sh [--stop]' >&2; exit 2;;
esac
[[ -f $apk && -f $jar ]] || { echo 'Положи ARZuku.apk и arz-core.jar рядом со start-usb.sh (они есть в комплекте релиза).' >&2; exit 1; }
adb -d install -r "$apk"
stop_old
adb -d shell "umask 077; [ ! -L $state ] && mkdir -p $state && [ \"\$(stat -c '%u:%a' $state)\" = '2000:700' ] && rm -f $state/arz-core.jar"
adb -d push "$jar" "$state/arz-core.jar"
adb -d shell -T sh -s <<'ANDROID'
set -eu
umask 077
state=/data/local/tmp/arzuku
[ ! -L "$state" ] && [ "$(stat -c '%u:%a' "$state")" = '2000:700' ]
chmod 400 "$state/arz-core.jar"
# A stale readiness marker can remain after an unclean shutdown (e.g. reboot).
rm -f "$state/ready"
key=$(od -An -v -tx1 -N32 /dev/urandom | tr -d ' \n')
[ "${#key}" -eq 64 ]
printf '%s\n' "$key" >"$state/admin.key"
export CLASSPATH="$state/arz-core.jar"
nohup /system/bin/app_process /system/bin --nice-name=arzuku-broker io.github.flexowneral.arzuku.core.BrokerMain "$state" \
    </dev/null >"$state/log" 2>&1 &
pid=$!
for i in 1 2 3 4 5 6 7 8; do
    [ ! -f "$state/ready" ] || break
    kill -0 "$pid" 2>/dev/null || break
    sleep 1
done
if [ ! -f "$state/ready" ]; then
    cat "$state/log" >&2
    exit 1
fi
broadcast=$(am broadcast -f 0x20 --user 0 -n io.github.flexowneral.arzuku/.ActivationReceiver \
    -a io.github.flexowneral.arzuku.USB_ACTIVATE --es token "$key")
case "$broadcast" in
    *'result=-1'*) ;;
    *) echo 'Android did not confirm delivery of the activation key.' >&2; exit 1;;
esac
am start --user 0 -n io.github.flexowneral.arzuku/.MainActivity >/dev/null
ANDROID
printf '\nARZuku запущен. USB можно отключить. Открой ARZuku → Настройка Termux.\n'
