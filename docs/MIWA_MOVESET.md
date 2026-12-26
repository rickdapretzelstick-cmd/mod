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
| G | Absolute Batto Circle (needs a full Awakening meter) | the same |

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
  - Beat 3 is HEAVY and knocks back.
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
- **Crosscut Pursuit:** the aggressive closer, not a counter.
  - She bursts in for cut 1, orbits 100° round the target for cut 2, then plants for cut 3, a HEAVY finisher
    (or an execute).
  - If a cut misses, she recovers and the chain ends.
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

## G · Absolute Batto Circle
She has no awakened form. G spends the whole meter on a 5-block ring for `absTicks` 160. There is no timing to it: while it
is up, it works. 2 does nothing, 4 and R are locked, and Perfect Draw is ready at once.

**What it does by itself.** Each of these stores one cut, up to 12:
- blows are parried and the attacker is staggered;
- thrown things and small beams go back where they came from;
- a domain's sure-hits are turned aside;
- anyone who crosses the ring is drawn on (4 damage, at most every 30 ticks each);
- inside an active enemy domain, the pressure alone stores one every 10 ticks. The ring closes from 5 blocks to 2 as that
  domain runs out, and lets go just before it ends.

**How the cuts are spent.** Once, all together: a base plus 4 for each cut, never more than 60% of the target's max health. The locked-on Perfect Draw is the exception: 45 plus 4 for each cut, up to 85% of a fighter's max health and all of it on anything else.
- **Release** (G again, or the time running out): 8 ticks dead still as a warning, then the whole ring is cut. It can be
  guarded below 6 cuts and breaks guards from 6. I-frames avoid it. Inside a domain she runs its owner down first.
- **Perfect Draw** (1): locks on to whoever she is looking at from up to 30 blocks and walks them down. They are held
  from the lock on (no moving, guarding or attacking; only i-frames or a wall save them) for up to about 5 seconds while
  she comes, dragging her sword's point through the ground. Then one heavy swing up out of it, one hit for each stored cut,
  and a knockdown. With nobody to lock on to it is refused and nothing is spent.
- **Deflect** (automatic): an ultimate's beam or Hollow Purple is caught on the flat of the blade and sent on at twice its
  strength. The blade is a true mirror: A/D and W/S tilt it up to 45°, and the beam turns by twice that. It keeps the width and length it came with. G lets go early.
- **Return** (automatic): any other ultimate is taken whole. The circle shatters, and a slash with 75% of its damage plus the
  cuts homes in on whoever used it.

After a release, a draw or a deflect inside a domain the normal circle stays up at its full time; outside one the stance ends.
A return always ends it. Grabs get through and end it, but a grab that opens with a blow has that blow parried.

Code: `AbsoluteBattoAbility` (the ring), `AbsoluteDefense` (what it turns aside), `AbsoluteRelease`, `AbsoluteDraw`,
`AbsoluteDeflect`, `AbsoluteReturn`. Shared: `core/clash/BeamStops` cuts a beam off at her blade.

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
- **Her eyes** (ultimate): every `absEyesEvery` 70 ticks they close for `absEyesShut` 20 (`miwa_abs_eyes`): lids over the screen, a
  heartbeat, the ring sinking to an ember for everyone to see. Perfect Draw is refused meanwhile (`eyes_shut`); the release isn't.
- **The landing** (`miwa_abs_land`, from the draw's big blow and the release's hits): 7 ticks of hit-stop, an ink frame, slowed
  time, then the ground breaking behind them.
- **The ultimate's ring** (`BattoCircleRenderer`): a doubled line with a turning scale, a breath running out under it, with a mark for each stored cut and an arc for the time left.
  It turns gold at 6 cuts, when the release will break guards. The turned beam is `MiwaDeflects`; her blade tilts with it.
- **Sound:** a profile per move, built from the `miwa_*` sound events at different pitches and layers.

## Tests
- **Server gametests:** `MiwaGameTests` (21 tests: bindings, stance, moves, parry, refunds, M1) and `MiwaUltimateTests`
  (18 tests: storing, each way of spending, the mirror, domains).
- **Client film:** `ShowcaseFilmClientTest` films the whole kit (`JJK_SCENES=miwa,miwault`). `MiwaFilmClientTest` is opt-in. It presses the real keys against a dummy and screenshots every
  2 ticks.

## Known limits
- No new recordings. The ultimate reuses library recordings the judge had already accepted for other characters
  (`MIWA_LIBRARY` in `tools/build_sounds.py`), at other pitches.
- The IK in the generated clips is off by up to about 7 px at the grip (in `miwa_batto_perfect`).
- The client clip can trail the server hit by about one network tick under latency.
- After a parry the clip ends in chudan (mid guard) before the stance pose resumes.
- Only tested against dummies and gametest mobs. It has not been tested in a real multiplayer session.
