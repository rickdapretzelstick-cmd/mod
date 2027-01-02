# Prompt: rebuild all of Kasumi Miwa's sounds with the judged CC0 method

Paste this into a Claude Code session on this repo (branch `claude/minecraft-mod-testing-mo7vla`). It runs without
the owner: no listening tests, no questions. Read `CLAUDE.md` first and follow it.

---

## Goal

Every one of Miwa's sound events (20 events, 46 files: `miwa_draw`, `miwa_cut`, `miwa_sheath`, `miwa_stance`,
`miwa_perfect`, `miwa_parry`, `miwa_thrust`, `miwa_kick`, `miwa_scabbard_throw`, `miwa_scabbard_hit`, `miwa_step`,
`miwa_swing`, `miwa_hit`, `miwa_line`, `miwa_cross`, `miwa_bite`, `miwa_through`, `miwa_yank`, `miwa_m1_draw`,
`miwa_m1_sheath`) gets rebuilt the same way the other characters' sounds were (`docs/AUDIO_SOURCING_PROMPT.md`,
`tools/build_sounds.py`): real CC0 recordings, chosen and accepted only by the calibrated automatic judge, with
provenance in the ledger. Today they come from `tools/gen_miwa_sounds.py`, which mixes CC0 recordings with synthesis
(steel modes, friction, air). The owner's verdict on synthesised sound is that it "sounds like crap", so synthesis may
not decide what ships.

## Hard rules (same as the rest of the audio)

1. **Sources:** OpenGameArt CC0 only (an entry offering several licences is used under its CC0 option), through
   `tools/cc0_library.py` (index, fetch, takes, embed). No AI-generated audio. No Freesound account, no bypassing a
   site's bot protection (Sonniss and kenney.nl downloads are blocked; Kenney's packs are on OpenGameArt anyway).
   No Jujutsu Shenanigans audio, ever: Miwa is designed for this mod and has none.
2. **Strict:** never lower a threshold in `tools/audio_judge.json` to get more sounds through. If too few pass, widen
   the candidates (more takes, pitches, layers, the EQ and ring corrections `build_sounds.py` already has, more of the
   library), never the bar.
3. **Provenance:** every shipped file has an entry in `tools/audio_sources.json` (recording, entry URL, author, CC0,
   sha256, take, processing). `./gradlew check` runs `tools/check_audio_ledger.py` and must pass.
4. **Size:** the raw library stays in `~/.cache/jjk-sfx`; only the finished `.ogg` files are committed.

## The one real difference: Miwa has no original clip to compare against

`build_sounds.py` judges a candidate against the move's original clip (`REF_COMMIT`). Miwa never had one. Use
**proxy references**: for each Miwa event, the original clip (at `454a446`) of the closest existing move with the same
role and feel. Every clip named here exists at `454a446` (checked). Start from this table, and adjust it only with a reason you write down:

| Miwa event | What it is | Proxy reference (original clip at 454a446) |
|---|---|---|
| `miwa_draw`, `miwa_m1_draw` | katana leaving the sheath fast, the cut in the same motion | Yuta's sword draw/swing (`yuta_swing_1`-`_4`), `resolute_swing` |
| `miwa_cut`, `miwa_line`, `miwa_cross`, `miwa_through` | a clean slash landing; a long line cut; a cross cut; cutting through and past | `dismantle_slash`, `severing_swing_*`, `aml_run_slash` |
| `miwa_sheath`, `miwa_m1_sheath` | blade back into the sheath, the click | the shortest `yuta_metal_hit_*` clip |
| `miwa_stance` | settling into iai stance: cloth, a hand on the hilt | `ryu_hair` (a short cloth/brush tick) |
| `miwa_perfect` | the perfect draw: a bright ring and a heavy double cut | `black_flash`, `clash_perfect` |
| `miwa_parry` | steel deflecting a blow | `parry` |
| `miwa_thrust`, `miwa_bite` | a lunging stab driving in; the blade biting | `resolute_slash`, `severing_hit_*` |
| `miwa_kick` | a foot on the chest kicking off the blade | `twofold_hit1`, `twofold_hit2` |
| `miwa_scabbard_throw`, `miwa_scabbard_hit` | a wooden scabbard spinning through the air; it striking | `ball_throw`; `hit_light` |
| `miwa_step` | the iai sidestep | `dash` (it plays at the movement level) |
| `miwa_swing`, `miwa_hit` | an empty cut; a cut connecting | `swing`; `hit_light` |
| `miwa_yank` | the lure yanking someone in | `rushdown_grab`, `resolute_grab` |

Write the table into `tools/build_sounds.py` as `PROXY_REF = {...}` and make `main()` use it for events that have no
original. The kind (`audio_judge.kind_of`) still comes from the Miwa event name, so a sheath click is judged as a tick,
not as the dash it borrows a reference from.

### Prove proxy judging works before using it (calibration, automatic)

A proxy reference is not the real thing, so show the judge still ranks correctly with one. Extend
`tools/audio_calibrate.py` with a **proxy round**: for the characters that do have originals, judge each move against
the clip of a *different* move of the same role (the same kind of substitution the table makes) and require:

- GOOD (a real take of the move) above WRONG (an unrelated group) in at least 90% of cases;
- every MANGLED version (clipped, late start, cut off, smeared with reverb) rejected (100%).

If the proxy round fails, Miwa's accept bar is the proxy round's own measured floor (as strict as its 90% point), and
the report says so. Never ship a Miwa sound on a round that did not pass.

## Rivals: what a recording has to beat

For each Miwa file, the current `gen_miwa_sounds.py` output is the rival (it is partly real recordings, so the bar is
honest) and, where a fitting vanilla sound exists, a vanilla mapping found with `tools/vanilla_repick.py`'s library
search (CLAP closest to the proxy reference, loud enough to reach its level). A recording ships only if it clears the
calibrated bar **and** beats the better rival by the margin. If nothing does:

- the better rival stays, and the report says which. Prefer the vanilla one when the scores tie, per the owner's
  verdict on synthesis;
- never leave a file silent or missing.

Variants: events that repeat (cuts, draws, swings, hits, steps) need 2-3 variants that are clearly different takes,
not the same take re-pitched. The judge's fingerprint distance between any two variants of one event must be above
the "same take" line the calibration measured.

## Then

1. `python3 tools/audio_levels.py --apply`: Miwa's cuts at the blade level, her step at the movement level, the perfect
   draw near heavy hits. Check the dash-type sounds land well under the hits.
2. `python3 tools/check_audio_ledger.py`, then `JAVA_HOME=/opt/jdks/jdk25 ./gradlew build` (green, every gametest).
3. Update `tools/gen_miwa_sounds.py`'s docstring and the README's Miwa section to say where her sounds now come from.
   Keep the generator: it is a rival now.
4. Make a before/after sample with `tools/audio_sample.py` (Miwa rows only), and put it in the scratchpad, never in the
   repo.
5. Write `docs/MIWA_AUDIO_REPORT.md`: per file, the result (recording, vanilla or generator), the judge scores
   against the bar, the source entry, and the proxy round's numbers.
6. Commit small, say what was verified, push per `CLAUDE.md`. Rebuild `release/jujutsu-<version>.jar` and the CurseForge jar
   (`./gradlew cleanJar` → `release/curseforge/jujutsu-0.1.0.jar`) only from the green head.

## Done means

- All 46 Miwa files judged; none shipped without passing the calibrated (or proxy-calibrated) bar or being the
  stated fallback.
- Ledger check and the full build are green.
- The report and the sample exist, and the commit message lists how many were replaced, kept and mapped to vanilla.
