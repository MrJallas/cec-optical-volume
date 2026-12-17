# Instalação e remoção

[English](setup.md) · [Aparelhos e resultados](../README.pt-BR.md)

## Antes de começar

Confira os dois modelos, o firmware e as ligações no README. A entrada TV do Sony já deve reproduzir o áudio óptico. Deixe o volume baixo. Ao negociar o controle de áudio pelo HDMI, a TV pode tirar o receiver do mudo ou alterar a fonte lógica. A correção de SAT presume que as entradas HDMI do Sony estão vazias. Evite rodar duas edições juntas.

A ponte usa o shell do Android, funções específicas da TCL e uma barra temporária na tela. Ela lê os eventos de duas interfaces do controle, filtra os botões de volume e mudo e não grava as teclas. Com a ponte ativa, o volume por voz ou celular pode se comportar de outro jeito. O iniciador opcional também usa ADB localmente. **A depuração dá acesso amplo à TV.** Use apenas no seu aparelho em uma rede confiável. Não exponha portas de depuração à internet. Confira a identificação de quem solicita acesso. Ao remover o programa, revogue autorizações desnecessárias e desative a depuração.

Se houver indício de mudo automático no receiver ao sair do repouso, a ponte consulta o registro local do Android. O filtro busca o início de `TclMuteControlAction` no serviço do sistema (UID 1000, tag `TclHdmiDfx`). A ponte não salva nem transmite o registro. Se a origem ficar em dúvida, o mudo é mantido.

## Atualizar da v9

1. Guarde a pasta original da v9, inclusive `build/`. Se usa o iniciador, selecione **Desativar início** no Volume Sony.
2. Na pasta da v9, rode `python3 cec_volume.py --serial "SEU_SERIAL" remove` com o identificador da TV **antes** de recompilar ou trocar os arquivos. O instalador verifica o hash do JAR. Confirme a remoção antes de continuar.
3. Prepare a v10 em outra pasta e siga os passos abaixo. Se usa o iniciador, compile-o primeiro com a mesma pasta privada `SIGNING_DIR` da versão anterior. Inicie a ponte dessa compilação para liberar o início automático. Depois, [atualize e ative o iniciador](#iniciador-opcional).

## Instalar

1. Extraia o ZIP da ponte em [Releases](https://github.com/MrJallas/cec-optical-volume/releases/latest) ou baixe o código e rode `bash build.sh`. Mantenha `cec_volume.py` junto à pasta `build`. O ZIP já inclui o JAR. Para compilar, usamos Bash, Python 3.9+, JDK 21, Android SDK plataforma 36 e build-tools 36.0.0. Aponte `JAVA_HOME` e `ANDROID_HOME` para as instalações locais. A compilação foi feita no macOS para Android API 34.
2. Instale o [Android platform-tools](https://developer.android.com/tools/releases/platform-tools) e siga as [orientações de pareamento do Android](https://developer.android.com/tools/adb). Em `adb devices`, identifique a TV autorizada com estado `device`. O instalador não procura aparelhos nem faz o pareamento.
3. Substitua `SEU_SERIAL` pelo identificador da TV. O diagnóstico mostra a rota e o estado do CEC. Anote o valor inicial de `system_audio`.

```sh
TV='SEU_SERIAL'
python3 cec_volume.py --serial "$TV" status
```

4. Confira se aparecem `optical = True`, `optical_muted = False`, `sony_signature = True` e `cec_volume = True`. Com `system_audio = False`, o programa para e pede uma escolha. Acrescentar `--enable-system-audio` ao final do comando abaixo **ativa o controle de áudio HDMI de forma persistente**. Com o ajuste já ativo, a ponte ainda pode solicitar uma sessão de áudio.

```sh
python3 cec_volume.py --serial "$TV" start --receiver STR-KM7000
```

5. Confira `running=true` e `owned=true`. Reproduza algo em volume baixo. Dê um toque em VOL−, espere a barra e dê um toque em VOL+. Compare o visor do Sony com a tela e confira o som nas caixas. Uma resposta HDMI sozinha não comprova que há áudio.

## Parar e remover

Se ativou o iniciador, use **Desativar início** no app. `stop` devolve os botões à TCL e mantém o arquivo instalado. `remove` também para o programa e remove o JAR correspondente. Podem ficar os pequenos arquivos de parada e trava. Guarde a mesma versão local para remover o programa antes de atualizar.

```sh
python3 cec_volume.py --serial "$TV" stop
python3 cec_volume.py --serial "$TV" remove
```

Desinstale **Volume Sony** nas configurações da TV se instalou o app. Caso tenha mudado o controle de áudio HDMI, volte ao ajuste que você anotou. Os comandos não desligam o CEC. Se perder a conexão durante a instalação, confira `status` antes de tentar de novo. Se o controle parar de responder, use os botões do receiver e pare a ponte.

## Iniciador opcional

Para compilar, exporte `SIGNING_DIR` apontando para uma pasta privada fora do repositório e rode `bash build.sh apk`. É preciso ter OpenSSL e zip. A primeira compilação cria uma chave de assinatura. Guarde a chave e o arquivo de senha em local privado com cópia de segurança. Instale o APK assinado por você usando `adb -s "$TV" install -r build/launcher.apk`. Use a mesma compilação nas duas partes.

Abra **Volume Sony → Ativar e testar**. Autorize somente a solicitação que acabou de iniciar e cuja identificação coincida com a exibida pelo app. O início sem intervenção depende de autorização persistente. O botão **Voltar para TV** pede a entrada TV quando a ponte está rodando.

O Android precisa entregar o aviso de inicialização, permitir execução em segundo plano e manter o ADB local autorizado na porta 5555. O fato de o app usar a própria TV como destino não garante que a porta esteja isolada da rede. Se não houver essa condição, pule o iniciador. A partida após reinício completo ou queda de energia ainda não foi validada.

## Se algo der errado

- **SAT** — Segure VOL− por cerca de dois segundos e solte quando aparecer “Solte para voltar à TV”. Confira o visor e aguarde seis segundos antes de tentar de novo. O destino dos comandos HDMI nos menus do videogame pode mudar.
- **“Mudo · toque em Mudo”** — Para ouvir o som, dê um toque curto em Mudo e aguarde. Segurar o botão pode ativar o TalkBack. Se a reconexão exceder o tempo de espera, confira `status` antes de repetir.
- **Sem som** — Confira TV/OPT durante a reprodução, o mudo do receiver e `optical_muted` separadamente. O número do volume pode mudar no Sony mesmo com o áudio da TV em mudo.
- **Firmware ou arquivo diferente** — Pare e use o pacote que fez a instalação para removê-la. Não ignore a identificação do equipamento.

[Serviço HDMI-CEC do Android](https://source.android.com/docs/devices/tv/hdmi-cec) · [Manual do STR-KM7000, páginas 10 e 72](https://www.sony.com/electronics/support/res/manuals/W000/W0005138M.pdf)
