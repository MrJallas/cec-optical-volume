#!/usr/bin/env python3
"""Control the TCL 65C6K / Sony STR-KM7000 bridge on one authorized ADB device."""
import argparse
import hashlib
from pathlib import Path
import re
import subprocess
import sys
import time

PROFILE = ("TCL", "G15_4K_GB", "G15", "34", "V8-0016T01-LF1V048")
BASE = "/data/local/tmp/cec-optical-volume"
REMOTE = BASE + ".jar"
JAVA = f"CLASSPATH={REMOTE} app_process /system/bin tv.sony.Bridge "
BUILD = Path(__file__).resolve().parent / "build"
READ = (
    "cmd hdmi_control cec_setting get system_audio_control; "
    "dumpsys hdmi_control | grep -E 'mSystemAudioActivated:|logical_address: 0x05 |Report Audio Status|hdmi_cec_enabled |volume_control_enabled '; "
    "dumpsys media.audio_flinger | grep -E '^Current device:|^Spdif mute'"
)


class TV:
    def __init__(self, serial):
        if not serial or serial.startswith("-") or any(c.isspace() for c in serial):
            raise ValueError("Use one serial from adb devices.")
        self.serial = serial

    def adb(self, *args):
        cmd = ["adb", "-s", self.serial, *args]
        return subprocess.run(cmd, text=True, capture_output=True, timeout=20, check=True).stdout.strip()

    def shell(self, command):
        return self.adb("shell", command)


def diagnose(text):
    def one(pattern):
        values = set(re.findall(pattern, text, re.MULTILINE))
        if len(values) != 1:
            raise ValueError("Unknown TCL status format. Stopping.")
        return values.pop()

    reports = re.findall(r"\[R\].*?time=([0-9: -]+) message=<Report Audio Status> 50:7A:([0-9A-Fa-f]{2})", text)
    return {
        "system_audio": one(r"^system_audio_control = ([01])\s*$") == "1",
        "session": one(r"mSystemAudioActivated: (true|false)") == "true",
        "optical": int(one(r"^Current device: (0x[0-9a-fA-F]+)"), 16) == 0x80000,
        "optical_muted": (one(r"^Spdif mute\s*: ([01])") == "1" or
                          bool(re.search(r"^Spdif mute\b.*\bisVolMute:\s*1\b", text, re.M))),
        "sony_signature": bool(re.search(r"logical_address: 0x05 .*vendor_id: 524358 display_name: AV AMP power_status: 0\b", text)),
        "cec_volume": all(re.search(r"\b" + key + r" \(int\): 1\b", text)
                          for key in ("hdmi_cec_enabled", "volume_control_enabled")),
        "last_cec_report": reports[-1] if reports else None,
    }


def check_profile(tv):
    names = ("ro.product.manufacturer", "ro.product.name", "ro.product.device",
             "ro.build.version.sdk", "ro.software.version_id")
    if tuple(tv.shell("; ".join("getprop " + n for n in names)).splitlines()) != PROFILE:
        raise ValueError("TV or firmware does not match the reference profile.")


def local_artifact():
    jar = BUILD / "volume.jar"
    digest = (BUILD / "bridge.sha256").read_text().strip()
    if hashlib.sha256(jar.read_bytes()).hexdigest() != digest:
        raise ValueError("Local JAR checksum mismatch. Check the release or rebuild.")
    return jar, digest


def installed(tv, digest):
    result = tv.shell(f"if [ -L {REMOTE} ]; then echo link; elif [ -e {REMOTE} ]; then sha256sum {REMOTE}; else echo absent; fi")
    if result == "absent":
        return False
    if result.split() != [digest, REMOTE]:
        raise ValueError("A different bridge or link is present. Use its matching build to remove it first.")
    return True


def stop(tv):
    tv.shell(JAVA + "stop")
    for _ in range(10):
        time.sleep(0.45)
        if "running=false" in tv.shell(JAVA + "state"):
            tv.shell(JAVA + "recover")
            state = tv.shell(JAVA + "state")
            if all(flag in state for flag in ("owned=false", "blocked=false", "running=false")):
                print("Stopped. The TV owns its volume buttons.")
                return
            break
    raise RuntimeError("Could not confirm button release. Check the TV before retrying.")


def check_route(flags):
    if not all(flags[key] for key in ("optical", "sony_signature", "cec_volume")):
        raise ValueError("Check optical output, Sony identity, power and CEC volume settings.")
    if flags["optical_muted"]:
        raise ValueError("Optical audio is muted. Check the TV first.")


def prepare_audio(tv, flags, enable):
    check_route(flags)
    if not flags["system_audio"]:
        if not enable:
            raise ValueError("System Audio Control is off. Record that setting before opting in with --enable-system-audio.")
        tv.shell("cmd hdmi_control cec_setting set system_audio_control 1")
        time.sleep(3.5)
        flags = diagnose(tv.shell(READ))
        check_route(flags)
    if flags["system_audio"] and not flags["session"]:
        tv.shell("cmd hdmi_control setsam on")
        time.sleep(3.5)
        flags = diagnose(tv.shell(READ))
    if not all(flags[k] for k in ("session","system_audio","optical","sony_signature","cec_volume")) or flags["optical_muted"]:
        raise RuntimeError("Audio route not ready. Check the receiver, TV and System Audio Control.")


def run(tv, action, enable=False):
    check_profile(tv)
    if action == "status":
        for key, value in diagnose(tv.shell(READ)).items():
            print(f"{key} = {value}")
        if (BUILD / "bridge.sha256").is_file():
            _, digest = local_artifact()
            print(tv.shell(JAVA + "state") if installed(tv, digest) else "No bridge installed.")
        return
    jar, digest = local_artifact()
    present = installed(tv, digest)
    if action in ("stop", "remove"):
        if not present:
            print("No bridge installed.")
            return
        stop(tv)
        if action == "remove" and installed(tv, digest):
            tv.shell(f"test ! -L {REMOTE} && test \"$(sha256sum {REMOTE} | cut -d' ' -f1)\" = {digest} && unlink {REMOTE}")
            if installed(tv, digest):
                raise RuntimeError("Removal not confirmed.")
            print("JAR removed. Stop marker retained to prevent automatic restart.")
        return
    if action != "start":
        raise ValueError("Unknown action.")
    if present and "running=true" in tv.shell(JAVA + "state"):
        print("Already running. Use status to check the audio route.")
        return
    prepare_audio(tv, diagnose(tv.shell(READ)), enable)
    if not present:
        # The target belongs to this distribution. Never replace a different build.
        tmp = tv.shell(f"mktemp {BASE}.upload.XXXXXX")
        if not re.fullmatch(re.escape(BASE) + r"\.upload\.[a-zA-Z0-9]{6}", tmp):
            raise RuntimeError("Unexpected staging name.")
        try:
            tv.adb("push", str(jar), tmp)
            if tv.shell("sha256sum " + tmp).split() != [digest, tmp]:
                raise RuntimeError("Incomplete transfer.")
            tv.shell(f"chmod 444 {tmp} && mv -n {tmp} {REMOTE}")
        finally:
            tv.shell(f"if [ -f {tmp} ]; then unlink {tmp}; fi")
    if not installed(tv, digest):
        raise RuntimeError("Install not confirmed.")
    state = tv.shell(JAVA + "state")
    if "awake=true" not in state or "remote=true" not in state or "focus=524288" not in state:
        raise RuntimeError("Check TV power, optical output and the physical remote.")
    tv.shell("nohup setsid /system/bin/sh -c '" + JAVA + "start; " + JAVA + "recover' </dev/null >/dev/null 2>&1 &")
    for _ in range(6):
        time.sleep(0.7)
        state = tv.shell(JAVA + "state")
        if all(f in state for f in ("running=true","owned=true","remote=true","blocked=true","cec=true","focus=524288")):
            print(state)
            return
    stop(tv)
    raise RuntimeError("Bridge did not become ready.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True, help="Already authorized target shown by adb devices")
    parser.add_argument("action", choices=["status","start","stop","remove"])
    parser.add_argument("--enable-system-audio", action="store_true", help="Allow start to turn on HDMI System Audio Control persistently")
    parser.add_argument("--receiver", choices=["STR-KM7000"], help="Confirm the model printed on your receiver before start")
    args = parser.parse_args()
    if args.action == "start" and not args.receiver:
        parser.error("Confirm --receiver STR-KM7000. The HDMI name alone cannot verify this.")
    if args.action != "start" and args.enable_system_audio:
        parser.error("--enable-system-audio only applies to start")
    try:
        run(TV(args.serial), args.action, args.enable_system_audio)
    except (OSError, subprocess.SubprocessError):
        print("Stopped. Check the local build files, adb devices and TV authorization.", file=sys.stderr)
        return 1
    except (ValueError, RuntimeError) as err:
        print(f"Stopped: {err}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
