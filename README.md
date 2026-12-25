# Deadlock in Minecraft

Unofficial fan-made gameplay adaptation. Minecraft Java Edition is the engine, not the target gameplay. New code and independently authored Minecraft-style visual assets; no original game binaries, extracted assets, recordings, proprietary music, or leaked material. Valve and Deadlock are not affiliated with this project.

## Alpha 0.1.0

- [GitHub release v0.1.0-alpha.1](https://github.com/bbvbbvvgg/Deadlock/releases/tag/v0.1.0-alpha.1)
- [Verified mod JAR](releases/v0.1.0-alpha.1/deadlockmc-0.1.0-alpha.1.jar)
- [Playtest evidence and screenshots](releases/v0.1.0-alpha.1/deadlock-alpha-qa.zip)
- [Installation, controls and test report (RU)](releases/v0.1.0-alpha.1/README.md)
- [Release notes](releases/v0.1.0-alpha.1/RELEASE_NOTES.md) · [SHA-256 checksums](releases/v0.1.0-alpha.1/SHA256SUMS)

### Quick start

Minecraft Java 1.20.1, Fabric Loader 0.16.10, Fabric API 0.92.2+1.20.1, Java 17 or 21. Put the mod JAR and Fabric API in `mods`. Use a new disposable world. Press **F6** to choose a hero and team, or run `/deadlock play abrams`. Leave safely with `/deadlock leave`.

### Current scope

Playable 6v6 with bots, an independent three-lane city, seven implemented hero kits, a 156-item catalog (41/44 active handlers), a shop, shooting/melee/parry, traversal and ziplines, siege objectives and Rejuvenator. The 44-hero stat catalog is not 44 playable kits. Visuals, balance, item passives and AI remain alpha. A natural complete match to patron victory and 12-human network play are not yet verified.

### Develop

`./gradlew test build` (Windows: `gradlew.bat test build`). The remapped non-sources JAR is under `build/libs`. `./gradlew runClient` launches a dev client. See [platform](docs/platform.md), [combat](docs/combat.md), [movement](docs/movement.md), [items](docs/ITEMS.md), [world](docs/world/implementation.md) and [hero sources](docs/heroes/SOURCES.md).

Verified gameplay source: `73dca67035095f7e19b8fd245f7881e8ac1dc728`.
All six development branches remain preserved. The distribution is an alpha prerelease, not a finished recreation.
