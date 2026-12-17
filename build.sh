#!/usr/bin/env bash
# Local build. Runs offline and never connects to a TV.
set -euo pipefail
cd "$(dirname "$0")"
case "${1:-test}" in test|apk) ;; *) echo 'Usage: bash build.sh [test|apk]' >&2; exit 2;; esac
if [ -n "${JAVA_HOME:-}" ]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
platform="$sdk/platforms/android-36/android.jar"
tools="$sdk/build-tools/36.0.0"
if [ ! -r "$platform" ] || [ ! -x "$tools/d8" ]; then
    echo 'Set ANDROID_HOME to an Android SDK with platform 36 and build-tools 36.0.0.' >&2
    exit 1
fi
mkdir -p build launcher/build
tmp="$(mktemp -d "$PWD/build/compile.XXXXXXXX")"
trap 'rm -rf -- "$tmp"' EXIT
mkdir -p "$tmp"/{classes,tests,app,dex,assets}
javac --release 11 -g:none -encoding UTF-8 -cp "$platform" -d "$tmp/classes" bridge/src/tv/sony/*.java
javac --release 11 -encoding UTF-8 -cp "$tmp/classes" -d "$tmp/tests" bridge/test/*.java
for suite in Check GestoTeste WakeMuteTest; do
    java -ea -cp "$tmp/tests:$tmp/classes" "tv.sony.$suite"
done
jar --create --file "$tmp/classes.jar" -C "$tmp/classes" .
"$tools/d8" --min-api 34 --lib "$platform" --output "$tmp/volume.jar" "$tmp/classes.jar"
python3 - "$tmp" <<'PY'
import hashlib, pathlib, sys
tmp = pathlib.Path(sys.argv[1])
jar = (tmp/'volume.jar').read_bytes()
digest = hashlib.sha256(jar).hexdigest()
for name in ('iniciar.sh','voltar.sh'):
    src = (pathlib.Path('launcher/assets')/name).read_text()
    assert src.count('@BRIDGE_SHA256@') == 1
    (tmp/'assets'/name).write_text(src.replace('@BRIDGE_SHA256@',digest))
(tmp/'assets/volume.jar').write_bytes(jar)
(tmp/'bridge.sha256').write_text(digest+'\n')
PY
cp launcher/assets/LICENSE.adblib "$tmp/assets/"
mkdir -p launcher/build/assets
cp "$tmp/assets/"* launcher/build/assets/
javac --release 11 -g:none -encoding UTF-8 -cp "$platform" -d "$tmp/app" launcher/src/*.java launcher/vendor/com/tananaev/adblib/*.java
javac -cp "$tmp/app" -d "$tmp/tests" launcher/test/Checks.java
java -ea -cp "$tmp/app:$tmp/tests" io.github.mrjallas.cecvolume.Checks
python3 launcher/test/startup.py
python3 -B -m unittest discover -s tests
cp "$tmp/volume.jar" "$tmp/bridge.sha256" build/
echo 'Bridge ready in build/'
if [ "${1:-test}" != apk ]; then exit 0; fi
: "${SIGNING_DIR:?Set SIGNING_DIR to a private directory outside this repository}"
umask 077
mkdir -p "$SIGNING_DIR"
keys="$(cd "$SIGNING_DIR" && pwd -P)"
case "$keys/" in "$(pwd -P)/"*) echo "Keep signing files outside the checkout" >&2; exit 1;; esac
if [ ! -e "$keys/key.p12" ] && [ ! -e "$keys/local.pass" ]; then
    openssl rand -hex 32 > "$keys/local.pass"
    keytool -genkeypair -storetype PKCS12 -keystore "$keys/key.p12" -alias volume -keyalg RSA -keysize 3072 -validity 9125 -dname 'CN=CEC Optical Volume local' -storepass:file "$keys/local.pass"
fi
"$tools/aapt2" compile --dir launcher/res -o "$tmp/res.zip"
"$tools/aapt2" link --manifest launcher/AndroidManifest.xml -I "$platform" -A "$tmp/assets" -o "$tmp/base.apk" "$tmp/res.zip"
jar --create --file "$tmp/launcher.jar" -C "$tmp/app" .
"$tools/d8" --min-api 34 --lib "$platform" --output "$tmp/dex" "$tmp/launcher.jar"
(cd "$tmp/dex"; zip -q -0 "$tmp/base.apk" classes.dex)
"$tools/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$keys/key.p12" --ks-pass "file:$keys/local.pass" --ks-key-alias volume --out "$tmp/launcher.apk" "$tmp/aligned.apk"
"$tools/apksigner" verify "$tmp/launcher.apk"
cp "$tmp/launcher.apk" build/
echo 'Self-signed launcher ready in build/launcher.apk'
