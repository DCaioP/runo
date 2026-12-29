# Como participar do Runo

*[Read it in English](CONTRIBUTING.md)*

Você é bem-vindo aqui, e não precisa saber Java. Escreva em **português ou inglês**, no que for mais fácil; nós também fazemos assim.

## Jeitos de ajudar

| Você quer | Vá para |
|---|---|
| perguntar algo, ou mostrar o que construiu | [Discussions](https://github.com/DCaioP/runo/discussions) |
| avisar que algo quebrou | [relato de erro](https://github.com/DCaioP/runo/issues/new?template=bug.yml) |
| sugerir alguma coisa | [ideia](https://github.com/DCaioP/runo/issues/new?template=idea.yml) |
| corrigir uma tradução | [uma frase que soa errada](https://github.com/DCaioP/runo/issues/new?template=translation.yml), ou um pull request (veja [Traduções](#traduções)) |
| programar ou desenhar | um pull request. Se for grande, abra uma ideia antes, para ninguém trabalhar à toa |
| avisar de um jeito de derrubar servidor, duplicar item ou passar por cima de terreno protegido | [em particular](SECURITY.md), por favor |

Não sabe por onde começar? Olhe as issues marcadas como [good first issue](https://github.com/DCaioP/runo/labels/good%20first%20issue).

## O que cabe no Runo

Toda função nova precisa conviver com as quatro leis. Uma ideia que quebra uma delas não é para este mod, por melhor que seja.

1. **A terra não nasce nem some, só muda de lugar.** Os blocos saem do estoque de quem joga e voltam para ele.
2. **Toda forma pede força.** Cada bloco custa energia.
3. **O que tem dono fica.** Baú, máquina, gerador de monstro, rocha-mãe e terreno protegido nunca são tocados.
4. **O que a terra dá, ela dá de novo.** Todo ingrediente tem farm.

Mais três, sobre o código: outros mods são sempre opcionais, não há mixins, e o que é novo se ensina no guia dentro do livro.

## Preparar o computador

Você precisa do **Java 17** e do Git. O resto o primeiro comando baixa, e leva alguns minutos.

```sh
git clone https://github.com/DCaioP/runo.git
cd runo
./gradlew build        # no Windows: .\gradlew build
./gradlew runClient    # abre o jogo com o mod dentro
```

No IntelliJ IDEA, abra a pasta como projeto Gradle; `./gradlew genIntellijRuns` cria os botões de rodar.

## Onde está cada coisa

| Pasta | O que tem |
|---|---|
| `src/main/java/runo/core` | o motor, sem tela: o mapa de blocos, a conta (`Bill`), a obra em fatias (`Job`, `Worker`), o diário do desfazer (`Journal`) e as formas que cada runa faz |
| `src/main/java/runo/book`, `block`, `net` | o livro no servidor, o Monólito e os ninhos de telurita, e as mensagens entre cliente e servidor |
| `src/main/java/runo/client` | tudo que se vê: o grimório (`BookScreen`), o guia (`GuideScreen`, `Lessons`), mãos e ferramentas, sons |
| `src/main/java/runo/compat` | Applied Energistics 2, Curios e JEI, todos opcionais |
| `src/test`, `src/playtest` | testes de unidade; as regras conferidas num servidor de verdade; e o robô que joga |
| `tools`, `art` | os scripts que escrevem texturas, modelos, sons e textos |

O [`docs/ROTEIRO.md`](docs/ROTEIRO.md) diz o que o mod é, e o [`CLAUDE.md`](CLAUDE.md) é o mapa comprido, com o que já custou caro aprender.

### Arquivos escritos por script

Mude o script e rode. O que for mudado à mão no arquivo some na próxima vez que alguém rodar, e a verificação recusa.

| Para mudar | Edite | Depois rode |
|---|---|---|
| textos em inglês e português | `tools/lang.py` | `python3 tools/lang.py` |
| receitas, tags, loot, modelos, a lista de sons | `tools/data.py` | `python3 tools/data.py` |
| texturas | `tools/art.py`, `art/icones.py` | o mesmo arquivo |
| sons e música | `tools/sound.py`, `tools/orchestra.py` | `python3 tools/sound.py <nome>`; a primeira vez baixa 550 MB de gravações |

Eles pedem Python 3 com `numpy` e `Pillow`; os sons pedem também o `ffmpeg`.

### Traduções

Inglês e português moram em `tools/lang.py`. Os outros idiomas são arquivos simples, editados à mão, em
[`src/main/resources/assets/runo/lang`](src/main/resources/assets/runo/lang). Dá para fazer tudo pelo navegador: abra o arquivo, clique no lápis, e o GitHub faz o pull request por você.

- Deixe `%s`, `%%` e os nomes entre chaves, como `{use}`: é o jogo que os preenche.
- Os botões são pequenos. Uma palavra curta que cabe vale mais que uma exata que não cabe.
- Um idioma novo é uma cópia do `en_us.json` com o código do idioma no nome. Ele aparece no livro sozinho.

## Antes do pull request

```sh
./gradlew build                                # compila e roda os testes de unidade
./gradlew runGameTestServer                    # as quatro leis, num servidor de verdade
./gradlew runPlaytest -Pscenario=plain,move    # o robô joga essas cenas; olhe as imagens em run-playtest/playtest
```

Os dois primeiros também rodam no GitHub a cada pull request; se você não consegue rodar, abra mesmo assim e avise.

- **Jogue.** O que se vê ou se ouve precisa de alguém olhando e ouvindo. Uma imagem ou um vídeo curto no pull request poupa muita conversa.
- **Um assunto por pull request.** Dois pequenos entram antes de um grande.
- **Não mexa na formatação** do que você não está mudando; as linhas aqui são compridas de propósito.
- **Commits** seguem o [Conventional Commits](https://www.conventionalcommits.org/pt-br): `fix(mare): ...`, `feat(musgo): ...`. Em português ou inglês.
- Mudou uma mensagem em `net`? Suba o `Net.VERSION`: cliente e servidor precisam trocar juntos.
- Quem joga vai notar? Ponha uma linha no `CHANGELOG.md`, em inglês.

## IA aqui é ferramenta

O Runo foi programado com o auxílio de IA, e o README diz isso. Você pode usar também, ou não; os dois jeitos são bem-vindos. Quem manda o trabalho responde por ele: diga no pull
request que usou IA, e mande só o que você leu, testou no jogo e sabe explicar.

## De quem é o trabalho

O que você manda continua sendo seu, e sai com a licença do projeto, [GPL-3.0-or-later](LICENSE). Mande só o que você fez, ou o que a licença deixa usar. Som gravado precisa
ser CC0. Não copie código nem arte de outros mods sem que a licença deles permita, e diga de onde veio.

Todo mundo aqui segue o [código de conduta](CODE_OF_CONDUCT.md). Isto é feito no tempo livre, então a resposta pode levar alguns dias. Passou uma semana, pode cobrar.
