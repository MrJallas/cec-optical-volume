# Can this work with my receiver? / Funciona no meu receiver?

[Open a hardware report / Relatar um aparelho](https://github.com/MrJallas/cec-optical-volume/issues/new?template=compatibility.yml)

Reports in English or Portuguese are welcome. Start with observations you already have. No ADB access or installation is required to describe a setup. Keep serial numbers, IP and MAC addresses, screenshots with account details, full logs and pairing data private.

Aceito relatos em português e inglês. Basta contar o que já observou. Não é preciso instalar nada para descrever seu conjunto. Não inclua números de série, endereços IP ou MAC, imagens com dados pessoais, registros completos ou dados de pareamento.

## Porting checklist

| Evidence to collect | Why it matters | Implementation |
| --- | --- | --- |
| TV output device, firmware and IR/BT interface names | The Android version alone does not identify vendor APIs. | [Audio](bridge/src/tv/sony/Audio.java), [Ports](bridge/src/tv/sony/Ports.java), [Remote](bridge/src/tv/sony/Remote.java) |
| CEC identity, power state, volume and mute reports | Acknowledging a key press and reporting a new volume are different events. | [Status](bridge/src/tv/sony/Status.java), [Control](bridge/src/tv/sony/Control.java) |
| Paired panel and CEC levels at several comfortable volumes | The Sony estimate is `ceil(74 × CEC / 100)`. A dB display or a different range needs its own calibration. | [SonyScale](bridge/src/tv/sony/SonyScale.java) |
| Physical wiring, active input and CEC addresses | Two devices in this setup both reported 1.0.0.0. This is an observation, not a wiring recommendation. | [SatRoute](bridge/src/tv/sony/SatRoute.java), [InputReturn](bridge/src/tv/sony/InputReturn.java) |
| TV media mute, receiver mute and elapsed time on wake | Key handling must leave room for native media restoration. | [Recovery](bridge/src/tv/sony/Recovery.java), [Bridge](bridge/src/tv/sony/Bridge.java) |
| Automatic mute on wake | Match the CEC sequence to an independent firmware event. Preserve mute when evidence is missing or ambiguous. | [WakeMute](bridge/src/tv/sony/WakeMute.java), [synthetic tests](bridge/test/WakeMuteTest.java) |

A port should add explicit profile selection, sanitized fixtures and offline tests. Keep unrecognized hardware disabled. Leave SAT recovery off for new profiles until there is independent evidence for their input routing. Update the installer, launcher guards and docs together. Report simulated, installed and physically confirmed behavior separately. Run `bash build.sh` before a pull request.

## O que muda em outro conjunto

Verifique se a TV consegue identificar a saída óptica e as teclas do controle, se o receiver responde ao CEC e como o nível informado corresponde ao visor. Comece com níveis confortáveis. Não é preciso testar o volume máximo. Separe o mudo da TV do mudo do receiver ao verificar a retomada. Só permita a reconexão automática com o receiver em mudo se houver um evento do firmware que confirme a origem do comando. Teste também o mudo manual e duas negociações seguidas.

No meu conjunto, o PS5 e o Sony anunciaram o mesmo endereço físico HDMI, 1.0.0.0. A rotina de SAT depende dessa condição. Uma adaptação deve manter o retorno automático desativado até entender o roteamento do novo conjunto. Inclua testes com dados fictícios e identifique o que foi simulado e o que foi confirmado no aparelho. Rode `bash build.sh` antes de enviar uma contribuição.

## Components and licensing

The Java bridge runs on the TV. The Python CLI communicates through a selected ADB transport. The optional Android launcher uses two fixed scripts over loopback. `build.sh` inserts the bridge hash into staged scripts and packages the same JAR. The public paths and package ID differ from the home version to keep the deployments separate.

Project changes are submitted under MIT. The six Java files under `launcher/vendor/com/tananaev/adblib` come from `com.tananaev:adblib:1.3`, sources archive SHA-256 `2bdbb9cc32d68d70756c3461bd2b2e97b3fa6d3728287842e20844ae59cf1078`. Retain [the upstream notice](launcher/vendor/LICENSE.adblib) and its packaged copy.
