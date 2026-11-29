# Rika always bright, and a Black Flash built around the punch

Two asks, planned before the code:

1. Rika should look bright all the time, never shadowy.
2. The Black Flash VFX looks bad. It should be centred on the arm and the punch: the pushing force of a strike thrown
   that fast.

## 1. Rika: bright all the time

**Why she looks shadowy now.** When fully manifested she's drawn as a normal entity:

- She uses the light of the block she stands in (`s.lightCoords`), so she darkens in shade, under trees, indoors and at
  night.
- The vanilla entity shader also shades every face by its normal against two fixed light directions, so her sides and
  underside are always darker than her top. On a big pale model, that reads as heavy shadow.

**The fix (RikaRenderer + BbModel):**

- Draw her at full brightness (`0xF000F0`) in every state, solid or not, so the lightmap never darkens her: shade,
  night, caves.
- Turn off the per-face shading: write one fixed normal for every face, the one the level's two diffuse lights reach at
  full strength. The shader then lights every face equally at its brightest. (Measured: that's a raw normal straight
  down. Straight up gets only the ambient floor, darker than before.) The texture's own painted shading still gives her form; the
  game no longer adds a second, muddy layer.
- Leave everything else alone: her cutout render type, her faded see-through mode for her owner's view, and her
  ghost tint while she isn't fully manifested.

**Check:** the Rika preview recorder (front, side, back and three-quarter) at noon, and again at midnight, before and
after. Pass: her sides and back look as light as her front, and she's as bright at midnight as at noon.

## 2. Black Flash: the force of the punch

**What's wrong now** (seen in the Short's frames, frame by frame):

- The "lightning" is a few long, straight pink-red spindles. Each segment is a crossed pair of fat quads with a glow
  2.4 times wider than the black core, so the black never shows and nothing is jagged.
- Big pastel pink and white rings sit round the target like a dartboard.
- A white-hot bloom covers the target.
- None of it is about the punch: it all happens round the target's middle, and the attacker's arm has nothing.
- (The inked impact frame does play in game. It's timed in real milliseconds, so the frozen-tick recordings skip it.)

**The new design: the arm, the fist, the push.** Every layer starts at the attacker's arm and fist and drives forward
along the blow.

1. **The arm charged.** Black lightning crawls down the line of the strike, from the attacker's chest into the fist, for
   a few ticks: short, jagged, crackling arcs. It starts at the chest, not a shoulder, because moves throw either arm
   (Divergent Fist leads with the left). The fist is an arm's length from the chest toward the contact. With nobody
   there, the start falls back to a point about a block behind the contact along the blow.
2. **The push.** A vapour cone, the "sonic boom" of the fist: three or four thin, sharp pressure rings facing along the
   blow. They burst from the fist one after another, each one further ahead and wider. Through the target and out its
   back, a cone of speed lines is driven forward. Behind the fist, air streams are drawn in along the arm. It should
   read as air shoved out of the way.
3. **Contact.** A tiny, hard white pinpoint at the knuckles inside a blot of black pressure that swells and tears
   (alpha-blended ink, which really draws black). Only a thin crimson edge, not a pink bloom.
4. **Black lightning, done properly.** A new camera-facing lightning ribbon, alpha-blended: many short jagged segments
   (re-jagged every tick so it crackles), a solid black core with hard edges, and only a thin crimson rim. Bolts fork
   out forward in a cone from the fist, through and past the target. A few snap back along the arm.
5. **Shockwave.** One sharp, thin ring along the ground (dark with a crimson edge), not three pastel ones. Lethal and
   launch get a second and third.
6. **After.** Black and crimson embers falling, and the scorch lines on the ground as before. No white streaks.
7. **Unchanged:** the sounds, the impact frame and hit-stop, the camera shake and FOV kick, the lethal build-up
   ("amp") and launch beats, and the Reduced Flashes rules. The amp and launch get the new lightning and push too.

**Built where:** `Glow` (the black lightning ribbon), `Flashes` (an effect type for it, and the thin dark shock ring),
`BlackFlashFx` (the layers above).

**Check:** film a Black Flash from the side and over the shoulder, frame by frame with the game frozen (plus one shot
of the impact frame held). Look at it before calling it done. Pass:

- the arm and fist are where it starts;
- the cone visibly pushes forward along the blow;
- the lightning is jagged and black with a red edge, not pink;
- no dartboard rings.

Then a green build, the gametests, and a release jar.

## What was checked

- **Rika:** the preview, before and after, at noon and midnight. After the change she's evenly pale-bright from front,
  side and back, day and night.
- **Black Flash:** filmed with the showcase recorder's `bf` scene (`JJK_SCENES=bf`), from the side and over the shoulder,
  at ten frames a tick on the flash.
  - The first pass showed the blow aimed slightly down, burying the bolts in the floor. The fix: draw along a nearly
    level blow.
  - It also showed the pressure rings back-face culled when seen from behind. The fix: draw both sides.
