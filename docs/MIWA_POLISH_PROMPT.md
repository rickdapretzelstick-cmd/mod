# Kasumi Miwa: polish pass for sound, animation and VFX

The user's verdict on the first build was that the sound effects, animations and VFX were all sloppy. The kit plays
correctly (docs/MIWA_KIT_PROMPT.md); this pass rebuilds how it looks, moves and sounds. Each part is checked before the
next one starts: sounds as a listening reel the user hears, poses frame by frame in the pose gallery, and effects in the
showcase recorder.

## What was wrong

- **Sound:** the first generator laid a few sine partials over filtered noise.
  - Every steel sound rang like a thin bell, and the "shing" had no scrape and no shimmer.
  - Cuts had no air, impacts no body, and the stance hum sounded like a synth pad.
- **Animation:** hand-typed poses, never compared against a reference, and never looked at before release.
  - The blade pointed straight up whenever the arm was raised.
  - The draw was a two-key arm swing with no hips leading it, no pull on the scabbard and no stillness after.
  - The thrusts were stiff. Her M1s were Yuta's.
- **VFX:** thin additive beams that disappear on bright ground.
  - The circle was a glow, and nothing showed someone crossing it.
  - The "cut lands a beat after the draw" idea wasn't visible at all, because the damage landed on the draw itself.
  - The scabbard was invisible, there was no hit-stop, and the Perfect Draw only had more lines.

## Sound: rebuilt (`tools/gen_miwa_sounds.py`)

Real steel and air, built from physics rather than a few sine waves:

- **Modal steel.**
  - 24 to 40 inharmonic modes from a thin-bar model, each split into a detuned pair so the ring shimmers and beats.
  - Each mode decays at its own rate, with the higher modes dying first.
  - The modes are excited by a short filtered noise burst, so the onset is a strike, not a sine wave starting.
- **Friction.** The blade leaving the sheath is grainy noise:
  - pulse trains at a rising rate, shaped by a resonant band, so it sounds like a scrape, not hiss;
  - it goes through a short comb so it rings like a metal tube.
- **Air.** Swishes are band noise through a moving resonant filter, with a Doppler-style pitch sweep and a swell that
  peaks where the blade passes the ear.
- **Weight.** Impacts layer a transient, a body thud and a dry sub, the same rule as the impact kit.
  - Flesh cuts add a wet, short, low-mid layer.
  - Every sound starts on its first sample.
- **Sounds:**
  - `miwa_draw` (scrape, then shing with shimmer);
  - `miwa_cut` (the snap of the delayed cut: crack, air and body);
  - `miwa_sheath` (a slide, then the "chin" of the tsuba meeting the koiguchi, a dry click with a short metallic tail);
  - `miwa_stance` (cloth, a breath and the thumb easing the guard: a soft tick);
  - `miwa_perfect` (an indrawn hush, a near-silent beat, then a crack with a long, shimmering ring);
  - `miwa_parry` (a heavy two-blade clang with grinding friction);
  - `miwa_thrust` (a short piercing air dart);
  - `miwa_kick` (a body hit);
  - `miwa_scabbard_throw` (a spinning, pulsing whoosh);
  - `miwa_scabbard_hit` (lacquered wood knocking);
  - `miwa_step` (cloth and air);
  - `miwa_swing` and `miwa_hit` (her M1s);
  - new: `miwa_line` (a faint high whine while the cut line hangs) and `miwa_cross` (a sharp tick when someone
    crosses the circle).
- **Delivered first as a reel** (a WAV with every sound, named in order) for the user to hear before it goes in game.

## Animation: rebuilt with the shared kit (`tools/gen_miwa_anims.py`)

Built with `tools/anim_kit.py`:

- `Seq`, with per-bone overlap (the hips lead, the hand follows);
- `breathe` for living holds;
- the strike shape: wind-up, a sharp approach, the contact held, overshoot, settle;
- the pose helpers in `tools/anim_author.py` (`arm`, `leg`, `body`, `mirror`).

**Iaido as reference:**

- **Kamae (the stance):**
  - low, with the right foot forward and the weight 60/40 on the front leg;
  - the left hand on the sheath at the hip, its thumb on the guard;
  - the right hand open over the hilt, the eyes level on the opponent.
- **Nukitsuke (the draw):**
  - the hips turn first;
  - the left hand pulls the sheath back (saya-biki) as the right hand draws;
  - the blade leaves level and fast, in under 3 frames;
  - the arm ends fully extended, with the edge level.
- **Zanshin:** a dead-still hold after the cut, then recovery.
- **Chiburi and noto:** the blood flick, then the slow sheathing, to end the longer moves.

**The blade's direction is part of every pose.** The katana model points along the hand, so the wrist is set so that:

- the blade is level in a draw;
- it points at the target in a thrust;
- it is upright in the parry;
- it trails back in Passing Cut.

**Her own M1s** (`miwa_light_1..4`, `miwa_air_1..3`, `miwa_uppercut`, `miwa_downslam`, `miwa_sprint`, `miwa_stomp`,
`miwa_heavy`, `miwa_heavy_charge`), timed to the shared melee's contact ticks:

- quick horizontal and diagonal cuts;
- the fourth is a draw-cut finisher.

The moveset uses the `miwa_` animation prefix.

**Checking:** the pose gallery shoots every clip at its key times on a dummy dressed as Miwa (a new `miwa` gear
option). The blade direction and the silhouette are checked on each frame, and anything wrong is fixed and re-shot.

## VFX: rebuilt (`MiwaFx`, plus the server timing that feeds it)

- **The cut lands a beat after the draw (server):**
  - the release draws on the tick it's let go, and lays a cut line through each target;
  - the damage lands 3 ticks later (2 for the Perfect Draw), on the snap;
  - the fx get the line's ends.
- **The draw:**
  - a crescent of light following the blade's sweep at its height, from her hip round to her extended arm, with a
    white core and a pale-blue edge;
  - lines hang through everyone inside, then snap: the line flashes, splits into two shards that drift apart, and
    small sparks spray out;
  - a subtle camera kick for the attacker and the target.
- **The circle:**
  - contrast first: an alpha-blended dark underline beneath a crisp white etched ring, so it reads on snow and stone
    alike;
  - fine tick marks and a slowly turning inner band of marks;
  - crossing it: a ripple from the crossing point, a sharp tick, and the ring lit bright for the Perfect Draw's window
    (the visible cue for the timing);
  - the circle tightens and flares on the draw.
- **The Perfect Draw:**
  - the screen-wide inked impact frame and a shared hit-stop of 4 ticks (the Black Flash hold, made public);
  - one long line splitting the screen-space view at the target;
  - a shockwave ring along the ground.
- **The scabbard:**
  - a real silhouette: a thick navy body with gold fittings, turning end over end, with a pale trail;
  - the Lure draws a taut line from the scabbard to her hand while it pulls, with dust where the target's feet drag.
- **Passing Cut:**
  - afterimages of her along the path (a silhouette of particles every half block) and a hard white speed line;
  - a line hangs through the target at chest height until the cut, then snaps with the same shards.
- **Piercing Flurry:**
  - each thrust is a sharp white spike with a pale halo, its tip sparking on contact;
  - the bury gets a glint and a 3-tick hit-stop;
  - the kick uses the impact kit's heavy hit, in white.
- **The parry:** a hard white and gold star with sparks driven back along the blow, and a ring of grit.
- **The step:** a silhouette afterimage that fades, and a dust puff at the feet.
- **The effect pool's limit is respected:** the circle stays under about 60 effects a refresh.

## Verification

1. Write the sound reel, send it to the user, and play it into the game.
2. Shoot the pose gallery for every Miwa clip and check the blade and silhouette in every frame.
3. Film the showcase: check each move's contrast, the timing of the line and its snap, and the scabbard.
4. Get a green `./gradlew build` and update the Miwa gametests for the delayed cut.
5. Make a new preview video, then commit, push and release the jar.
