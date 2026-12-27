# Miwa moveset (4-slot overhaul)

Miwa has two key layouts, like Yuta's Rika mode. Pressing **R** plants the Batto Circle (a Simple Domain), and while
it is up, 1/3/4/R become draw-cuts.

| Slot | Normal | In Batto Circle |
|---|---|---|
| 1 | Three-Beat Form | Perfect Draw |
| 2 | Evening Moon Sword Drawing | Batto Parry |
| 3 | Piercing Advance | Rising Moon |
| 4 | Crosscut Pursuit | Batto Rush (spends the circle) |
| R | Batto Circle (enter) | leave the circle |
| G | Never Again (needs a full Awakening meter) | the same |

She uses no cursed energy anywhere: moves cost cooldowns, and the Awakening meter is her only resource.

All numbers live in `JJKConfig.Miwa`. Timings are in ticks (20 per second).

## Batto Circle / Simple Domain (`BattoCircleAbility`)
- **Entering:** free; it lasts `battoMaxTicks` 160. She is planted for 6 ticks while she sheathes (`miwa_batto_enter`).
  She is rooted in it (`battoMoveSpeed` 0, no jump; a dash leaves it), and so she is in the ultimate (no dash either).
- **Freshness:** anyone who crosses the 3.6-block ring is "fresh" for `perfectWindow` 10 ticks. The ring flashes when
  they cross. People already inside when she plants it are not fresh.
- **Simple Domain:** while it is up, a domain's sure-hits and lasting effects do not reach her (`MiwaDefenses.SimpleDomain`,
  `DomainWards`). Inside an active enemy domain it has to be paid for:
  - a part-filled Awakening meter drains (a full bar would last `wardMeterTicks` 120) and the circle's timer stands still.
    The meter gains nothing while it drains;
  - with an empty meter the timer burns `wardBurn` 3 times as fast;
  - a full meter is never touched (it is saved for G), so the timer burns fast then too.
- **How it ends:** pressing 2 again, a stun, a grab, death, the timer, or Batto Rush. Every exit starts the 200-tick cooldown
  on slot 2.
- **Visibility:** the `BATTO` combat status is synced, so every client draws the ring (`BattoCircleRenderer`).

## Moves
Each cut runs through `MiwaMove.cut`, which calls `HakariCombat.hit` and returns the real `HitResult`s. Every
follow-up is gated on `connected()` on the server.

- **Three-Beat Form:** three tracked cuts at ticks 6, 12 and 20 (4, 4 and 7 damage).
  - Beats 1 and 2 hold the target in hitstun until the next beat.
  - Beat 3 is HEAVY and comes up from low right: it lifts them in front of her (`beatLift`, LAUNCHED 26). Once it has landed
    she is free 5 ticks later (`beatFree`) to follow them: her opener.
- **Perfect Draw:** whether the target is fresh is read when the key is pressed.
  - She holds still for 7 ticks, takes a 2-tick step, then draws.
  - On a fresh target it is unblockable and HEAVY for 17 damage, then knocks down (or executes).
  - Otherwise it does 11 damage plus guard damage.
  - The 2-tick hold before the "snap" is the delayed reaction.
- **Piercing Advance:** a 6-tick coil, then a real 4-tick lunge at speed 1.3.
  - One thrust hitbox covers the whole path and hits each target at most once, then she carries through and backs
    off.
  - It staggers on hit and guard-breaks on block.
  - Hitting a wall stops the lunge.
- **Rising Moon:** a low draw at tick 6 that launches the target straight up (LAUNCHED 30).
- **Crosscut Pursuit:** the chase, not a counter.
  - She bursts in for cut 1, runs on through them, turns and cuts back through for cut 2 (the passes make an X), then plants
    for cut 3, a HEAVY finisher (or an execute).
  - She rises after someone in the air and keeps them there for the next pass, so it follows Three-Beat and Rising Moon. Out of
    the air the finisher drives them down and away.
  - If a cut misses, she recovers and the chain ends.
- The routes that hold are listed in the README and tested (`MiwaGameTests#route`).
- **Batto Rush:** spends the circle.
  1. 8-tick preparation.
  2. A burst with afterimages. She physically drives to orbit points around the target; there is no teleport.
  3. Three passing cuts (ticks 10, 13 and 16) from three different sides.
  4. The planted finisher at tick 21, with a 5-tick hit-stop.
  5. She sheathes (noto). 7 ticks later the delayed reaction lands: unblockable, knockdown or execute.
  - If the first cut misses, she breaks off.
  - If she is interrupted after the finisher has landed, the reaction still fires.
- **Batto Parry (2):** a 7-tick window.
  - A whiff costs only R's 120-tick cooldown and keeps the circle.
  - A catch staggers or reflects the attack, then makes her next 1/3/4 within 24 ticks free, aimed at the caught
    attacker.

Finishers used outside the circle refund cooldown on slot 2 (`refund*`). M1 and the air M1 are unchanged.

## 2 · Evening Moon Sword Drawing (`EveningMoonAbility`)

New Shadow Style: Iai, Yuzuki. Tick 0-5 the slip (3.2 blocks in the input direction, easing off 2.3 blocks from a target;
melee and projectiles pass over her), tick 6 the flash (the sword slid as far as her arms take it along the scabbard, never
out of it; whoever is within 3.4 blocks and in front is marked), tick 9 the click, when the cut lands on them (8 damage, 3 of a
guard's 6, 18 ticks of hitstun). Free at 13 on a hit, 21 on a miss. Clips `miwa_moon_{left,right,forward,back}`.

## G · Never Again (`AbsoluteBattoAbility`, `NeverAgain`)
A vow: one more cut, and then no sword. She has no awakened form; G spends the whole meter. Nothing is stored.

1. **The vow** (`absEnterTicks` 30): she stops, lowers her head and slides the sword home. On the click the colour and the
   sound go out of the world; only she keeps hers.
2. **The wait** (up to `absTicks` 120): the draw stance. She can turn, not walk. Blows and shots are parried and the attacker
   staggered, an ultimate's beam or Hollow Purple is caught on the blade and sent on, any other ultimate goes back after its
   owner, and none of it uses up the swing. A domain does nothing to her. The thin line on the ground, which everyone sees, is
   how far she would cut now; it turns gold once the cut would break a guard (`neverBreak`).
3. **The swing** (G again, or the time running out): `neverWind` 6 ticks, one black frame with a white line, and she stands at the
   end of it. `neverStill` 9 ticks later it lands on everyone she crossed at once.
   - From a hasty one to a full one: reach 6 to 26 blocks, 25% to 60% of a fighter's max health (30 to 90 on anything else).
   - A guard takes most of a hasty one and is broken by a full one. I-frames, a wall or stepping off the line save you.
   - Whoever dies of it comes apart along the cut (`Bodies.Held.cut`).
4. **The price** (`SWORD_SEALED`, `neverSealTicks` 300): she looks at the sword and puts it away. Until it is over she has the
   sheath (half damage, shorter), a dash and a guard, and no moves.

A grab gets through and breaks the vow; then there is no price.

## R in the ultimate · Moon on Still Water (`StillMoonAbility`, `StillMoon`)
Her domain in place of the swing. Original: she has none in the story, and the mod's page should say so.

- Opens in `stillStartup` 24 + `stillFormationTicks` 36 ticks, radius 18, stands for `stillDuration` 260. Once it seals the vow
  and the circle are over and she walks freely with her whole kit.
- **The rule:** after `stillGrace` 30 ticks, whoever moves of their own will is cut every `stillEvery` 10 ticks for `stillCut` 7, no
  stun, unblockable. A player's movement keys, a swing or a move count; being thrown, stunned or guarding doesn't
  (`StillMoon#moving`). A Simple Domain turns the cuts aside.
- **The end:** she draws, looks, and sheathes. On the click the moon is cut and whoever is moving takes `stillLast` 22.
- A clash like any other's. With a full meter, G in the counter window opens it at once.
- Drawn by `StillMoonRenderer` (moon, its light on the water, ripples from whoever moves, the split), textures from
  `tools/gen_still_moon.py`. No music: it goes quiet. `/jjk dummy domain moon` opens one on you.

Code: `AbsoluteBattoAbility` (vow and wait), `NeverAgain` (swing, price), `AbsoluteDefense` (what it turns aside), `AbsoluteDeflect`, `AbsoluteReturn`. Shared: `core/clash/BeamStops` cuts a beam off at her blade.

## Balance
Damage a second if every hit lands and every move is used the moment it is ready (damage x 20 / cooldown): the others'
base kits come to roughly 2.7 to 3.7. Hers, off the stance: Three-Beat 1.7, Piercing Advance 0.8, Crosscut 1.1, together 3.5;
in it: Perfect Draw 1.1 (1.7 on a fresh target), Rising Moon 0.7, Batto Rush 1.0, together 2.8 to 3.4. She can only be in one
of the two at a time. In return she has 90% health, no projectile and no awakened form. (Before this pass her cooldowns were
about half everyone else's: 4.9 off the stance alone.) An estimate from the config, not from matches between players.

## Client presentation
- **Animation:** clips come from `tools/gen_miwa_anims.py` (`moveset_clips()`, with sword IK).
  - Every move has anticipation, active, follow-through and recovery keys.
  - Each clip is timed so its contact frame lands on the server's cut tick.
- **VFX** (`MiwaFx`): a distinct look per move. Blade-path arcs come from each clip's baked slash (`BladeTrail`).
  Hit effects play only on confirmed hits, because the server sends those fx ids only after `connected()`.
- **Camera** (`MiwaCamera`): only on a confirmed Batto Rush (a 750 ms orbit, then a 900 ms finisher shot) and a true
  Perfect Draw (650 ms).
  - It is off when reduced motion is on.
  - It cancels if the player is hurt, the target dies or disappears, or it times out.
  - It is purely local, so multiplayer is unaffected.
- **The dark** (`BattoDark`, only on her own screen, with either circle up): everything black but her own circle, and whoever
  moves or attacks: a dark shape with a faint cold rim, brighter the faster, gone half a second after they stop, never through a
  wall. Inside her circle they show even standing still. Names are hidden. It lifts as she draws, and while she holds a beam on her blade.
- **The colour going out** (`NeverStill`, for her and whoever is near): from outside, in the outline pass, where her figure is in
  the silhouette buffer (`post/never`); from her own eyes over the finished picture (`post/never_eyes`). It comes back at once as
  the cut lands. Everything but players' sounds is hushed meanwhile; only a heartbeat is left.
- **The camera** (`MiwaCamera.never`): it creeps over her shoulder as she waits; low in front of her after the swing; behind the
  first she crossed as the cut opens; close on her as she looks at the sword.
- **The score in the ground** (`MiwaSpectacle.scored`): one straight cut along the line, white-hot at its edges, cooling.
- **Sound:** a profile per move, built from the `miwa_*` sound events at different pitches and layers.

## Tests
- **Server gametests:** `MiwaGameTests` (21 tests: bindings, stance, moves, parry, refunds, M1) and `MiwaUltimateTests`
  (the vow, the wait, the swing, the price, the mirror, domains).
- **Client film:** `ShowcaseFilmClientTest` films the whole kit (`JJK_SCENES=miwa,miwault`). `MiwaFilmClientTest` is opt-in. It presses the real keys against a dummy and screenshots every
  2 ticks.

## Known limits
- No new recordings. The ultimate reuses library recordings the judge had already accepted for other characters
  (`MIWA_LIBRARY` in `tools/build_sounds.py`), at other pitches.
- The IK in the generated clips is off by up to about 7 px at the grip (in `miwa_batto_perfect`).
- The client clip can trail the server hit by about one network tick under latency.
- After a parry the clip ends in chudan (mid guard) before the stance pose resumes.
- Only tested against dummies and gametest mobs. It has not been tested in a real multiplayer session.
