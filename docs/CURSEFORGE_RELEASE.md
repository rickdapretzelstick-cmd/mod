# CurseForge release: everything to paste

Upload file: `release/curseforge/jujutsu-0.1.0.jar` (built by `./gradlew cleanJar` from a green head: the regular
jar with simplified move names, and the audio described under "Audio" below).

## Project settings

| Field | Value |
|---|---|
| Project name | **Untitled Jujutsu** |
| Summary (one line) | Jujutsu Shenanigans in Minecraft: six fighters, combos, Black Flash, domain expansions and beam clashes. |
| Main category | Adventure and RPG |
| Extra categories | Magic, Armor, Tools, and Weapons |
| Licence | All Rights Reserved (matches `fabric.mod.json`) |
| Project avatar | `release/curseforge/logo.png` (400×400, made by `tools/make_logo.py`) |
| Description header | `release/curseforge/banner.png` (1400×400): upload it with the editor's image button as the first line of the description, in place of the `# Untitled Jujutsu` heading in the text |

## File upload settings

| Field | Value |
|---|---|
| Display name | Untitled Jujutsu 0.1.0 (Fabric 26.3) |
| Release type | **Beta** |
| Game version | 26.3 |
| Mod loader | Fabric |
| Java | 25 |
| Environment | Client and server (both need it) |
| Related projects | **Fabric API**: Required dependency |

## Description

Paste the whole of `release/curseforge/description.md` into the description box, in Markdown mode.

## Screenshots to upload (from `docs/screenshots`)

1. `hakari_idg_cutin.png`: Idle Death Gamble opening
2. `domain_clash.png`: domain clash
3. `black_flash_impact.png`: Black Flash
4. `beam_clash_side.png`: beam clash
5. `awakening_and_domain.png`: awakening into a domain
6. `hakari_jackpot_reveal.png`: Jackpot
7. `ability_hud.png`: the HUD

## Changelog for 0.1.0

```
First public beta.
- Six fighters: Gojo, Yuji (with the King of Curses), Hakari, Yuta (with Rika), Ryu and Miwa. (Miwa's domain, Moon on Still Water, is original to this mod.)
- Domain expansions, domain clashes, beam clashes and Black Flash.
- Hold left click to run the full combo; launch and follow into air combos.
- Battle damage that repairs itself.
- Camera work, motion blur and effect strength in the settings.
```

## Audio: read before posting

Most sounds are CC0 recordings, sounds made for the mod, or Minecraft's own. Credits are in the jar at
`assets/jjk/SOUND_CREDITS.txt`, and `./gradlew check` fails if a shipped sound has no entry in `tools/audio_sources.json`.

**Risk you should know about.** By your decision, the domain expansion sounds, their themes and the voice lines are
still the original clips from the Roblox game audio (46 files). They are not licence-cleared. CurseForge
moderation, or the rights holder, can ask for them to be removed, and a DMCA notice can take the project down. If that
happens, the fix is a build with those files mapped to vanilla sounds (`tools/vanilla_sounds_1201.py` already does
this for the 1.20.1 port).

The description above says plainly where those sounds come from.
