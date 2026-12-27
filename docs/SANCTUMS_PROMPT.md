# Sanctums: six places in the world, each ending with a fighter's item

The ask: well-made structures, one to a fighter. Walking in plays a cutscene; it ends with you getting that fighter's item
and using it, and you have their kit. Status: **design, nothing built yet.**

## The rule for all six

These are **original places with original scenes**. No location, shot, line or event is taken from the show or manga, and
none of its characters appear. Each place grows out of one idea: *how that kit fights*. The only person in a scene is the
player. The items are the mod's own keepsakes (`firstdeath/Keepsakes.java`).

Every scene has the same spine, so they feel like a set: **arrive** (the place, wide) → **test** (it does something to
you) → **answer** (you do the one thing the kit is about) → **take** (the item comes to your hand) → **use** (it goes
into you, in the kit's colour) → **stand** (first pose as that fighter; control returns). 11 to 14 seconds. Escape skips
to the end and still gives the kit.

## The six

### 1. The Long Span (Gojo's kit: nothing reaches you) · blindfold
- **Idea:** distance that will not close.
- **Place:** mountains. A pale stone bridge over a dry gorge to a round tower with no door on the near side. Seven arches,
  each a little smaller than the last, so the tower looks farther than it is. Calcite, smooth quartz, prismarine, blue glass.
- **Scene (13 s):** wide from the gorge, tiny figure on the bridge. A block breaks off the tower and falls at you; low
  shot, it slows, slower, and hangs a hand's width from your raised palm. Rubble gathers round it in a still ring. You
  walk through, and it parts. In the tower the cloth hangs in the air, turning.
- **Take / use:** you pinch it out of the air, draw it once across your brow, and it comes apart into blue threads.
- **Last frame:** you lower your hand, and all the hung stone drops at once behind you.

### 2. The Drop Forge (Yuji's kit: hit it back) · cursed finger
- **Idea:** meet the weight head on.
- **Place:** badlands and savanna. A sunken square pit, stepped seats, a cracked iron floor, and over it a huge hammer
  head on chains in a timber gantry. Blackstone, iron, red terracotta, copper gone green.
- **Scene (12 s):** down the steps behind your shoulder. The gate drops shut, a chain runs, the hammer falls. Straight
  down from above; cut to your feet setting; cut side-on as your fist meets it. One beat of nothing. The crack runs up the
  hammer and it splits either side of you.
- **Take / use:** the item was sealed in its heart and lands in your open hand. You close your fist on it; it burns away to
  red light that climbs the arm.
- **Last frame:** you shake the hand out once. Both halves of the hammer are still ringing.

### 3. The Counting House (Hakari's kit: bet everything) · scratch-off ticket
- **Idea:** all of it, on one throw.
- **Place:** plains and desert. A tall tilted trading hall, one corner sunk, ledgers and coin drawers up every wall, and a
  balance scale three storeys high in the middle. Dark oak, gold, emerald, green carpet, copper bulbs.
- **Scene (13 s):** the lamps come on one row at a time ahead of you. The scale swings down against you and the floor
  starts to tip. You look at your one coin, flip it (the camera rides up with it, over the top, and down) and step onto
  the empty pan yourself. The scale slams level; every drawer in the hall bursts open.
- **Take / use:** out of the gold rain one slip of paper drifts down; you catch it between two fingers without looking,
  scratch it with a thumb, and it flares green.
- **Last frame:** the coin lands on its edge at your foot, and stays there.

### 4. The Twin Bells (Yuta's kit: never fighting alone) · cursed ring
- **Idea:** two that only sound together.
- **Place:** cherry grove and flower forest. Two slim towers leaning toward each other, joined by a rope bridge, a bell in
  each, one whole and one cracked. White terracotta, cherry wood, pink glass, candles.
- **Scene (14 s):** petals, very quiet. You ring the whole bell; it makes no sound. You put your palm on the cracked one,
  and across the bridge the other moves by itself. The camera pulls back level between the towers as both swing in time,
  and now it sounds: a ring of petals rolls out over the trees.
- **Take / use:** the item slides down the bell rope into your palm. You put it on, close the other hand over it, and a
  second shadow stands beside yours on the wall.
- **Last frame:** two shadows, one player. The far bell rings once more on its own.

### 5. The Last Light (Ryu's kit: one enormous shot) · comb
- **Idea:** full power, nothing kept back.
- **Place:** beach and stony shore. A squat lighthouse on a rock battery, with a lens far too big for it, cracked and dark,
  aimed out to sea. Deepslate, copper, tinted and cyan glass, sea lanterns.
- **Scene (12 s):** storm light; the lamp is dead. You plant your feet behind the lens and lay both hands on the housing.
  Close on the hands; light creeps up the copper seams; every pane lights; hold, silent. Cut far out to sea: a thread of
  light, then the whole horizon goes white and the clouds open in a line.
- **Take / use:** it is lying on the sill where the keeper left it, warm. You flip it in the air, catch it, and run it back
  through your hair once; it leaves a trail of pale cyan.
- **Last frame:** from behind you, the parted cloud and a strip of clean sky.

### 6. The Quiet Weir (Miwa's kit: one clean draw) · worn katana
- **Idea:** stillness, then one line.
- **Place:** snowy taiga and river country. A low timber hall over a still black pool, one sheet of water falling from the
  roof beam in front of a stone stand. Spruce, dark prismarine, packed ice, blue lanterns.
- **Scene (13 s):** one held side view, far too long. Lamps go out from the door inward until only the stand is lit. You
  kneel; your hand finds the grip through the falling water. Extreme close: a drop leaves the beam. Cut wide. The draw.
  The falling water is parted by one straight line, and stays parted.
- **Take / use:** here the draw *is* the taking. You put it away slowly; at the click it turns to pale light along your
  side and the water closes.
- **Last frame:** every lamp in the hall comes back at once.

## The bar for the structures

- Each about 30 to 45 blocks across, a different silhouette from 100 blocks away, and good from inside and out.
- Depth on every wall (frames, recesses, buttresses), a three-to-five block palette with weathering, lit on purpose, rooted in
  the ground, no floating edges. An approach that frames the entrance.
- Built by `tools/gen_sanctums.py` (never by hand), in the real world by biome, roughly as rare as a mansion's little
  brother, findable with `/locate structure jjk:<name>`.
- One trigger zone past the threshold, one mark where the player stands, one where the item is.

## The bar for the animation

- Six own body clips, no shared "pick up" clip: each item is taken and used in its own way. Anticipation, contact,
  follow-through and settle in each; weight in the hips; feet planted (docs/ANIMATION.md).
- The hand meets the item: the item is drawn in the world until the contact tick and in the fist from that tick, same place,
  same size.
- Moving set pieces (stone, hammer, scale, bells, lens, water) are drawn for the scene only. The real blocks never change,
  so nothing can be left broken.
- Cameras come from the shot kit (`client/camera/Shots`), stay out of walls, and obey Reduced Camera Motion.
- Sound: one bed, one hit, one held silence per scene, from sounds already in the mod or vanilla.

## Rules of play

- Only for somebody who is nobody yet. Walk in as a fighter and it is a building; a line of text says so.
- Each player gets their own scene. Others nearby see them stand and take the item. Nothing can hurt the player during it.
- Logging out, dying or leaving in the middle: still nobody, and walking in again starts it over. The kit is given once.
- `oneOfEach` is respected. A `sanctums` config section turns it off or changes the spacing.
- First deaths stay as they are: a second way in, now with somewhere to go looking.
- For testing: `/jjk sanctum <name>` builds one where you stand and `/jjk sanctum <name> play` runs its scene.

## Order of work

1. One whole one first, **The Quiet Weir**: structure, scene, item, kit. Server tests, then a client recording checked
   frame by frame. It sets the standard.
2. The other five, one commit each, to the same checks.
3. World generation and spacing checked in a fresh world; full green build; new release jar.
