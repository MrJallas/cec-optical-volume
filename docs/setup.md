# Setup and removal

[Português](instalacao.md) · [Hardware and results](../README.md)

## Before the first command

This is a developer tool for one hardware profile. Confirm the exact TV, firmware, receiver and wiring in the README. The receiver’s TV input should already play optical audio. Keep its volume low. CEC negotiation may unmute it or change the logical source. The SAT workaround assumes the Sony’s HDMI inputs are empty. Do not run two editions of the bridge together.

The bridge uses the Android shell, vendor APIs and a temporary display surface. It reads events from two named physical remote interfaces, filters for volume and mute and does not log keystrokes. While it controls those keys, voice and phone volume controls may behave differently. The optional launcher uses a local ADB connection. **Debugging gives broad control of the TV.** Use only your own TV on a trusted network. Never forward a debugging port. Verify the host and authorization dialog. Disable debugging and revoke unused authorizations after removing the software.

If the receiver appears to have been muted automatically on wake, the bridge checks a filtered local Android log for the start of `TclMuteControlAction` (system UID 1000, tag `TclHdmiDfx`). It does not save or upload the log. A missing or ambiguous match leaves mute in place.

## Upgrading from v9

1. Keep your original v9 folder, including `build/`. If you use the launcher, select **Desativar início** in Volume Sony.
2. From that v9 folder, run `python3 cec_volume.py --serial "YOUR_SERIAL" remove` with your TV’s serial **before** rebuilding or replacing files. The installer checks the JAR hash. Confirm removal before continuing.
3. Prepare v10 in a separate folder and follow the steps below. If using the launcher, build it first with the same private `SIGNING_DIR` as before. Start the bridge from that build to clear the stop marker, then [update and enable the launcher](#optional-launcher).

## Run

1. Download and extract the bridge ZIP from [Releases](https://github.com/MrJallas/cec-optical-volume/releases/latest), or clone the source and run `bash build.sh`. Keep `cec_volume.py` and the `build` directory together. The ZIP includes the JAR. Source builds use Bash, Python 3.9+, JDK 21, Android SDK platform 36 and build-tools 36.0.0. Set `JAVA_HOME` and `ANDROID_HOME` to your installations. This edition was built on macOS. The Android target is API 34.
2. Install [Android platform-tools](https://developer.android.com/tools/releases/platform-tools). Follow [Android’s ADB instructions](https://developer.android.com/tools/adb) to authorize your computer on the TV. Use `adb devices` to identify the exact connected target listed as `device`. The installer never discovers or pairs with a TV.
3. In a shell, replace `YOUR_SERIAL` below with that value. The first command reads the route and CEC status. Note the original `system_audio` value.

```sh
TV='YOUR_SERIAL'
python3 cec_volume.py --serial "$TV" status
```

4. Continue only with `optical = True`, `optical_muted = False`, `sony_signature = True` and `cec_volume = True`. If `system_audio = False`, the following command stops unless you explicitly append `--enable-system-audio`. That flag **persistently enables HDMI System Audio Control**. Even with the setting already enabled, start can ask for an active audio session.

```sh
python3 cec_volume.py --serial "$TV" start --receiver STR-KM7000
```

5. Look for `running=true` and `owned=true`. Play something quietly. Tap VOL− once, wait for the display, then tap VOL+ once. Compare the front panel and sound. A CEC acknowledgment alone does not prove the speakers are playing.

## Stop or remove

If enabled, first choose **Desativar início** in the optional launcher. `stop` releases the TV buttons and keeps the installed JAR. `remove` also stops the bridge and deletes only the matching JAR. A small stop marker and lock may remain. Keep the matching local build until removal, including before upgrading.

```sh
python3 cec_volume.py --serial "$TV" stop
python3 cec_volume.py --serial "$TV" remove
```

Uninstall **Volume Sony** through the TV’s app settings if you installed it. Restore HDMI System Audio Control to its previous state in the TV settings if you changed it. Neither command disables CEC. If the connection drops during setup, check `status` before trying again. If the remote stops responding, use the receiver’s own controls and stop the bridge.

## Optional launcher

Build from source with `bash build.sh apk` after exporting `SIGNING_DIR` to a private, backed-up directory outside the checkout. This also requires OpenSSL and zip. The first build creates a local signing key. Keep it and the password file private. Install only your own signed build with `adb -s "$TV" install -r build/launcher.apk`. Use the same build for both components.

Open **Volume Sony → Ativar e testar**. Only approve the debugging request you just triggered if its fingerprint matches the one shown in the app. Persistent authorization is necessary for unattended startup. The button **Voltar para TV** requests the TV input when the bridge is running.

Startup requires the OS to deliver boot events, allow background jobs, and keep authorized ADB available on the TV’s loopback interface at port 5555. Local use does not guarantee that the debugging listener is isolated from the network. Skip this feature if unavailable. No cold boot or power-loss recovery has been validated.

## Troubleshooting

- **SAT** — Hold VOL− for about two seconds. Release on “Solte para voltar à TV”. Check the panel. Wait six seconds before retrying. This can change which device receives HDMI navigation commands.
- **“Mudo · toque em Mudo”** — If you want sound back, tap Mute once and wait. Holding it can trigger TalkBack. If a session request times out, check `status` before retrying.
- **No sound** — Check TV/OPT during playback, the receiver’s mute and `optical_muted` separately. A receiver can report volume even when the TV media stream is silent.
- **Wrong firmware or checksum** — Stop. Keep your original build for removal. An unknown JAR or link will be refused. Do not bypass the profile gates.

[Android HDMI-CEC architecture](https://source.android.com/docs/devices/tv/hdmi-cec) · [Sony STR-KM7000 manual in Portuguese, pp. 10 and 72](https://www.sony.com/electronics/support/res/manuals/W000/W0005138M.pdf)
