# CurseForge release: everything to paste

Upload file: `release/curseforge/jujutsu-0.1.0.jar` (built by `./gradlew cleanJar` from a green head: the regular
jar with simplified move names, and the audio described under "Audio" below).

## Project settings

| Field | Value |
|---|---|
| Project name | **Jujutsu: Cursed Combat** (CurseForge names must be unique; "Jujutsu" alone is likely taken) |
| Summary (one line) | Anime-style cursed technique combat: six fighters, combos, domains, beam clashes and Black Flash. |
| Main category | Adventure and RPG |
| Extra categories | Magic, Armor, Tools, and Weapons |
| Licence | All Rights Reserved (matches `fabric.mod.json`) |
| Project avatar | `release/curseforge/avatar.png` (400×400, made by `tools/make_avatar.py`) |
| Description header | `release/curseforge/banner.png` (1400×400): upload it with the editor's image button as the first line of the description, in place of the `# Jujutsu: Cursed Combat` heading |

## File upload settings

| Field | Value |
|---|---|
| Display name | Jujutsu 0.1.0 (Fabric 26.3) |
| Release type | **Beta** |
| Game version | 26.3 |
| Mod loader | Fabric |
| Java | 25 |
| Environment | Client and server (both need it) |
| Related projects | **Fabric API**: Required dependency |

## Description (paste into the description box, Markdown mode)

```markdown
# Jujutsu: Cursed Combat

Fast, flashy cursed-technique fighting for Minecraft. Pick a fighter, learn their kit, and settle it with combos,
domain expansions and beam clashes.

## Fighters
- **Satoru Gojo**: Blue, Red, Rapid Punches, Limitless teleports. Awaken the Six Eyes for MAX Blue, MAX Red,
  Hollow Purple and Infinite Void.
- **Kinji Hakari**: Reserve Balls, Shutter Doors, Door Counter. Spin Idle Death Gamble and hit the Jackpot.
- **Yuji Itadori**: Divergent Fist, Manji Kick, Black Flash. Awaken the King of Curses for Dismantle, Cleave and
  Malevolent Shrine.
- **Yuta Okkotsu**: sword techniques and Rika as a second moveset, Copy, and Authentic Mutual Love.
- **Ryu Ishigori**: Granite Blast and his cannon kit, with an awakened form.
- **Kasumi Miwa**: New Shadow Style sword stances and quick-draw counters.

## How it plays
- Press **K** to choose a fighter. Keys **1-4** cast, **R** is the special, **G** awakens, **F** blocks (tap early to
  parry), **Q** dashes. Everything can be rebound.
- Hold left click to run the whole M1 chain. Air combos, uppercuts, lunges and stomps come from where you are.
- **Domain expansions** with opening cut-ins, **domain clashes**, **beam clashes**, **Black Flash** impact frames.
- Battle damage to terrain repairs itself after the fight.
- A combat mode and a Vanilla Minecraft mode, switchable anytime.

## Getting started
1. Install Fabric Loader for Minecraft 26.3 and **Fabric API**.
2. Put this jar in `mods`.
3. In a world with cheats, `/jjk test` opens a click menu: pick a character, spawn dummies, reset cooldowns.

## Config
`config/jjk.json`: damage, cooldowns, domain size, terrain destruction limits, particle and screen-effect strength,
sound volume. `/jjk config reload` applies changes.

## Notes
This is a fan-made mod. It is not affiliated with or endorsed by the creators or publishers of Jujutsu Kaisen.
Sound effects are CC0 recordings (public domain) or Minecraft's own sounds; see the credits file in the jar.
```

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
- Six fighters: Gojo, Hakari, Yuji (with the King of Curses), Yuta (with Rika), Ryu and Miwa.
- Domain expansions, domain clashes, beam clashes, Black Flash.
- Hold M1 to run the full combo chain; air combos lock both fighters in the air.
- Self-repairing battle damage; light-load destruction setting.
- New sound set: CC0 recordings chosen by a strict automatic judge, Minecraft's own sounds everywhere else.
```

## Audio: what is in this jar (read before posting)

- **55 sounds** are CC0 (public domain) recordings from OpenGameArt, each accepted by the calibrated judge
  (`tools/build_sounds.py`, report in `docs/AUDIO_BUILD_REPORT.md`). Credits are in the jar at
  `assets/jjk/SOUND_CREDITS.txt` (CC0 needs none; they're listed anyway).
- **223 sounds** play Minecraft's own sounds at matched pitches. These aren't shipped in the jar; the game plays its own
  files, so there is nothing to license.
- **46 files** are the kept originals: domain expansions, their themes and voice lines.
- Miwa's sounds and the impact kit come from the mod's own generators (CC0 recordings plus synthesis).

Every shipped sound has an entry in `tools/audio_sources.json`, and `./gradlew check` fails if one doesn't
(`tools/check_audio_ledger.py`).

**Risk you should know about.** By your decision, the domain expansion sounds, their themes and the voice lines are
still the original clips from the Roblox game audio (46 files). They are not licence-cleared. CurseForge
moderation, or the rights holder, can ask for them to be removed, and a DMCA notice can take the project down. If that
happens, the fix is a build with those files mapped to vanilla sounds (`tools/vanilla_sounds_1201.py` already does
this for the 1.20.1 port).

Also avoid naming the Roblox game on the CurseForge page; the description above doesn't.
