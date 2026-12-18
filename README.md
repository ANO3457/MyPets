# MyPets

Tameable flying helper pets for Minecraft survival automation: farmer, woodcutter, miner, caretaker, courier, alchemist, builder, copier (blueprint), chunk keeper and energy companions.

- Version: 1.20.11 (same version for all 9 builds)
- Mod id: `pet`
- License: MIT (see `LICENSE`)
- Author: ano3457
- Download: https://www.curseforge.com/minecraft/mc-mods/mypets

## Supported versions

| Folder | Minecraft | Loader |
|---|---|---|
| `fabric-1.20.1/` | 1.20.1 | Fabric Loader 0.19.5+, Fabric API |
| `forge-1.20.1/` | 1.20.1 | Forge 47.2+ |
| `neoforge-1.20.1/` | 1.20.1 | NeoForge (Forge 47.1 line) |
| `fabric-1.21.1/` | 1.21.1 | Fabric Loader 0.19.5+, Fabric API |
| `forge-1.21.1/` | 1.21.1 | Forge 52.1.20+ |
| `neoforge-1.21.1/` | 1.21.1 | NeoForge 21.1 |
| `fabric-26.4/` | 26.4 | Fabric Loader 0.20.1+, Fabric API |
| `forge-26.4/` | 26.4 | Forge 67.0.2+ |
| `neoforge-26.4/` | 26.4 | NeoForge 26.4 (beta) |

Each folder is a standalone Gradle project.

## Building

```
cd fabric-26.4
./gradlew build
```

The jar is written to `build/libs/`. Java 17 (1.20.1), Java 21 (1.21.1) or Java 25 (26.4) is needed; Gradle toolchains download it if missing.

Release jars are attached to GitHub Releases and are not stored in the repository.

## Tests

`./gradlew test` runs unit tests; `./gradlew runGameTest` (task name differs per loader) runs in-game tests on a headless server.

The two house structures in `src/gameTest/resources/external/` come from [Beginner's Delight](https://github.com/ksoichiro/BeginnersDelight) under LGPL-3.0. They are used only in tests and are not part of the released mod; their license files are kept next to them.

## AI-assisted development

Parts of this mod's code, tests and documentation were written with the help of AI coding assistants and then reviewed and tested by the author.
