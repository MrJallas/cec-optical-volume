from unittest import TestCase, mock
from pathlib import Path
import cec_volume as c

REPORT = """system_audio_control = 1
  mSystemAudioActivated: true
  CEC: logical_address: 0x05 vendor_id: 524358 display_name: AV AMP power_status: 0 physical_address: 0x1000
  hdmi_cec_enabled (int): 1
  volume_control_enabled (int): 1
  [R] time=2026-01-01 12:00:00 message=<Report Audio Status> 50:7A:12
Current device: 0x80000; Pre device: 0x80
Spdif mute    : 0, Pre mute: 1, isVolMute: 0, g_optical_is_config: 0"""


class Fixture:
    def __init__(self, report=REPORT):
        self.sent = []
        self.report = report
        self.profile = c.PROFILE
        self.file = "absent"
        self.alive = False

    def shell(self, command):
        self.sent.append(command)
        if command.startswith("getprop "):
            return "\n".join(self.profile)
        if command == c.READ:
            return self.report
        if command.startswith("if [ -L"):
            return self.file
        if command.startswith("mktemp "):
            return c.BASE + ".upload.ab1234"
        if command.startswith("sha256sum "):
            return "abc  " + command.split()[1]
        if command.startswith("chmod "):
            self.file = "abc  " + c.REMOTE
            return ""
        if command.startswith("if [ -f"):
            return ""
        if command.startswith("nohup "):
            self.alive = True
            return ""
        if command == c.JAVA + "state":
            if self.alive:
                return "awake=true remote=true running=true owned=true blocked=true cec=true focus=524288"
            return "awake=true remote=true running=false owned=false blocked=false focus=524288"
        if command == c.JAVA + "stop":
            self.alive = False
            return "STOP"
        if command == c.JAVA + "recover":
            return ""
        if command.startswith("test ! -L ") and "unlink" in command:
            self.file = "absent"
            return ""
        raise AssertionError(command)

    def adb(self, *args):
        self.sent.append(args)
        return ""


class CLI(TestCase):
    def test_status_no_build(self):
        tv = Fixture()
        with mock.patch.object(c, "BUILD", Path("nonexistent-artifacts")):
            c.run(tv, "status")
        self.assertEqual(len(tv.sent), 2)
        self.assertTrue(tv.sent[0].startswith("getprop "))
        self.assertEqual(tv.sent[1], c.READ)

    def test_dual_mute(self):
        self.assertFalse(c.diagnose(REPORT)["optical_muted"])
        for old, new in [("isVolMute: 0","isVolMute: 1"),("mute    : 0","mute    : 1")]:
            self.assertTrue(c.diagnose(REPORT.replace(old, new))["optical_muted"])

    def test_incomplete(self):
        with self.assertRaises(ValueError):
            c.diagnose(REPORT + "\nsystem_audio_control = 0")
        with self.assertRaises(ValueError):
            c.diagnose("")

    @mock.patch.object(c.time, "sleep")
    def test_route_change_during_enable(self, _):
        before = c.diagnose(REPORT.replace("system_audio_control = 1","system_audio_control = 0"))
        for changed in ["isVolMute: 0", "volume_control_enabled (int): 1", "AV AMP"]:
            tv = mock.Mock()
            after = REPORT.replace("Activated: true","Activated: false")
            after = after.replace(changed, "isVolMute: 1" if changed.startswith("isVolMute") else "unknown")
            tv.shell.side_effect = ["", after]
            with self.assertRaises(ValueError):
                c.prepare_audio(tv, before, True)
            self.assertEqual(tv.shell.call_count, 2)
            self.assertEqual(tv.shell.call_args_list[-1], mock.call(c.READ))

    def test_exact_firmware(self):
        tv = Fixture()
        tv.profile = c.PROFILE[:-1]+("new",)
        with self.assertRaises(ValueError):
            c.run(tv,"start",True)
        self.assertEqual(len(tv.sent),1)

    @mock.patch.object(c, "local_artifact", return_value=(Path("dummy"),"abc"))
    def test_fail_closed(self, _):
        for item in ["AV AMP","0x80000","volume_control_enabled (int): 1","system_audio_control = 1","isVolMute: 0"]:
            tv = Fixture(REPORT.replace(item, item[:-1]+"1" if item.endswith("0") else item[:-1]+"0"))
            with self.assertRaises(ValueError):
                c.run(tv,"start")
            self.assertEqual(len(tv.sent),3)
        for existing in ["link","other", ""]:
            tv = Fixture()
            tv.file = existing
            with self.assertRaises(ValueError):
                c.run(tv, "start")
            self.assertEqual(len(tv.sent),2)

    @mock.patch.object(c.time, "sleep")
    @mock.patch.object(c, "local_artifact", return_value=(Path("dummy"),"abc"))
    def test_lifecycle(self, *_):
        tv = Fixture()
        c.run(tv, "start")
        c.run(tv, "start")
        self.assertEqual(sum(str(i).startswith("nohup ") for i in tv.sent),1)
        self.assertTrue(tv.alive)
        c.run(tv, "stop")
        self.assertFalse(tv.alive)
        c.run(tv, "remove")
        self.assertEqual(tv.file, "absent")
        self.assertFalse(any("cec_setting set" in str(i) or "setsam" in str(i) for i in tv.sent))
