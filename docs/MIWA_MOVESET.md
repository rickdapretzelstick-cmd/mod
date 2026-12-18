# Miwa moveset (4-slot overhaul)

Miwa has two key layouts, like Yuta's Rika mode. Pressing **2** plants the Batto Circle (a Simple Domain), and while
it is up, 1/3/4/R become draw-cuts.

| Slot | Normal | In Batto Circle |
|---|---|---|
| 1 | Three-Beat Form | Perfect Draw |
| 2 | Batto Circle (enter) | leave the circle |
| 3 | Piercing Advance | Rising Moon |
| 4 | Crosscut Pursuit | Batto Rush (spends the circle) |
| R | Iai Step | Batto Parry |

All numbers live in `JJKConfig.Miwa`. Timings are in ticks (20 per second).

## Batto Circle / Simple Domain (`BattoCircleAbility`)
- **Entering:** costs `battoCost` 20, then drains `battoDrainPerSecond` 12 per second for up to `battoMaxTicks` 240.
  She is planted for 6 ticks while she sheathes (`miwa_batto_enter`). After that she walks at `battoMoveSpeed` 0.55.
- **Freshness:** anyone who crosses the 3.6-block ring is "fresh" for `perfectWindow` 10 ticks. The ring flashes when
  they cross. People already inside when she plants it are not fresh.
- **Simple Domain:** a sure-hit is turned aside for `sureHitCost` 25 energy. If she can't pay, the circle breaks
  (`MiwaDefenses.SimpleDomain`).
- **How it ends:** pressing 2 again, a stun, death, running out of energy, the timer, or Batto Rush. Every exit
  starts the 200-tick cooldown on slot 2.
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
- **Batto Parry (R):** a 7-tick window.
  - A whiff costs only R's 120-tick cooldown and keeps the circle.
  - A catch staggers or reflects the attack, then makes her next 1/3/4 within 24 ticks free, aimed at the caught
    attacker.

Finishers used outside the circle refund cooldown on slot 2 (`refund*`). M1 and the air M1 are unchanged.

## Client presentation
- **Animation:** clips come from `tools/gen_miwa_anims.py` (`moveset_clips()`, with sword IK).
  - Every move has anticipation, active, follow-through and recovery keys.
  - Each clip is timed so its contact frame lands on the server's cut tick.
  - Batto walking blends `miwa_batto_idle` with the suriashi legs.
- **VFX** (`MiwaFx`): a distinct look per move. Blade-path arcs come from each clip's baked slash (`BladeTrail`).
  Hit effects play only on confirmed hits, because the server sends those fx ids only after `connected()`.
- **Camera** (`MiwaCamera`): only on a confirmed Batto Rush (a 750 ms orbit, then a 900 ms finisher shot) and a true
  Perfect Draw (650 ms).
  - It is off when reduced motion is on.
  - It cancels if the player is hurt, the target dies or disappears, or it times out.
  - It is purely local, so multiplayer is unaffected.
- **Sound:** a profile per move, built from the existing `miwa_*` sound events at different pitches and layers.

## Tests
- **Server gametests:** `MiwaGameTests` has 21 tests. They cover:
  - the bindings;
  - entering and leaving the circle, energy lapse, stun break and Simple Domain;
  - each move's damage, travel, launch and knockback;
  - true versus plain Perfect Draw;
  - break-offs on a miss;
  - parry catch and whiff;
  - the cooldown refunds;
  - the M1 behaviour.
- **Client film:** `MiwaFilmClientTest` is opt-in. It presses the real keys against a dummy and screenshots every
  2 ticks.

## Known limits
- No new recordings. The sounds reuse the existing Miwa sound events.
- The IK in the generated clips is off by up to about 7 px at the grip (in `miwa_batto_perfect`).
- The client clip can trail the server hit by about one network tick under latency.
- After a parry the clip ends in chudan (mid guard) before the stance pose resumes.
- Only tested against dummies and gametest mobs. It has not been tested in a real multiplayer session.
