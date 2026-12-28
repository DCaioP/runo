<img src="art/logo.png" width="160" align="right" alt="">

# Runo

**A grimoire that reshapes the land without cheating survival.** Minecraft 1.20.1, Forge 47.2 or newer.

*[Leia em português](README.pt-BR.md)*

Terraforming tools usually live in creative mode. Runo brings them to survival and makes you pay for them: every block placed comes out of
your stock, every block cut goes back into it, your own pickaxe does the digging, and Forge Energy moves it all.

You draw first, for free. A hologram shows what leaves (red) and what comes in (blue), with the full bill beside it. When you like it, the book
does the work in front of you, block by block.

## What it does

- **The grimoire floats beside you.** Let it go with a left click in the air, or read it in your other hand. While it is open the hotbar becomes
  its pages, and `1` to `9` and the wheel pick one. Your items stay where they were.
- **Your tools live in the book.** Pickaxe, shovel and axe orbit it. It picks the right one for each block, and mining level, Fortune, Silk Touch
  and durability all count.
- **Two drafts at a time,** kept until you want them. Drawing within 128 blocks of a draft continues it.
- **Undo** a stroke, or a whole finished work.
- **It teaches itself, by doing.** The guide inside the book goes step by step, from the first crystal to the first hill. Each step is a small scene
  that stands up from the page and waits for you: break the crystals, wake the book, draw on the land, give the order. The book writes itself in
  runes, turns its pages with magic, and knows your own keys and the recipes of your world.
- **Help is where the question is.** A question mark beside each title of the book and of the Monolith opens the guide at the very paragraph, and a button leads back.
- **It speaks ten languages,** and you may pick one in the book without changing the language of the game.
- **Everybody sees the work.** The page in use is a tool in your hand, in first and third person, and whoever is around sees you use it.
- **Everything can be farmed,** starting with telurite, the crystal behind it all.

| Page | What it does |
|---|---|
| Plumb | lights contour lines on the ground and reads heights |
| Stake | marks an area, face by face |
| Rune of the Plain | levels |
| Rune of the Wind | smooths |
| Rune of the Slope | makes a ramp between two points |
| Rune of the Sprout / of the Well | pulls ground and walls out, or pushes them in |
| Rune of the Moss | repaints a surface with a mix of blocks |
| Rune of the River | carves a riverbed, with or without water |
| Rune of the Mountain | raises a mountain with ridges |
| Memory Plate | copies, turns, mirrors and pastes a building, or moves it to another place |
| Link | connects the book to an Applied Energistics 2 network, or to a chest |

For the big jobs there is the **Monolith**: hand it a draft and it works alone, from its own power and the chests or network next to it.

## Getting started

1. Craft a book and an amethyst shard into the **Apprentice's Grimoire**, and use it. It is the guide: choose a language and follow the first list.
2. Break fully grown amethyst clusters until one drops a **telurite shard**. The first one wakes your book up, and it becomes the **grimoire**, with
   the guide still in it.
3. Put pages and tools in the book, charge it (any Forge Energy charger, or a shard), and draw.

Default keys, all of them configurable: `G` opens and closes the book, hold `G` for its screen, `X` does the work, `Z` undoes, `R` changes the
mode, `C` erases the draft.

## The four laws

1. **Earth is neither made nor lost, it only moves.** Without the material, the work stops.
2. **Every shape asks for strength.** Each block costs energy.
3. **What has an owner stays.** Chests, machines, spawners, bedrock and protected land are never touched.
4. **What the land gives, it gives again.** Every ingredient has a farm.

## Works with

All optional: **Applied Energistics 2** (stock, and autocrafting of what is missing), **AE Infinity Booster** cards, **Applied Flux** (energy from the
network), **JEI**, **Curios**. Buildings are saved as ordinary `.nbt` structures in the `schematics` folder, the one Create uses. Land claims are
respected through Forge's own break and place events.

The mod has to be installed on both the server and the client. Prices, sizes and speeds are in the server config; the amount of effects, how much the hands move, the sounds
and a steady light option (no flashing) are in the client config.

## Languages

English, Brazilian Portuguese, German, Spanish, French, Polish, Russian, Japanese, Simplified Chinese and Korean. The first two were written with
care and are the reference; the others are translations, and corrections from people who speak them are very welcome
(`src/main/resources/assets/runo/lang`). A resource pack that adds another `lang/<code>.json` to Runo makes it show up in the book.

## Building

```sh
./gradlew build               # the jar ends up in build/libs
./gradlew runGameTestServer   # the four laws, checked in a real server
./gradlew runPlaytest         # a robot plays the mod with key and mouse input, and saves screenshots
```

Java 17 is needed. `runPlaytest -Pscenario=plain,move` plays only those scenes; the images go to `run-playtest/playtest`.
Textures, models and texts are written by the scripts in `tools/`.

## How it was made

The code, the texts and the art of this mod were made with AI (Claude, by Anthropic), from the ideas, the choices and the direction of a human
player. It is said here so that nobody has to guess.

Runo contains no code from other mods, but it learned from what they do: WorldEdit, FastAsyncWorldEdit, VoxelSniper, Litematica, Building
Gadgets 2 and Create. Thank you.

## License

[GPL-3.0-or-later](LICENSE). Use it, change it, put it in any modpack. If you distribute a changed version, share its source under the same license.
