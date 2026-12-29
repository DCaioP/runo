# Taking part in Runo

*[Leia em português](CONTRIBUTING.pt-BR.md)*

You are welcome here, and you do not have to know Java. Write in **English or Portuguese**, whichever comes easier; so do we.

## Ways to help

| You want to | Go to |
|---|---|
| ask something, or show what you built | [Discussions](https://github.com/DCaioP/runo/discussions) |
| tell us that something broke | [a bug report](https://github.com/DCaioP/runo/issues/new?template=bug.yml) |
| suggest something | [an idea](https://github.com/DCaioP/runo/issues/new?template=idea.yml) |
| correct a translation | [a line that sounds wrong](https://github.com/DCaioP/runo/issues/new?template=translation.yml), or a pull request (see [Translations](#translations)) |
| write code, or draw | a pull request. For anything large, open an idea first, so that nobody works for nothing |
| report a way to crash a server, duplicate items or get past a land claim | [in private](SECURITY.md), please |

Not sure where to begin? Look at the issues marked [good first issue](https://github.com/DCaioP/runo/labels/good%20first%20issue).

## What fits in Runo

Every feature has to live with the four laws. An idea that breaks one of them is not for this mod, however good it is.

1. **Earth is neither made nor lost, it only moves.** Blocks come from the player's stock and go back to it.
2. **Every shape asks for strength.** Each block costs energy.
3. **What has an owner stays.** Chests, machines, spawners, bedrock and protected land are never touched.
4. **What the land gives, it gives again.** Every ingredient has a farm.

Three more, about the code: other mods are always optional, there are no mixins, and whatever is new is taught in the guide inside the book.

## Setting up

You need **Java 17** and Git. The rest is downloaded by the first command, which takes some minutes.

```sh
git clone https://github.com/DCaioP/runo.git
cd runo
./gradlew build        # on Windows: .\gradlew build
./gradlew runClient    # opens the game with the mod in it
```

In IntelliJ IDEA, open the folder as a Gradle project; `./gradlew genIntellijRuns` makes the run buttons.

## Finding your way

| Folder | What is there |
|---|---|
| `src/main/java/runo/core` | the engine, with no screen: the block map, the bill (`Bill`), the work done in slices (`Job`, `Worker`), the undo diary (`Journal`), and the shapes each rune makes |
| `src/main/java/runo/book`, `block`, `net` | the book on the server, the Monolith and the telurite nests, and the messages between client and server |
| `src/main/java/runo/client` | everything that is seen: the grimoire (`BookScreen`), the guide (`GuideScreen`, `Lessons`), hands and tools, sounds |
| `src/main/java/runo/compat` | Applied Energistics 2, Curios and JEI, all optional |
| `src/test`, `src/playtest` | unit tests; the rules checked in a real server; and the robot that plays |
| `tools`, `art` | the scripts that write textures, models, sounds and texts |

[`docs/ROTEIRO.md`](docs/ROTEIRO.md) says what the mod is, and [`CLAUDE.md`](CLAUDE.md) is the long map, with what was learned the hard way. Both are in Portuguese; ask if you get stuck on something in them.

### Files that a script writes

Change the script and run it. A change made by hand in the file is lost the next time somebody runs it, and the checks refuse it.

| To change | Edit | Then run |
|---|---|---|
| texts in English and Portuguese | `tools/lang.py` | `python3 tools/lang.py` |
| recipes, tags, loot, models, the list of sounds | `tools/data.py` | `python3 tools/data.py` |
| textures | `tools/art.py`, `art/icones.py` | the same file |
| sounds and music | `tools/sound.py`, `tools/orchestra.py` | `python3 tools/sound.py <name>`; the first run downloads 550 MB of recordings |

They need Python 3 with `numpy` and `Pillow`; the sounds need `ffmpeg` too.

### Translations

English and Portuguese live in `tools/lang.py`. The other languages are plain files, edited by hand, in
[`src/main/resources/assets/runo/lang`](src/main/resources/assets/runo/lang). You can do it all in the browser: open the file, press the pencil, and GitHub makes the pull request for you.

- Keep `%s`, `%%` and names in braces such as `{use}`: the game fills them in.
- Buttons are small. A short word that fits beats an exact one that does not.
- A new language is a copy of `en_us.json` with the code of the language as its name. It shows up in the book by itself.

## Before a pull request

```sh
./gradlew build                                # compiles, and runs the unit tests
./gradlew runGameTestServer                    # the four laws, in a real server
./gradlew runPlaytest -Pscenario=plain,move    # the robot plays those scenes; look at the pictures in run-playtest/playtest
```

The first two also run on GitHub for every pull request, so if you cannot run them, open it anyway and say so.

- **Play it.** What is seen or heard needs somebody to look and listen. A screenshot or a short video in the pull request saves a lot of talk.
- **One subject for each pull request.** Two small ones go in sooner than a large one.
- **Leave the formatting alone** where you are not changing anything; the lines here are long on purpose.
- **Commits** follow [Conventional Commits](https://www.conventionalcommits.org): `fix(tide): ...`, `feat(moss): ...`. English or Portuguese.
- Changed a message in `net`? Raise `Net.VERSION`: client and server have to change together.
- Something players will notice? Add a line to `CHANGELOG.md`.

## AI is a tool here

Runo was programmed with the help of AI, and the README says so. You may use it too, or not; both are welcome. Whoever sends the work answers for it: say in the pull request that
you used AI, and send only what you have read, tried in the game and can answer questions about.

## Whose work it is

What you send is yours, and goes out under the license of the project, [GPL-3.0-or-later](LICENSE). Send only what you made, or what its license lets us use. Recorded sounds have
to be CC0. Do not copy code or art from other mods unless their license allows it, and say where it came from.

Everybody here follows the [code of conduct](CODE_OF_CONDUCT.md). This is done in spare time, so an answer may take some days. If a week goes by, a reminder is welcome.
