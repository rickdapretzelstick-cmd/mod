# Jujutsu for Minecraft 1.20.1 (Fabric and Forge)

`jujutsu-0.1.0-mc1.20.1.jar` is the 1.20.1 build of the mod. The same jar runs on Fabric and on Forge.

## Sounds
Every move plays vanilla Minecraft sounds, pitched to sit where the original sound did (the jar carries no custom audio). The full list of which vanilla sound each move uses, and at what pitch, is in `docs/VANILLA_SOUNDS_1201.md`.

## Fabric 1.20.1
Put these in `mods/`:
- `jujutsu-0.1.0-mc1.20.1.jar`
- Fabric API for 1.20.1 (0.92.x)

You also need Fabric Loader 0.14.21 or newer.

## Forge 1.20.1 (through Sinytra Connector)
Install Forge 1.20.1 (tested with 47.4.9), then put these in `mods/`:
- `jujutsu-0.1.0-mc1.20.1.jar`
- [Sinytra Connector](https://modrinth.com/mod/connector) for 1.20.1 (tested with 1.0.0-beta.49)
- [Forgified Fabric API](https://modrinth.com/mod/forgified-fabric-api) for 1.20.1 (tested with 0.92.6+1.11.15)

The first launch takes a little longer while Connector converts the jar. The converted copy is cached in `mods/.connector`.

## What was checked
- **Build:** `./gradlew build` passes, including all 258 server gametests.
- **Fabric dev client:** the HUD; first and third person; the hold-M1 chain on a training dummy; the impact kit; Yuji's Black Flash with its impact frames.
- **Forge 47.4.9 with Connector, dedicated server:** starts with the mod loaded.
- **Forge 47.4.9 with Connector, client:** joins a world; the HUD shows; Black Flash lands with its impact frames; every sound event loads with no missing-file warnings; Black Flash and Miwa's moves play without errors.
