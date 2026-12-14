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
valid "$jar" || finish FILE
answer=$(CLASSPATH="$jar" app_process /system/bin tv.sony.Bridge request-tv 2>/dev/null) || finish WAIT
[ "$answer" = REQUESTED ] && finish REQUESTED
finish WAIT
