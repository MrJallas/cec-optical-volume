# CEC Optical Volume

[English](README.md) · [Instalação e remoção](docs/instalacao.md) · [Como contribuir](CONTRIBUTING.md) · [Versões](https://github.com/MrJallas/cec-optical-volume/releases)

**Um controle só, áudio pela fibra e sem precisar de ARC.** Quando troquei de TV, minha TCL 65C6K passou a mostrar um aviso toda vez que eu tentava ajustar o volume da saída óptica. Queria continuar usando meu Sony STR-KM7000 e manter o PC e o PS5 ligados diretamente na TV.

![A fibra leva áudio da TCL ao Sony. O HDMI liga a entrada da TV à saída HDMI do receiver para trocar comandos e respostas por CEC.](docs/wiring.svg)

Mantive a fibra para o som. Um segundo cabo, ligado à **saída HDMI do Sony** e a uma **entrada HDMI da TCL**, leva os comandos de volume e as respostas pelo protocolo HDMI-CEC. Um programa em Java roda na TV, reconhece os botões do controle e exibe uma barra com o nível estimado do receiver. Ele não recodifica o áudio. Depois que o programa inicia, o computador pode ser desligado.

> **Projeto experimental, testado em um único conjunto.** Só o cabo óptico não basta. A instalação precisa de depuração autorizada via ADB e da versão de firmware indicada. Este é um projeto independente, sem vínculo com a TCL ou a Sony.

## O que testei em casa

| Teste | Resultado |
| --- | --- |
| Toques curtos no controle | Na primeira tentativa, um toque derrubou o volume de 22 para 17. Depois de filtrar repetições e limitar os reenvios, observei um passo por toque e o mesmo número na TV e no Sony. |
| Calibração da barra | Os valores de 14 a 22 bateram com o visor do meu receiver. Os demais são estimativas. |
| Sony mudou para SAT | Em dois testes, o comando de retorno trouxe o áudio de volta para TV e manteve a imagem do PS5. Esse comportamento depende das ligações HDMI. |
| Saída do repouso | Vi o Sony voltar à entrada TV. Em uma ocasião, o Android permaneceu em mudo mesmo com o receiver sem mudo. Recuperei a saída óptica e ouvi o som nas caixas. |
| Sony em mudo ao ligar a TV | A TCL mandou dois comandos de mudo enquanto retomava a conexão HDMI. Pedi uma vez para restabelecer a sessão de áudio e o som voltou no mesmo volume. |

**O que mudou na v10.** Agora a ponte analisa cada negociação HDMI separadamente. Se o Sony estiver em mudo, ela procura o registro do comando automático da TCL e confere de novo o estado do áudio. Com a origem confirmada, pode pedir a reconexão uma vez por ocorrência. A ponte nunca aperta Mudo por conta própria. Na dúvida, preserva o mudo.

Reproduzi a falha com os registros da TV e a v10 reconheceu os dois comandos. Ainda falta testar a próxima saída real do repouso e a partida após uma queda de energia. Os resultados nos aparelhos vêm da versão de uso doméstico. A edição pública tem pasta de execução, identificador do app e instalador próprios. Compilei e testei essa edição sem conectá-la à TV. [Como atualizar a v9](docs/instalacao.md#atualizar-da-v9).

## Antes de instalar

- **TV** — TCL 65C6K, Android 14 / API 34, `G15_4K_GB` / `G15`, firmware `V8-0016T01-LF1V048`.
- **Receiver** — Sony STR-KM7000, entrada **TV** e indicador **OPT** aceso durante a reprodução. O nome HDMI `AV AMP` pode aparecer em outros modelos.
- **Controle** — interfaces específicas de infravermelho ou Bluetooth da TCL.
- **Cabos** — saída óptica da TV → TV OPTICAL IN do Sony. HDMI OUT do Sony → entrada HDMI da TV com CEC. As entradas HDMI do receiver estavam vazias.

Outro receiver pode aceitar o volume via CEC e ainda assim usar outra escala, tratar o mudo de forma diferente ou trocar de entrada. Outra TV exige verificar também as teclas e a seleção de saída óptica. Veja [como avaliar outro aparelho](CONTRIBUTING.md) antes de alterar a identificação dos modelos.

## Teste sem TV

Com JDK 21 e Android SDK já instalado, plataforma 36 e build-tools 36.0.0, execute o comando abaixo na raiz do projeto.

```sh
bash build.sh
```

O comando compila a ponte e executa os testes locais, inclusive os do iniciador opcional. Para usar na TV, leia [instalação, permissões e remoção](docs/instalacao.md). Também há uma [versão já compilada da ponte](https://github.com/MrJallas/cec-optical-volume/releases/latest).

## No controle da TCL

| Botão | Resultado esperado |
| --- | --- |
| Toque curto em VOL+ ou VOL− | Um passo. VOL− atua ao soltar. Espere a resposta do Sony. |
| Toque curto em Mudo | Alterna o mudo uma vez. Segurar Mudo pode ativar o TalkBack da TCL. |
| Segurar VOL− por cerca de dois segundos e soltar | Pede a entrada TV se o Sony estiver em SAT. Confira o visor do receiver. |

Enquanto a ponte está ativa, ela pode pausar o ajuste de volume da própria TV. Ao voltar do repouso, dá à TCL até 12 segundos para restaurar a mídia. Nesse intervalo, o aviso da fibra pode aparecer por um instante. A ponte mantém o ajuste de mudo da mídia do Android.

## Outros modelos

[Conte como foi no seu equipamento](https://github.com/MrJallas/cec-optical-volume/issues/new?template=compatibility.yml). Informe os modelos, firmware, ligações e o que observou. Relatos de incompatibilidade também ajudam. Evite publicar registros completos, endereços de rede e telas de pareamento.

Projeto de [MrJallas](https://github.com/MrJallas), desenvolvido com auxílio de IA. [Licença MIT](LICENSE). O iniciador opcional usa [adblib 1.3](https://github.com/tananaev/adblib), com [licença BSD própria](launcher/vendor/LICENSE.adblib).
