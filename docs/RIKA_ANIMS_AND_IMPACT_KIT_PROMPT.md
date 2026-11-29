# Rika's move animations and a standalone impact kit: plan

Two asks, planned before the code:

1. Rework Rika's move animations.
2. Overhaul the impact VFX as **standalone** effects: built, tested and filmed on their own, **not wired into any move
   yet**. The moves get them later, one at a time, once each effect is approved.

The order is impacts first, then Rika. Rika's reworked moves are the first thing the new impacts will be tried on, so
it helps to have them ready.

## Part 1: the impact kit (standalone)

### What's wrong with impacts today

Each move draws its own hit with the same few shapes:

- a soft halo flash;
- a white star of thin beams (`impactStar`);
- additive rings that read as pastel targets;
- a scatter of particles.

The result is that a jab, an uppercut and a body slam all feel alike. Nothing reads as **direction**, **weight** or
**contact**.

### The kit

A new client module, `client/fx/ImpactKit.java`. Each style is a complete, layered impact built from the parts that
now work well: the alpha-blended black bolts and sharp pressure rings from the Black Flash rework, the ground cracks
and dust ring from `ImpactFx`, debris, and camera shake. Every style takes a **position**, a **direction** (the blow), a
**scale**, and a **palette**, so the same impact can be white for a plain punch, black and pink for Rika, or crimson
for Yuji.

| Style | For | Layers |
|---|---|---|
| `hit_light` | jabs, M1s | A one-tick white-hot contact pinpoint. A sharp asymmetric star of 4–6 short spikes, longest along the blow. One thin pressure ring off the contact. A few flecks thrown forward. |
| `hit_heavy` | heavy punches, kicks | A hard contact flash (one frame bright, then gone). A spiked star biased along the blow. A cone of two or three pressure rings pushed out the far side. Black speed lines driven through. Grit and flecks. A short shake, close by only. |
| `slam_ground` | downslams, body slams | A flat shock ring along the ground. Radial cracks (the existing crack effect, sized up). A dust wall rolling out. A dust plume up the middle. Debris chunks thrown up and falling. A heavier shake. |
| `uppercut` | launchers | A column of pressure rings stacked upward and rising. Streaks shooting up. A dust disk at the feet. Grit flung up. |
| `crush` | grabs, squeezes | Lines converging inward for three ticks (the squeeze). Then a burst: a ring and flecks out of the grip. |
| `rapid` | barrages | One call spawns a series: small light hits scattered over a radius, a tick apart, for N ticks (a flurry). |

Palettes: `white` (neutral), `cursed` (Rika: black ink, a pale pink edge, white-hot core), `crimson` (Yuji, Black Flash
red), `blue` (Gojo).

### How it's tested without the moves

- **`/jjk vfx <style> [palette] [scale]`** (operators): plays a style on the block you're looking at, the blow along
  your view. This lets you see each one in game, on anything.
- **A recorder** (`ImpactKitFilmClientTest`, opt-in): films every style in every palette on a training dummy from the
  side, frame by frame with the game frozen, into a contact sheet. I look at each one before calling it done.
- **The fx ids** are `kit:<style>:<palette>`, played through the normal `Fx.play`, so wiring one into a move later is a
  one-line change.
- No move's current effects are changed in this part.

## Part 2: Rika's move animations

### What's wrong (from her clips drawn side, front and three-quarter, frame by frame)

| Clip | Verdict |
|---|---|
| `rika_smash`, `_air` | Good. Rears up, the fist grows, she slams down with her whole body. Keep it; polish only. |
| `rika_downslam`, `_air` | Good arc, but the fold forward is stiff (straight body at 90°). Add a whip to the spine and head. |
| `rika_haymaker` | Weak. The torso barely winds up, the arm doesn't travel in a wide hook, and late in the swing her body flips round strangely. **Rework.** |
| `rika_launch`, `_air` | Weak. She curls into a ball, then the uppercut arm barely rises. **Rework**: a deep crouch, then she drives up and through, the arm swinging from low to high overhead. |
| `rika_throw` | The twist goes upside-down at ~1.05 s. **Rework** the wind and release: a coiled side wind, then the hurl across her body. |
| `rika_slam` | OK, but the five slams are identical. Vary them (alternate sides, building height) and add body weight. |
| `rika_barrage` | Bad. She lies flat the whole flurry and the arms are hidden. **Rework**: upright and leaning in, the arms alternating straight punches forward. |
| `rika_beam`, `_summon`, `_true_love`, `_slam_reach` | Fine as they are; check only. |

### How

- A new generator, `tools/rika_moves.py`, writes the reworked clips from key poses. Like `rika_carry`, the hands are
  **solved** onto targets (where a fist should be at the contact) instead of guessed, so blows land where they should.
- **The server's hit times are kept exactly** (smash 700 ms, downslam 500, haymaker 1100, launch 250, throw 900, slam
  400 then every 450, barrage 100 ms per hit), so nothing in the moves changes.
- Each reworked clip is checked offline with `tools/bb_pose_preview.py`, then in game in the Rika preview and filmed
  in a fight.

## Done means

- **Part 1:** every style filmed and approved in each palette, `/jjk vfx` working, no move changed, green build.
- **Part 2:** each reworked clip filmed side by side with the old one, hit times unchanged (the clip tests still pass),
  green build, release.

## Part 1b: the epic shockwave (asked after the first film)

The first film's verdict: the pressure rings ("shockwaves") are the part that works. The reference is a "Shockwave Punch"
effect: a burst of air in front of the fist, shaped like a dome of **curved crescent blades**, each one spiky along its
outer edge like a wind slash, with one crisp ring at its heart. That becomes the kit's centrepiece, style `shockwave`,
and its parts feed the other styles.

### The shape

- **Crescent blades.** A blade is a curved, tapered band lying on the surface of an invisible sphere round the
  contact. It's thickest in the middle and comes to sharp points at both ends. Its outer edge is cut into **barbs**:
  saw-teeth raked back against the sweep, so it reads as torn air rather than a smooth ribbon. The middle is solid and
  bright, and it softens toward the inner edge, so the blades look like translucent air, not plastic.
- **The dome.** Eight to ten blades, arranged round the line of the blow and curving forward over the front of the
  sphere, so the whole burst bulges out ahead of the fist. Each sits at its own angle, some tilted, a few on a second,
  smaller inner layer a tick later.
- **The motion.** In about 7 ticks the sphere swells from nearly nothing to full size, fast then easing. Each blade
  grows longer as it sweeps round (40% of its arc at first, all of it by the middle), thins as it goes, and fades out
  from its tips.
- **The heart.** One sharp ring facing the blow at the contact, expanding a little behind the blades. Plus a one-frame
  white-hot flash, speed lines driven forward through the dome, and a swirl of dust on the ground under it.

### Built where

- `Glow.crescent`: the blade itself.
- `Flashes.crescent`: a blade as a timed effect (sphere radius from/to, its orientation round the blow, the sweep).
- `ImpactKit.shockwave`: the dome and its heart.
- All of it takes the kit's palettes: white like the reference by default, pink-edged for Rika, crimson, blue.
- It's filmed from the side and from behind the striker. Once approved, smaller versions of the dome go into
  `hit_heavy` and `uppercut`.

### Correction after the second film: air rings, not slashes

The crescent blades read as slashes. The shockwave is **air being pushed**:

- **Air rings.** Translucent white rings of compressed air, each a soft band with a bright inner lip and a ragged,
  wispy outer edge (the spiky part). They face along the blow.
- **Tight round the arm.** They sit close round the arm and fist (a third to half a block across), one after another
  along the forearm. Then they roll off the fist, travelling forward along the blow and widening only a little, like
  a cone of sonic booms pushed out in front of the punch.
- **Timing.** The arm's rings appear first, back to front; then the rings ahead of the fist, each launched a tick after
  the last.
- **Sound.** A whoosh of air: a swelling, tearing rush with a falling pitch, the thud and sub kept light under it.
- The crescent blades are dropped.
