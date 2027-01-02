# Prompt: make animation clips for the JJK mod

You are animating for a Minecraft Fabric mod (this repo). Read `CLAUDE.md` and `docs/ANIMATION.md` first.
A clip is a JSON file of keyed poses in `src/main/resources/assets/jjk/animations/<folder>/<name>.json`.
Never hand-edit those files. Write or change a Python generator in `tools/` and run it. Copy the style of
`tools/gen_sanctum_anims.py` (scenes), `tools/gen_ryu_anims.py` or `tools/gen_miwa_anims.py` (combat).

## 1. Plan before you key anything
- Write one line on what the body is doing and feeling, then list the beats with times in ms (1 tick = 50 ms).
- Take times from the game: for a move, the contact pose lands on the tick the hit resolves in its ability code.
  For a scene, clip starts and lengths come from the timeline constants (for example `BrokenMile.java`).

## 2. The axes (player)
Degrees, local to the parent bone. Position is (right, up, forward) in pixels, 16 to a block.
- x+ pitches forward: chest bows, head nods. An arm at x -90 points straight ahead, -180 straight up.
- Forearm x- folds the elbow. Thigh x- swings the leg forward. Shin x+ bends the knee.
- y+ turns to the character's right. z+ swings a right limb out; for a left limb, out is z-.
- Bones: root, hips, chest, neck, head, and left/right Arm, Forearm, Hand, Thigh, Shin, Foot.

## 3. Build it from poses
- Define one base pose per idea (`stand`, `knees`, `reach`), then vary it: `mix(knees, head=(20, 0, 0))`.
- `pose()` works the hip height out from the legs, so the standing foot stays on the ground.
- Key the extremes first: contact, deepest wind-up, end of follow-through, recovery. Then add in-betweens for arcs.
- `clip(name, ms, [(time, pose, ease), ...], hold=True, blendIn=...)`, or `loop(...)`; `walk(...)` makes gaits.
- An ease belongs to the key you move INTO: EASE_IN whips into a hit, EASE_OUT settles or recoils,
  EASE_IN_OUT for acting, LINEAR for spins and walk cycles, OVERSHOOT for snapping to a stance.

## 4. What makes it look good
- Anticipate, act, follow through, settle. Nothing starts or stops all at once.
- Lead with the hips, then chest, shoulder, elbow, hand. Let the head look first in acting scenes.
- Never fully freeze: long holds need small changes in breath, weight or head every 0.8 to 1.5 s.
- Break symmetry: head tilt, one shoulder lower, weight on one leg.
- A clip that follows another starts on exactly the pose the last one ended on.
- Hesitation sells emotion: nearly touch, pull back a little, then commit.
- A 360 spin ends at -360, then a STEP key back to 0.

## 5. Hands that must touch something: solve, don't guess
- `tools/sword_ik.py`: `fk(pose)` gives every bone's position, `hand_frame` the grip, `solve_arm`/`solve_sword`
  pose arms to a target. Player pixels to blocks is `* 0.9375 / 16`.
- Two characters touching: get hand A's position with `fk`, convert it into B's model space from both characters'
  positions and facing, solve B's arm to it, and do that at every key while they touch. Same key times, same eases.
  See `their_hand` and `rika_hand` in `tools/gen_sanctum_anims.py`. Print the miss; keep it under 1 px.
- An item shows in the main (right) hand, so use the left for an empty, open hand.

- **A fight is fast** (the user's rule): a blow is there in a tick or two (`IE`) and holds one; 3-5 ticks between contacts; the other one blocks,
  slips or ducks a tick before it lands, never stands there. A dash covers the ground in 3-5 ticks. In a scene whoever moves faster than about
  0.3 blocks a tick is smeared by itself (`client/render/BodySmear.java`; Rika's arms in `RikaScene`), so don't pad a move to make it seen.

## 6. Rika and other Blockbench rigs
- Add `rig='rika'`. Bones keep the model's names (`body`, `spine`, `chest`, `head`, `jaw`, `right_upper_arm`,
  `right_forearm`, `right_hand`, `tail_*`). `body` x+ leans her forward; the model faces -z.
- Her arms are not mirror images at rest, so solve each side separately. The model's `right_` arm is at -x.
- `tools/bb_pose_preview.py model.bbmodel texture.png clip.json out.png [ms ...]` draws poses without the game.

## 7. Hook it up
- Server: `Anim.play(entity, "clip")`; for Rika `Anim.playOn(rika, "clip")`. `""` lets go of a held pose.
- Any clip a player holds or loops goes in `HELD` in `core/anim/Anim.java`.
- Scenes: add `new Script.Cue(tick, "clip")` to the hero's cues or that person's list.
- Attack clips also need a motion-blur style, or `MotionBlurTests` fails.

## 8. Check it, always
1. Run the generator; `python3 tools/anim_quality.py <folder>` scores the clips and
   `python3 tools/build_anim_viewer.py` writes `build/anim_viewer.html` to scrub them.
2. In game: `/jjkanim play <clip>`, `pause`, `step`, `speed 0.25`; `/jjkanim reload` picks up new files.
   For a scene: `/jjk sanctum <name> play`.
3. Take screenshots at the extremes and at every contact, and look at them. Ask: is the face hidden by a hand? Do the
   hands really meet? Do feet slide or sink? Does the pose read as a silhouette? Is the camera on the acting side?
4. Fix the generator, run it again, and photograph the same moments again. Expect three or four rounds.
5. Run the full `./gradlew build` with Java 25 before it goes on the shared branch. Say what you did not check.
