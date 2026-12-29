# Publishing checklist

Rules checked in December 2026: [CurseForge moderation policies](https://support.curseforge.com/support/solutions/articles/9000197279),
[Modrinth content rules](https://modrinth.com/legal/rules) and [Modrinth on AI](https://modrinth.com/news/article/ai-policy-and-disclosures/). Read them again before sending.

## The same everywhere

| Field | Value |
|---|---|
| Name | Runo |
| Summary | A grimoire that reshapes the land in survival: draw first, then pay with your own blocks, tools and energy. |
| Icon | `art/logo.png` (400 x 400) |
| License | GPL-3.0-or-later |
| Game, loader, Java | 1.20.1, Forge, 17 |
| Sides | needed on client and server |
| Optional dependencies | Applied Energistics 2, JEI, Curios |
| Source and issues | the GitHub repository |
| Changelog | the version's section of `CHANGELOG.md` |

## CurseForge

- Description: `README.md` from the first paragraph to "Works with", English first, Portuguese after it, links at the end. Add game screenshots (the ones
  `runPlaytest` saves will do).
- The pictures in `README.md` have paths inside the repository. Outside GitHub, put `https://raw.githubusercontent.com/DCaioP/runo/main/` before each, or upload them.
- Main category *World Gen* or *Armor, Tools, and Weapons*; also *Magic* and *Applied Energistics 2* (addons).
- One file per game version, with the version in the file name, never in the project's name.
- Keep the "How it was made" paragraph.

## Modrinth

**Ask their moderators before sending it.** Runo is one person's project, with AI as a tool, and says so. But since August 2026 the rule there looks at how much of the work came out
of AI, not at who directed it: a project whose code or images are mostly AI output may not be listed publicly, and icon and gallery may not be AI-made. What is accepted needs the
disclosure "Contains AI-generated content". Tell them plainly how the code and the art were made and let them decide; until then, an unlisted project at most. Do not send it as
something it is not.

## Before each release

1. `./gradlew build runGameTestServer`, then `./gradlew runPlaytest`, and look at the images.
2. Play it once in a big modpack, with and without shaders (`build/libs/*-playtest.jar` beside the mod does it alone).
3. Raise `mod_version` in `gradle.properties`, write the section in `CHANGELOG.md`, tag `v<version>-<minecraft>`.
4. Upload `build/libs/runo-forge-<minecraft>-<version>.jar`. Not the `-playtest` one.
