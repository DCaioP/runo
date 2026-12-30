# Runo

Mod de Minecraft (Forge 1.20.1, Java 17): um grimório que remodela o terreno no survival. Desenha-se primeiro, vê-se a conta, e só então se paga com blocos,
ferramentas e energia de verdade. Projeto público, GPL-3.0-or-later: **nada pessoal em arquivo ou commit** (nome de máquina, servidor, caminho de casa, e-mail).

## Onde está cada coisa
- `docs/ROTEIRO.md`: história, as quatro leis, preços, jornada. É a referência do que o mod *é*; mudou uma regra, mude lá.
- `docs/PUBLISHING.md`: lojas e lista de antes de cada versão. O Runo é o projeto de uma pessoa, que pensou a engenharia e responde por tudo, programado com o auxílio de IA: dizer sempre assim, sem esconder a IA. Para o Modrinth, perguntar à moderação antes.
- `src/main/java/runo/`
  - `core/`: o motor, sem tela: mapa de blocos, conta (`Bill`), obra em fatias (`Job`, `Worker`), diário do desfazer (`Journal`). `View` é a terra como vai ficar: mundo, obras da fila (`Layers`) e rascunho. `Mold` é o molde da trilha, `Cast` o assenta numa linha com curvas, `Joints` liga cercas e muros antes de existirem, e `Paving` diz onde vai cada peça escolhida para uma trilha ou ponte (inteira, laje, escada). `Gratis` diz quais blocos de uma obra foram de graça (criativo), para desfazer noutro modo não criar nem perder item.
    `Family` acha a família de um bloco (escada, laje, cerca) e o que troca por quê. `Strand` é uma linha já desenhada cujos pontos ainda se pegam, `Line` o jeito dela (canto, tracejado, laço, altura) e `Dress` no que os blocos dela viraram;
    `Leave` tira um bloco do desenho (ou o traz de volta), `Left` guarda o que ficou de fora e onde, e `Props` diz o que cada bloco segura: quem fica sem apoio sai junto.
    `Husk` tira o miolo do que se ergue oco: no desenho, um lugar vazio é `BlockMap.HOLLOW` (não se põe nada ali, mas vale como cheio para quem desenha por cima); contar blocos é `built()`, e não `size()`.
    `Mask` é onde o Musgo pinta e `Pairs` o que vira o quê; `Soil` diz se um bloco é do terreno ou de uma construção, pelo jeito como ele está, e `Coat` junta os três em cada traço.
    `Lake` é a água apontada e onde ela acaba (margem, estreito, linha, pedaço redondo), `Cut` a parede mais barata entre dois lados e `Tide` o nível a que ela vai (`Basin` guarda a busca e a faz em fatias);
    `Loft` estica a superfície entre duas linhas, e `Blend` passa de um bloco a outro aos poucos.
    `Rack` são os 5 espaços do livro e do Monólito (ferramenta, pilha de ampulhetas ou, só no livro, um `Gift`): escolhe a ferramenta por bloco e diz quanto ela corta.
  - `book/`: o livro no servidor. O conteúdo é guardado por jogador; o item só aponta para ele, então não há como duplicar. `Wings` é o voo da Pluma, só emprestado; `FarHand` é a mão que chega longe (Luneta de Telurita): só coloca e só tira o que colocou; `Wield` põe uma ferramenta do livro na mão para quebrar bloco (`H`), só dentro da chamada, para não haver como duplicar.
    `Works` é a fila de obras (do livro e do Monólito), e `Purse` a previsão do que cada uma vai gastar. `Relatives` guarda as famílias de blocos no servidor.
  - `block/`: Monólito, ninho e brotos de telurita, e o ninho que nasce em geodo (`NestFeature`). `net/`: mensagens. `compat/`: AE2, Curios e JEI, todos opcionais.
  - `client/`: tudo que se vê. `BookScreen` (grimório), `GuideScreen` (livro do aprendiz), `MonolithScreen`, `MoldScreen` (onde se pinta o molde), com a escolha dele em `Molds`, que serve também à fileira de miniaturas na folha do `N` (`Shelf`); `Choosing` é a lista de blocos do desenho (`N`), com a faixa da família em `Kin` e o "Deixar de fora" em `Without` (`Fading` é a luz em que os blocos se vão); `Pairing`, a folha do "este vira este", com o Musgo na mão; `Masks`, onde ele pinta e o contorno do que fica; `Deed`, o que o botão esquerdo está para fazer, dito antes; `Lines`, a linha que está na mão e os pontos que se pegam; `Shore`, a Maré na mão (o lago aceso, a linha que o fecha, o que a tela diz); e `Agenda`, a folha da fila, com as tiras de papel ao lado dela (`Slips`) que dizem do que se está trocando os blocos; `Reading` escreve as folhas, `Pen` as letras em
    runa, `Paper` a virada; `Lesson`/`Lessons`/`Arts`/`Field`/`Plot` são as aulas (`Arts`, as do que vai no livro, da fila, dos blocos e dos moldes; `Crafts`, as das linhas, do gradiente e da superfície); `Seal` é o "?" que leva ao guia; `Arm`, `Kit`, `Tools`, `Seen`, `Wielded` são mão e ferramentas; `Veil` é o quadro à parte onde toda prévia é desenhada antes de ir para a tela (abre o buraco do corte e atravessa a água); `Pace` é o ritmo e a conta dele, nas duas telas; `Finale` é a luz
    que percorre a obra quando ela acaba; `Chime` escolhe a voz e a nota de cada som, e `Music` sorteia e toca a música da obra (cinco, que se revezam); `Plumes` é o que se vê do voo (asas e penas), `Updraft`, a luz que gira em volta (degrau, fitas, runas, rastro), `Poise`, como o corpo se move, e `Spyglass`, o que a Luneta mostra (mira, prévia, fio de luz); `Hints` diz ao lado da vista o que cada botão faz agora (uma linha por ação) e acende a que está sendo feita, e `Cue` é o gesto desenhado, que serve também à mira, à conta e ao guia; `Cavity` é a luz que corre por dentro do que vai ficar oco, e `Section`, o morro cortado ao meio que anda numa folha do guia.
- `src/playtest/`: o robô que joga de verdade. `src/test/`: JUnit. As regras em servidor ficam nos GameTests.
- `src/generated/`, texturas, sons, idiomas e modelos são **escritos por script**: `tools/lang.py`, `tools/data.py`, `tools/art.py`, `tools/logo.py`,
  `art/icones.py`. Altere o script e rode, não o arquivo gerado. As imagens animadas do README (`art/readme/`) saem de `tools/play/play.sh studio`
  (`FILMS=plumb,stake` filma só essas) e depois `tools/readme.py`. Os sons
  nascem de `tools/sound.py` (as partituras; `python3 tools/sound.py finish` refaz um) e `tools/orchestra.py` (os instrumentos: gravações CC0, baixadas uma vez, 550 MB que viram 1,5 GB, para
  `~/.cache/runo-sound`), e `tools/data.py` monta a lista. Só entra gravação CC0. Os 8 idiomas além de inglês e português são JSON à mão; `lang.py` acusa chave que faltar.

## Comandos
```sh
./gradlew --offline build                     # compila, JUnit, jar em build/libs
tools/play/rules.sh                           # GameTests: as quatro leis num servidor
tools/play/rules.sh -Ptests=runo_mold         # só os do molde, numa pasta à parte (dá para rodar junto com o -Ptests=runo); os da fila são runo_queue
tools/play/rules.sh -Ptests=runo_wield        # só os da ferramenta do livro na mão; os do criativo são runo_creative
tools/play/rules.sh -Ptests=runo_lines        # só os das linhas com pontos; gradiente é runo_gradient, superfície runo_loft, família de blocos runo_family, deixar de fora runo_leave, onde o Musgo pinta runo_mask, a Maré runo_tide
tools/play/rules.sh -Ptests=runo_hollow       # só os do que é oco por dentro; o log diz, em [hollow], quanto cada um poupa
tools/play/rules.sh -Ptests=runo_pace         # só os do ritmo; o log diz, em [pace], quantos ms por tique uma obra rápida custa
tools/play/play.sh help                       # o robô joga a cena; imagens em run-playtest/playtest
tools/play/play.sh lessons_a words,wake,lean  # dois jogos ao mesmo tempo
tools/play/together.sh                        # servidor dedicado e dois jogadores
HEAR=som.wav tools/play/play.sh sounds        # o mesmo, gravando o que sairia na caixa de som
tools/play/sheet.sh saida.png 1100x740+250+80 3 run-playtest/playtest/help-*.png
```
Cenas: a lista está em `Playtest.scenes()`. A `tide_ocean` também roda sozinha, num mundo normal, e mede em ms a Maré no meio do oceano. A `show` não testa quase nada: põe cada página a trabalhar para quem filma a tela (`SHOW=river,tide` só essas), e o log diz onde cortar. `./gradlew playtestJar reobfPlaytestJar` faz o robô para um pacote de verdade (`-Druno.playtest=cena`).

## Como se trabalha aqui
- **Testar jogando**, e olhar as imagens. Toda função nova ganha uma cena do robô que a usa com tecla e mouse; depois, com shader e com a tela inclinada.
- Tela: conferir nos 10 idiomas (a cena `words` mede o que é apertado) e em `guiScale` 4. Na janela de 1600x900 do robô o jogo só chega a 3, por mais que se peça 4: usar
  `WINDOW=1920x1080 tools/play/play.sh cena`, que é o menor caso comum (480x270 pontos). O `DISPLAY_TEST` tem de ser uma tela nova, desse tamanho.
- Botão ou tecla que passa a fazer outra coisa: mudar a linha dela em `Hints` (o gesto é código, a ação é `runo.do.*`, curta: até 104 pontos em todos os idiomas). As cenas `keys` e `keys_words` (esta em 1920x1080) conferem.
- Prévia nova: `Mesh.draw` só desenha entre `Veil.begin` e `Veil.end`. Fora do `WorldView`, não aparece nada.
- Idioma: o livro tem o seu próprio, sem mudar o do jogo. Todo texto passa por `Component.translatable("runo....")` e por `Words`.
- Ensinar fazendo: aula curta, animada, com ajuda pontual (`Seal`) e um jeito óbvio de voltar. Nada de manual seco.
- Commits: Conventional Commits, corpo em português, um por tipo de mudança. Push só com o ok da pessoa.
- Sem mixins, de propósito; há um access transformer. Compatibilidade opcional nunca vira dependência.
- Protocolo de rede: `Net.VERSION`. Mudou mensagem, suba o número: cliente e servidor precisam trocar juntos. Mudança só em `client/` não pede servidor novo.
- Uma versão do jogo por arquivo; só a 1.20.1 existe. As próximas são para cima.

## O que já custou caro
- `new BufferBuilder` por quadro nunca devolve a memória (vazou 60 MB/s). Guardar e reusar. A cena `leak` mede; cena curta não pega.
- Com shader (Oculus), brilho desenhado na hora da mão some: passa por `Late`. O Embeddium pinta pixel transparente: brilho somado respeita o alfa.
- Compilar com um jogo de teste aberto derruba o jogo (as classes somem). `play.sh` compila antes e trava.
- O jogo é filho do Gradle que fica de fundo: parar só o Gradle deixa o jogo vivo, e ele estraga o teste seguinte na mesma pasta. Por isso todo jogo de teste abre por `timed` (`tools/play/lib.sh`), que no fim do
  tempo (`T`) anota onde ele parou (`build/play/<pasta>.stuck`) e o fecha à força. Travar costuma ser o robô esperando por si mesmo: dentro do servidor `server(...)`, e dentro do jogo `game(...)`, não esperam de novo.
- Geração de mundo: a cena `wild` roda sozinha, num mundo normal, e conta os ninhos em geodo. Mudança ali só vale para terreno novo.
- Tela inclinada por pacote (Spatial GUI) muda onde o ponteiro está: no robô, mirar com `Hands.aim`, não com a conta.
- Voo: `mayfly` é de todos os mods. O `Wings` devolve o emprestado no começo do tique e olha no fim quem mais o deu; mexer nele fora disso cobra de quem voa por outro meio, ou tira o voo dele.
- `onGround()` de um jogador, dentro do tique do servidor, mente: o servidor simula a queda dele por conta própria e diz que pousou até 4 blocos antes. Procurar o chão embaixo da caixa (`Wings.before`). E a vida
  volta depressa demais para o robô ver: dano se confere pelo evento, não pelos corações.
- Tecla que muda de sentido muda de nome (`key.runo.pages` virou `key.runo.screen`, que virou `key.runo.leaves`): o `options.txt` de quem já jogou guarda a antiga e venceria o novo padrão.
- O mesmo vale para opção do `runo-server.toml`: o arquivo antigo vence o novo padrão. `hourglassBonus` (50) virou `hourglassSpeed` (25), que virou `hourglassHaste` (70); `blocksPerSecond` virou `cutsPerSecond` e `placesPerSecond`.
- No robô, "a obra acabou" também é verdade quando ela desiste por falta de bloco: conferir que não sobrou rascunho (`drawn() == 0`).
- O servidor de GameTests que nem abre termina em `BUILD SUCCESSFUL`: `rules.sh` só aprova com "All N required tests passed". O mod de teste (`PlaytestMod`) carrega ali, então não pode tocar em classe de `client/`.
- Num servidor de GameTests ninguém dá os tiques do livro: chamar `Grimoire.tick(b.player)`. E `tickCount` anda sozinho, então não serve de relógio no teste.
- `ItemStackHandler.deserializeNBT` usa o tamanho que foi salvo, e `setSize` apaga tudo: para aumentar um inventário, trocar o `Size` do NBT antes de ler.
- Agachar voando faz descer: no robô, depois de mexer no pincel com a tecla de agachar, chamar `hover` de novo.
- Cena de som muda no segundo jogo: conferir `sounds` em `run-playtest2/config/runo-client.toml`, que uma cena interrompida pode ter deixado desligado.
- Tempo medido entre dois avisos do jogo erra 1 tique para cada lado com a máquina cheia: repetir até duas medidas baterem (`WieldScene.steady`), em vez de afrouxar o limite.
- Caminho, conta e ritmo são calculados dos dois lados, no jogo e no servidor: mudou um deles, os dois trocam de jar juntos, mesmo sem mensagem nova.
- Criativo: as runas da barra são emprestadas, só na tela e no servidor enquanto dura o modo. Quem ler as páginas do livro pergunta a ele, e não ao inventário guardado; e tudo que cobra pergunta antes se é de graça.
- Teclas: há quem troque agachar e correr. Nunca supor Shift; perguntar ao mapeamento.
- O Fresh Animations reescreve o braço em 3ª pessoa; `Seen.arm` é o ponto que outros mods consultam por reflexão. Não renomear sem avisar em `CHANGELOG`.
- Som: tom de ré; o que toca por cima da música fica em cinco notas (ré, mi, sol, lá, dó), que cabem em todos os acordes dela; o nome RUNO é lá-ré-mi-lá. Som posto no mundo tem de ter um canal só,
  e o jogo só o leva a 16 blocos se `attenuation_distance` não disser outra coisa. Som novo só do cliente não se registra: servidor antigo continua servindo.
  Som que se repete tem várias gravações, numeradas (`grimoire.draw_plain.3`), e quem escolhe é `Chime.another`, nunca uma das duas últimas.
  Todo som do mod passa por `Chime.heard` (que voz tem) e depois `Chime.soft` (quanto se ouve): o volume do livro e o cansaço do que se repete estão em `Loud`. Som em laço cuida de si no `getVolume`.
- Música da obra: cada uma são três camadas (`ground`, `pulse`, `glory`) com o mesmo número exato de amostras, e um toque de ordem próprio (`work.start_*`) que cai no primeiro compasso, 1,2 s depois do X.
  A volta e o passo de cada uma estão em `Music.Song` e têm de bater com `tools/sound.py` (a cena `sounds` confere). Nada nela pode ficar meio tom abaixo das cinco notas: `fits` acusa ao gerar.
  A maioria das obras acaba antes de 10 s: o que a distingue tem de estar no primeiro compasso do chão. Uma música lida ocupa uns 12 MB, e o jogo guardaria todas para sempre: `Music` lê só a próxima e solta a que saiu.
  A cena `music` joga várias obras e uma longa; `concert` toca as cinco para gravar (`HEAR`).
- A prévia certa não prova o traço certo: a Maré mostrava a água alta e, ao soltar, desenhava a de baixo. No teste, comparar o que foi desenhado com o que se via, e não com "mais de 300".
- "O livro está ocupado" não é uma pergunta só: `Works.byBook` é a obra que está andando (ou a próxima), `queue` são todas, `busy` é se alguma anda agora. Uma que espera bloco não ocupa o livro.
- Quem desenha ou mostra terra usa `View` com as camadas (`Grimoire.ahead`, `ClientBook.view`), nunca `level.getBlockState` direto: senão o traço ignora o que a fila ainda vai fazer.
- O jogo não vê `X` sem nada quando Shift está segurado, e o robô, sem o `Keyboard`, não tem teclado de verdade: `X` e `Shift + X` se decidem em `Keys.pressed`, pelo que veio com a tecla.
- O mesmo vale para toda tecla do livro: com Ctrl, Shift ou Alt segurado, o jogo cala a tecla que não os pede. Por isso todas nascem de `Keys.reading` (`Own`), nunca de `new KeyMapping`. Ele pergunta à janela, e só um
  teclado de verdade mostra isso: a cena `chord` aperta teclas pelo `xdotool` (`Keyboard`), porque as do robô entram por outro caminho e passavam.
- Mundo plano esconde defeito de água: alga alta, capim, ilha e caverna só existem num mundo normal. Quem mexe na Maré ou no diário roda a `tide_ocean`. E com o livro devagar a água posta escorre antes da vez do vizinho:
  o diário olha todos os lugares antes (`Job.remember`), e uma porta ou planta de dois andares conta como uma coisa só (`Job.twin`).
- Medir o quadro mais longo no robô com foto no meio mede a foto (uns 500 ms).
- Uma linha pega de novo é desenhada outra vez, e não movida: tudo que mudou nela depois (bloco trocado, pedaço apagado) tem de estar no `Strand`, ou volta ao que era. O servidor e a prévia usam o mesmo `Dress`.
- O tipo do bloco não diz se ele é do terreno: pedregulho, arenito e neve são parede de vila, e no deserto a rua é do bloco da parede. `Soil` olha o jeito como ele está, e o `runo_mask` o prova em todas as casas do jogo, uma por uma
  (o log diz, em `[mask]`, o que ficou de cada lado). Mexeu nele, rode esse grupo.
- Um botão que faz duas coisas conforme um bloco a mais ou a menos para o lado faz a errada: o esquerdo apagava em cima da tinta e escolhia ao lado, e a escada do telhado entrava na mistura. Dizer antes o que ele vai fazer (`Deed`).
- No robô a grama se espalha sozinha: o `Playtest` só desliga regras de sim ou não, e `RULE_RANDOMTICKING` é um número. Cena que compara terra antes e depois a põe em 0 ela mesma.
- O índice do guia está cheio: 32 linhas, 16 por folha. Capítulo novo pede tirar ou juntar um.
- As folhas do guia mudam de lugar conforme o idioma e as aulas: achar trecho pelo nome do texto (`Reading.find`), nunca pelo número da folha.
- Lugar deixado de fora sai do mapa do desenho (`map.remove`), e não vira ar: ar no desenho é cortar. E areia ou cascalho sem nada embaixo não se põe: cairia como bloco solto, já pago. O `Job` a deixa para o fim e avisa.
- Grupo novo de GameTests precisa entrar em `build.gradle` em dois lugares (a lista de nomes e a cópia do terreno `bench`), senão o servidor nem abre.
