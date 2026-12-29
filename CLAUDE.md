# Runo

Mod de Minecraft (Forge 1.20.1, Java 17): um grimório que remodela o terreno no survival. Desenha-se primeiro, vê-se a conta, e só então se paga com blocos,
ferramentas e energia de verdade. Projeto público, GPL-3.0-or-later: **nada pessoal em arquivo ou commit** (nome de máquina, servidor, caminho de casa, e-mail).

## Onde está cada coisa
- `docs/ROTEIRO.md`: história, as quatro leis, preços, jornada. É a referência do que o mod *é*; mudou uma regra, mude lá.
- `docs/PUBLISHING.md`: lojas e lista de antes de cada versão. O Runo é o projeto de uma pessoa, que pensou a engenharia e responde por tudo, programado com o auxílio de IA: dizer sempre assim, sem esconder a IA. Para o Modrinth, perguntar à moderação antes.
- `src/main/java/runo/`
  - `core/`: o motor, sem tela: mapa de blocos, conta (`Bill`), obra em fatias (`Job`, `Worker`), diário do desfazer (`Journal`). `View` é a terra como vai ficar: mundo, obras da fila (`Layers`) e rascunho. `Mold` é o molde da trilha, `Cast` o assenta numa linha com curvas, `Joints` liga cercas e muros antes de existirem.
  - `book/`: o livro no servidor. O conteúdo é guardado por jogador; o item só aponta para ele, então não há como duplicar. `Works` é a fila de obras (do livro e do Monólito), e `Purse` a
    previsão do que cada uma vai gastar.
  - `block/`: Monólito, ninho e brotos de telurita, e o ninho que nasce em geodo (`NestFeature`). `net/`: mensagens. `compat/`: AE2, Curios e JEI, todos opcionais.
  - `client/`: tudo que se vê. `BookScreen` (grimório), `GuideScreen` (livro do aprendiz), `MonolithScreen`, `MoldScreen` (onde se pinta o molde); `Choosing` é a lista de blocos do desenho (`N`); `Reading` escreve as folhas, `Pen` as letras em
    runa, `Paper` a virada; `Lesson`/`Lessons`/`Field`/`Plot` são as aulas; `Seal` é o "?" que leva ao guia; `Arm`, `Kit`, `Tools`, `Seen` são mão e ferramentas; `Finale` é a luz
    que percorre a obra quando ela acaba; `Agenda` é a folha da fila; `Chime` escolhe a voz e a nota de cada som, e `Music` toca a música da obra.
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
tools/play/play.sh help                       # o robô joga a cena; imagens em run-playtest/playtest
tools/play/play.sh lessons_a words,wake,lean  # dois jogos ao mesmo tempo
tools/play/together.sh                        # servidor dedicado e dois jogadores
HEAR=som.wav tools/play/play.sh sounds        # o mesmo, gravando o que sairia na caixa de som
tools/play/sheet.sh saida.png 1100x740+250+80 3 run-playtest/playtest/help-*.png
```
Cenas: a lista está em `Playtest.scenes()`. A `show` não testa quase nada: põe cada página a trabalhar para quem filma a tela (`SHOW=river,tide` só essas), e o log diz onde cortar. `./gradlew playtestJar reobfPlaytestJar` faz o robô para um pacote de verdade (`-Druno.playtest=cena`).

## Como se trabalha aqui
- **Testar jogando**, e olhar as imagens. Toda função nova ganha uma cena do robô que a usa com tecla e mouse; depois, com shader e com a tela inclinada.
- Tela: conferir nos 10 idiomas (a cena `words` mede o que é apertado) e em `guiScale` 4. Na janela de 1600x900 do robô o jogo só chega a 3, por mais que se peça 4: usar
  `WINDOW=1920x1080 tools/play/play.sh cena`, que é o menor caso comum (480x270 pontos). O `DISPLAY_TEST` tem de ser uma tela nova, desse tamanho.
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
- Tecla que muda de sentido muda de nome (`key.runo.pages` virou `key.runo.screen`, que virou `key.runo.leaves`): o `options.txt` de quem já jogou guarda a antiga e venceria o novo padrão.
- Num servidor de GameTests ninguém dá os tiques do livro: chamar `Grimoire.tick(b.player)`. E `tickCount` anda sozinho, então não serve de relógio no teste.
- `ItemStackHandler.deserializeNBT` usa o tamanho que foi salvo, e `setSize` apaga tudo: para aumentar um inventário, trocar o `Size` do NBT antes de ler.
- Agachar voando faz descer: no robô, depois de mexer no pincel com a tecla de agachar, chamar `hover` de novo.
- Cena de som muda no segundo jogo: conferir `sounds` em `run-playtest2/config/runo-client.toml`, que uma cena interrompida pode ter deixado desligado.
- Teclas: há quem troque agachar e correr. Nunca supor Shift; perguntar ao mapeamento.
- O Fresh Animations reescreve o braço em 3ª pessoa; `Seen.arm` é o ponto que outros mods consultam por reflexão. Não renomear sem avisar em `CHANGELOG`.
- Som: tom de ré; o que toca por cima da música fica em cinco notas (ré, mi, sol, lá, dó), que cabem em todos os acordes dela; o nome RUNO é lá-ré-mi-lá. Som posto no mundo tem de ter um canal só,
  e o jogo só o leva a 16 blocos se `attenuation_distance` não disser outra coisa. Som novo só do cliente não se registra: servidor antigo continua servindo.
  Som que se repete tem várias gravações, numeradas (`grimoire.draw_plain.3`), e quem escolhe é `Chime.another`, nunca uma das duas últimas.
- A prévia certa não prova o traço certo: a Maré mostrava a água alta e, ao soltar, desenhava a de baixo. No teste, comparar o que foi desenhado com o que se via, e não com "mais de 300".
- "O livro está ocupado" não é uma pergunta só: `Works.byBook` é a obra que está andando (ou a próxima), `queue` são todas, `busy` é se alguma anda agora. Uma que espera bloco não ocupa o livro.
- Quem desenha ou mostra terra usa `View` com as camadas (`Grimoire.ahead`, `ClientBook.view`), nunca `level.getBlockState` direto: senão o traço ignora o que a fila ainda vai fazer.
- O jogo não vê `X` sem nada quando Shift está segurado, e o robô não tem teclado de verdade: `X` e `Shift + X` se decidem em `Keys.pressed`, pelo que veio com a tecla.
- As folhas do guia mudam de lugar conforme o idioma e as aulas: achar trecho pelo nome do texto (`Reading.find`), nunca pelo número da folha.
