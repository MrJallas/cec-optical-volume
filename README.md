# CEC Optical Volume

[Português do Brasil](README.pt-BR.md) · [Setup & removal](docs/setup.md) · [How to adapt it](CONTRIBUTING.md) · [Releases](https://github.com/MrJallas/cec-optical-volume/releases)

**One TV remote, optical audio, no ARC required.** I built this for a TCL 65C6K and a Sony STR-KM7000. My TV displayed a warning every time I tried to change the volume on its fixed optical output. I wanted to keep my PC and PS5 plugged directly into the TV.

![A TOSLINK cable carries sound from the TCL to the Sony. A second HDMI cable connects HDMI IN on the TV to HDMI OUT on the receiver for two-way CEC control.](docs/wiring.svg)

The optical cable carries the audio. A separate HDMI connection carries volume commands and the receiver’s replies over **HDMI-CEC**. A Java process on the TV listens for the remote’s volume keys, sends the commands and draws a short-lived volume bar. It does not decode the audio. The computer can disconnect after starting the bridge.

> **Experimental. One hardware pair tested.** Optical alone cannot run this setup. You need an authorized Android Debug Bridge (ADB) connection and the matching firmware. This is an independent project, unaffiliated with TCL or Sony.

## What worked at home

| Test | Result |
| --- | --- |
| Short presses on the TCL remote | An early version jumped from 22 to 17 in one press. After filtering repeats and limiting retries, I observed one step per tap and matching TV and receiver numbers. |
| Display calibration | The mapping matched levels 14 through 22 on my receiver. Other values are estimates. |
| Sony switched to SAT | Two requests returned the receiver to TV with sound, while the PS5 picture stayed on screen. This depends on a very specific HDMI layout. |
| Wake from standby | I saw TV on the Sony after wake. In a later failure, the TV’s media stream stayed muted even though the receiver was unmuted. I restored optical audio and confirmed sound at the speakers. |
| Sony muted on wake | The TCL sent two mute commands while reconnecting over HDMI. Requesting the audio session once brought sound back at the same volume. |

**What changed in v10.** The bridge checks each HDMI negotiation separately. If the Sony is muted, the bridge looks for a matching automatic mute from the TCL and checks the audio state again. It can then request the session once for that event. It never presses Mute automatically. If the cause is unclear, the receiver stays muted.

I replayed the recorded failure against v10. The next live wake and a cold boot after power loss still need testing. The hardware results above come from the home builds. The public edition uses its own runtime path, package ID and installer. I built and tested it offline. [Upgrading from v9](docs/setup.md#upgrading-from-v9).

## Is your setup a match?

- **TV** — TCL 65C6K, Android 14 / API 34, `G15_4K_GB` / `G15`, firmware `V8-0016T01-LF1V048`.
- **Receiver** — Sony STR-KM7000 on **TV**, with **OPT** visible during playback. The HDMI name `AV AMP` alone cannot establish the model.
- **Remote** — TCL infrared or Bluetooth consumer-control interface. The on-screen prompts are in Portuguese.
- **Wiring** — TV optical out → Sony TV optical in. Sony HDMI out → a CEC-capable TV HDMI input. The receiver’s HDMI inputs were empty.

A different receiver might respond to CEC volume commands but report a different scale, handle mute differently, or switch inputs. A different TV also needs a compatible way to read the keys and recognize the optical route. [See the porting checklist](CONTRIBUTING.md) before changing any hardware checks.

## Try the checks without a TV

With JDK 21 and an existing Android SDK (platform 36, build-tools 36.0.0), use the build script below.

```sh
bash build.sh
```

This builds the bridge and runs the offline tests, including the optional launcher. It never connects to a TV. For a matching device, read [setup, permissions and removal](docs/setup.md) before running the installer. You can also [download the prebuilt bridge](https://github.com/MrJallas/cec-optical-volume/releases/latest).

## Using the remote

| Button | Action |
| --- | --- |
| Tap VOL+ or VOL− | Request one step. VOL− acts on release. Wait for the receiver’s reply. |
| Tap mute | Toggle once. Holding mute can trigger TalkBack on the TCL. |
| Hold VOL− for about two seconds, then release | Request the TV audio input if the Sony has switched to SAT. Check the receiver’s display. |

The bridge can suppress normal TV volume handling while active. The standby change waits for the TV to restore media audio, for up to 12 seconds. During that window the original optical warning can briefly return. The bridge leaves the Android media mute setting alone.

## Contributing

[Share a hardware report](https://github.com/MrJallas/cec-optical-volume/issues/new?template=compatibility.yml) with the model, firmware, connections and what you actually observed. Reports of incompatible combinations are useful too. Keep raw logs, addresses and pairing screens private.

Built by [MrJallas](https://github.com/MrJallas) with AI assistance. Project code is [MIT licensed](LICENSE). The optional launcher includes [adblib 1.3](https://github.com/tananaev/adblib) under its [own BSD license](launcher/vendor/LICENSE.adblib).
