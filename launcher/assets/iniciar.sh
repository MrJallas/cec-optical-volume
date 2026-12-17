# Fixed operation for the TCL and the signed Volume Sony package.
finish() { echo "SONY3_$1"; exit 0; }
[ "$(getprop ro.product.name)" = G15_4K_GB ] || finish BUILD
[ "$(getprop ro.product.device)" = G15 ] || finish BUILD
[ "$(getprop ro.build.version.sdk)" = 34 ] || finish BUILD
[ "$(getprop ro.software.version_id)" = V8-0016T01-LF1V048 ] || finish BUILD
[ "$(getprop sys.boot_completed)" = 1 ] || finish WAIT
base=/data/local/tmp/cec-optical-volume
jar=$base.jar
hash=@BRIDGE_SHA256@
valid() { [ ! -L "$1" ] && [ -f "$1" ] && [ "$(sha256sum "$1" | cut -d' ' -f1)" = "$hash" ]; }
[ -e "$base.stop" ] && finish STOP
if [ ! -e "$jar" ] && [ ! -L "$jar" ]; then
  apk=$(pm path io.github.mrjallas.cecvolume | sed -n '1s/^package://p')
  case "$apk" in /data/app/*/base.apk) ;; *) finish FILE ;; esac
  tmp=$(mktemp "$base.boot.XXXXXX") || finish FILE
  trap 'rm -f "$tmp"' EXIT
  unzip -p "$apk" assets/volume.jar > "$tmp" || finish FILE
  valid "$tmp" && chmod 444 "$tmp" && mv -n "$tmp" "$jar" || finish FILE
fi
valid "$jar" || finish FILE
state() { CLASSPATH="$jar" app_process /system/bin tv.sony.Bridge state 2>/dev/null; }
info=$(state) || finish WAIT
case "$info" in
  *"v=10 "*"running=true"*) finish ALREADY ;;
  *"v=10 "*"running=false"*) ;;
  *) finish WAIT ;;
esac
case "$(cmd hdmi_control cec_setting get system_audio_control 2>/dev/null)" in
  *"system_audio_control = 1"*) ;;
  *"system_audio_control = 0"*) finish SETTING ;;
  *) finish WAIT ;;
esac
[ -e "$base.stop" ] && finish STOP
nohup setsid /system/bin/sh -c 'export CLASSPATH=/data/local/tmp/cec-optical-volume.jar; app_process /system/bin tv.sony.Bridge start; app_process /system/bin tv.sony.Bridge recover' </dev/null >/dev/null 2>&1 &
sleep 2
case "$(state)" in *"v=10 "*"running=true"*) finish STARTED ;; *) finish WAIT ;; esac
