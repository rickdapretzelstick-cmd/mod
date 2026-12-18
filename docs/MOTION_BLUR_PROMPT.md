# Prompt: anime motion blur for punches, swings and every fast move

Paste this into a Claude Code session on this repo (branch `claude/minecraft-mod-testing-mo7vla`). Read `CLAUDE.md`
first. It needs a session that can build **and run the client** (Java 25, the Minecraft hosts in CLAUDE.md), because
this is judged by looking at it.

---

## Goal

Fast motion should read the way it does in the anime and in good fighting games: a fist that blurs into a smear on
the way in, a kick that leaves an arc, a dash that leaves the body's shape behind for a beat, a teleport that tears.
It has to look **intentional and sharp**, not like a smeared camera. Covered: every M1 punch and kick, every swing,
every lunge, dash, Iai Step, teleport, Limitless, Passing Cut, Rika's swings, every rush/barrage, and the uppercut and
downslam of the air combo, for all six characters.

## What "motion blur" means here: four layers, each used where it fits

Use the same building blocks the mod already has rather than a new system: `client/render/BladeTrail.java` (samples
an edge every frame through `client/anim/HandPos`, rebuilds a smooth Catmull-Rom surface and fades it over 0.2 s),
`client/render/Flashes.java`, `client/fx/ImpactFrames.java`, the post chains under `assets/jjk/post_effect` and
`shaders/post` (loaded and run by `ImpactFrames` and `client/mixin/ImpactMaskMixin`), and the particle quality scale `q()` in `ClientFx`.

1. **Limb smears (punches, kicks, swings).** The core of it. Generalise `BladeTrail` into a `LimbSmear` that samples
   the fist or foot (and the forearm or shin as a second, thinner band) from the live animation pose through `HandPos`
   (add foot positions the same way if they aren't there). While the limb's screen-space speed is above a threshold,
   draw the swept surface. That's a soft band, widest and most opaque just behind the limb, tapering to nothing about
   0.08-0.12 s back, in the character's skin/cloth colour lifted toward white. Add 2-3 thin "speed lines" along the
   arc's outer edge. Light hits get a short smear, heavy hits and finishers a long one, and the final hit of a chain
   gets a brief **smear frame**: for 1-2 frames the limb is drawn stretched along its path (scale the arm segment
   along the velocity, the classic animation smear), then snaps back. Only attack clips inside their active window
   leave smears, so walking and idle never do (copy `BladeTrail.cutWindow`).
2. **Afterimages (dashes, steps, lunges, teleports).** Record the entity's rendered pose every frame for the last
   ~0.15 s. While the body moves faster than a threshold, re-draw 3-5 of those past poses as flat, unlit, tinted
   silhouettes at decreasing alpha (60% → 0), each later one slightly offset in hue (the user's cursed-energy colour:
   blue for Gojo, the gamble green/pink for Hakari, red-black for Yuji/Sukuna, Rika's white-violet for Yuta, orange for
   Ryu, steel blue for Miwa). A teleport or Limitless gets one sharp ghost left at the start point that cracks and
   fades over 0.25 s, plus a streak between start and end on the frame it happens.
3. **Directional screen blur (only your own big moves).** A short post-process pulse (new `motion_streak.fsh`,
   sampling 6-8 taps along a direction, strength 0 at the screen centre rising toward the edges so the target stays
   sharp) for 4-8 frames on your own dash, lunge, Passing Cut, teleport arrival and the air-combo downslam, its
   direction from your velocity in screen space. Never on other players' moves, never during an impact frame (it would
   fight `ImpactFrames`), never while a domain's own post chain runs.
4. **Speed lines on rushes.** For barrages (Rapid Punches, Lucky Volley, rushes): many short overlapping fist smears
   around the target plus radial speed lines in a ring behind it. This is the "many fists" anime look, built from
   layer 1 with random small offsets, not 30 real hits.

## Quality rules (the look is the point)

- **Sharp core, soft tail.** Every smear has a crisp leading edge at the limb and only blurs behind it. A smear in front
  of the limb, or one that lags a frame behind it at low fps, is a bug.
- **Frame-rate independent.** The Forge port showed effects that advance per tick break at low fps. Sample per drawn
  frame with real timestamps, and size everything by time, not frame counts. It must look the same at 30 and 144 fps.
  Capture both and compare.
- **Readable.** Never cover the target's face or the hit spark. Smears are drawn before (under) the impact flash.
  Total screen coverage from all layers stays under ~15% outside impact frames.
- **Scales with settings.** Add `client.motionBlur` (0 off, 1 subtle, 2 full; default 2) and fold in the existing
  particle-quality scale and light-load setting. At 0 nothing here is drawn or allocated. Layer 3 also gets its own
  `client.screenBlur` toggle for motion-sensitive players.
- **Cheap.** No per-frame allocation in the hot path (reuse ring buffers like `BladeTrail`). Profile a 4-player fight
  with everyone spamming M1. Frame time may not grow by more than ~1 ms on the light-load setting.
- **Per character, per move.** Put the tuning in one table (`MotionBlurStyle`): per move ID the layers it uses, smear
  length, width, colour and the speed threshold, so a heavy Ryu haymaker and a Miwa draw don't share one look.

## Steps

1. Read `BladeTrail`, `HandPos`, `ImpactFrames`, `ImpactMaskMixin`, `Flashes` and `ClientFx`'s move cases, and list
   every fast move (the README tables) in `MotionBlurStyle` with its layers.
2. Build `LimbSmear` (layer 1) for Gojo's M1 chain first. Capture frames at 30 and 144 fps and compare them against
   the rules above before going on.
3. Afterimages (layer 2) on dash, Iai Step, Limitless and Passing Cut.
4. The screen streak (layer 3), with its guards against impact frames and domains.
5. Rush speed lines (layer 4).
6. Roll it out to every move in the table. Add the config keys, document them in the README's "Visual tiers" and
   "Config" sections, and the Settings screen if the other visual toggles are there.
7. Gametests: what can be tested server-side (the config defaults, every move ID in `MotionBlurStyle` exists). Keep
   the client screenshots as the visual proof: put a contact sheet per character (start, mid-swing, end) in
   `docs/screenshots/motion_*.png`.
8. `JAVA_HOME=/opt/jdks/jdk25 ./gradlew build` green, then commit in small steps per `CLAUDE.md` (never commit a trimmed
   gametest `fabric.mod.json`). Say in each message what was captured and at which fps.

## Done means

- Every fast move in the README tables has a style entry and visibly uses it.
- Screenshots at 30 and 144 fps look the same, the leading edge is always sharp, and the target stays readable.
- `motionBlur 0` costs nothing. The light-load fight profile stays within the 1 ms budget.
- The build is green and the README documents it.
