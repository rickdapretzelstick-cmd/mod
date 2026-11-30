# Kasumi Miwa: the base kit, build prompt

This prompt replaces the kit in `docs/MIWA_PLAN.md`; that file still holds the background on who she is.

The kit was designed with the user, and the design is final:

- The whole kit revolves around one stance.
- Nothing is automatic: every cut is a button press.
- **The Awakening key stays empty.** G does nothing for her except the shared domain counter. There is no awakened
  kit yet, and no utility kit yet.

## The design

**Who she is:** Kasumi Miwa, *New Shadow Style*. 90 HP. She has no innate technique; she fights with a sheathed katana
and a stance.

### 2 · Simple Domain (hold): the hub

- **Hold 2:**
  - She drops into the iai stance with her hand on the hilt and is rooted.
  - A circle etched on the ground grows from 2.2 blocks (canon: 2.21 m) to 5 blocks over 1.5 s.
  - CE drains while she holds.
  - Being stunned breaks the stance.
  - After 6 s she releases on her own.
- **Release 2:** one draw cuts everyone inside the circle.
  - **Damage:** 9 at the smallest circle, falling to 5 at the largest.
  - **Height:** the cut reaches 1.6 blocks up and down.
  - **Blocking:** a guard stops it.
- **Perfect Draw:** released within 0.25 s of someone *entering* the circle.
  - Double damage, unblockable, and it knocks them down.
  - An impact frame and a hit-stop.
  - It reaches far higher, up to 4 blocks above her, so it catches attacks from above.
  - It catches whoever teleported or rushed in.
  - "Entering" covers walking in, teleporting in, dropping in from above and being lured in.
- **While holding, the other keys are branches.** A branch ends the stance and starts its own slot's cooldown. The
  exception is Scabbard Lure, which keeps the stance.
- **Cooldown:** 2 goes on cooldown (12 s) when the stance ends, however it ends.

### Branches (pressed while holding 2)

| Key | Someone inside the circle | Nobody inside |
|---|---|---|
| 1 | **Rising Draw:** an upward draw that launches them (7), and she leaps after them for the air combo | **Scabbard Lure:** she throws the scabbard at the crosshair target (up to 14 blocks); a hit staggers them and yanks them just inside the circle. The stance stays up, so the lure sets up a Perfect Draw |
| 3 | **Passing Cut:** she blasts past them at breakneck speed, through them to 2.5 blocks behind, untouchable on the way. The cut lands a beat later (10, stagger) | — (refused) |
| 4 | **Piercing Flurry:** 9 rapid thrusts (1.2 each, two guard hits each) that hold them in front of her. The last thrust buries the blade with a hit-stop, then she kicks them off it (3 + 5) into a long knockdown, and sheathes with a click | — (refused) |
| R | **Parry:** see below | **Parry** |

### R in the stance: the parry

- **The window:** about 0.35 s after pressing R.
- **A melee hit or a move lands in the window:** it is negated.
  - The attacker is staggered (guard-broken, 1.2 s).
  - For the next 1.2 s, **1, 3 or 4 is free**: no CE and no cooldown. This lets her parry into Rising Draw, Passing
    Cut or Piercing Flurry against the staggered attacker, even though they are outside the stance.
- **A projectile lands in the window** (bullets, Reserve Balls, Red, Granite Blast, arrows): she cuts it out of the air
  and sends it back at the shooter.
- **Never parried:** domain sure-hits, ultimates, beams, Hollow Purple, and environmental damage.
- **After a parry:** R goes on cooldown (12 s), and the stance ends.
- **A whiffed parry** (nothing came): R goes on a 6 s cooldown, and the stance carries on.

### Off-stance (2 not held, or on cooldown)

| Key | Move | Cooldown | Refund to 2 on a hit |
|---|---|---|---|
| M1 | Katana combo (the katana chain: 4 hits, air, uppercut, downslam) | — | 0.5 s per hit |
| 1 | **Scabbard Toss:** the scabbard flies about 12 blocks; a hit staggers (3) and interrupts. It comes back to her hand | 8 s | 2 s |
| 3 | **Passing Cut (short):** the crosshair target within 5 blocks in front of her; she dashes through them with a delayed cut (6). Blockable | 10 s | 2 s |
| 4 | **Piercing Flurry (short):** a small lunge, 5 thrusts and the kick off the blade (less launch) | 14 s | 3 s |
| R | **Iai Step:** a fast 4-block sidestep in the movement direction (straight back with no input). Melee and projectiles pass through her for 0.3 s; an attack that passes refunds 3 s of 2 | 5 s | 3 s on a dodge |

### Her look and sound

- **Gear:** a katana in a dark-blue sheath at her left hip, no necklace. The drawn katana is in her right hand, using
  Yuta's katana model. While the scabbard is thrown, the hip is empty.
- **Visual language:** white, hard-edged and thin.
  - The circle is an etched ring of fine white lines with a pale blue tint.
  - A draw leaves a thin cut line hanging in the air, then a crisp snap.
  - Thrusts are white streaks.
  - The Perfect Draw adds an inked impact frame.
- **Sounds:** all original, synthesised by `tools/gen_miwa_sounds.py`. No Jujutsu Shenanigans audio.
  - The draw ("shing" and ring), the cut, the sheath click and the stance hum.
  - The Perfect Draw crack, the parry clang, a thrust, the kick.
  - The scabbard's throw whoosh and its hit.
  - The step whoosh, an M1 swing and an M1 hit.

## How to build it

**Server (`dev.rick.jjk.miwa`):**

- `MiwaCharacter`: binds the slots (G left unbound). It owns:
  - `interceptInput`: routes the branches while the stance is held, and the free follow-up after a parry.
  - `tick`: keeps the gear status on.
  - Her 90 HP, applied the way Cursed Partners does it.
- `MiwaCombat`: the shared pieces.
  - Strikes, the cooldown refund hook (`CombatEvents.HIT_RESOLVED`) and the katana draw/sheath.
  - The circle query: who is inside, and who just entered.
- One ability class per key:
  - `SimpleDomainAbility`: HOLD, cooldown on end. Its instance tracks the radius and who is inside each tick (for
    "entered"), runs the parry window, and resolves the release.
  - `ScabbardAbility` (1), `PassingCutAbility` (3), `PiercingFlurryAbility` (4), `IaiStepAbility` (R).
  - Each can start in its *stance* form (stronger, from the hub) or its *standalone* form.
- **Defense layers**, registered in Bootstrap before `GuardDefense`:
  - `MiwaParryDefense`: the parry window.
  - `IaiStepDefense`: the step's pass-through.
- A server-simulated scabbard projectile, so no new entity: a point flying along a ray each tick.
  - It checks hits and stops at blocks.
  - It streams an fx each tick so clients draw it.
- `MiwaState`: per-entity state.
  - The free-follow-up window, the scabbard in flight, and the parry's open/whiff state.
- Config section `miwa` holds every number above, in ticks. It's a new section, filled by `fillNulls`, so
  `CURRENT_VERSION` stays as it is.
- Two new informational statuses: `NEW_SHADOW` (the sheath, for everyone) and `SCABBARD_OUT` (the sheath is thrown).
- Register her in Bootstrap and add her to `/jjk test`'s Characters.

**Client:**

- Rendering:
  - **Gear:** `YutaGearLayer` draws the sheath for `NEW_SHADOW` too, without the necklace, and hides it while
    `SCABBARD_OUT`.
  - New `PoseKeys` flags.
- `MiwaFx`, routed from `ClientFx` by the `miwa_` prefix:
  - The circle: a ground ring refreshed by the server every 2 ticks with its radius.
  - The draw sweep and the hanging cut line.
  - The Perfect Draw, with an impact frame through `ImpactFx`.
  - Thrust streaks, the kick, the parry spark, the scabbard in flight, the step afterimage, and the M1s.
- HUD:
  - The `MIWA` theme: steel-white and blue.
  - Meta entries for her five moves.
- Generated assets:
  - Five ability icons, added to `tools/gen_ability_icons.py`.
  - Her portrait, added to `tools/gen_portraits.py`.
  - Her clips, from a new `tools/gen_miwa_anims.py` into `animations/miwa/`:
    - the stance (held, breathing) and the release sweep;
    - the Perfect Draw, Rising Draw, Passing Cut, the flurry and its kick;
    - the parry, the scabbard throw, and the step to each side.
  - Her M1s reuse Yuta's katana clips for now.

**Tests (`MiwaGameTests`, its own environment, added to the gametest `fabric.mod.json`):**

1. Her kit is bound and selectable, and G is empty.
2. Releasing the stance cuts a dummy inside the circle and misses one outside it.
3. A Perfect Draw on an entrant deals more than a plain release.
4. Passing Cut puts her behind the target, and its damage lands only after the delay.
5. The parry negates a melee hit and staggers the attacker, and the follow-up is then free (no cooldown started).
6. A whiffed parry keeps the stance and puts R on its short cooldown.
7. Scabbard Lure pulls a distant target inside the circle while the stance stays up.
8. An off-stance hit takes time off 2's cooldown.
9. Piercing Flurry ends with the target knocked down and pushed away.
10. Being stunned breaks the stance and starts its cooldown.

**Verification:**

- The build must be green (every server gametest).
- A client recording of each move, filmed with the showcase recorder and looked at frame by frame.
- Then commit, push and release the jar.
- The guide gets a Miwa section.
