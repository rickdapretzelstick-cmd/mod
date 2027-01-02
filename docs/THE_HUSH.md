# The Hush

The owner's specification, word for word. Status at the end.

```
Build a new dimension for my Fabric mod (Minecraft 26.3, Java 25, Mojang mappings), id jjk:hush.
It is the player's own world with the life gone out of it. You only go there on purpose, and it
is the only place curses exist. All looks, sounds and creatures are original.

1. THE LAND
- Same generator, biome layout and seed as the overworld, so every hill, river and coast matches.
- No villages, animals, normal mobs or vanilla structures.
- Coordinates match one to one with the overworld.

2. THE LOOK
- The sun never rises. Flat charcoal sky, no stars, one pale ring low on the horizon.
- Colour drained to cold greys. Only other players and what you came to find keep their colour.
- Black, still, mirror-like water. Leaves don't move. Ash drifts slowly upward.
- Fog closes in at about 60 blocks and thins on high ground, so you climb to find your way.
- Nearly silent, no music. Your footsteps echo back a moment late.
- Still playable: you can see the ground 10 blocks ahead without a torch.

3. PLAYER BUILDS, RUINED
- When a chunk is first entered, compare the real chunk with what the seed alone would make.
  Copy over what players built or dug, then age it.
- Ageing is the same every visit: most glass gone, one block in eight missing with no floating
  scraps, lights out, doors open, cobwebs in corners, worn versions of wood and stone.
- Copied blocks drop nothing. Containers are empty. No block entity data comes across.
- One way only: nothing done here changes the real world.
- Refresh a chunk only after a week with nobody in it, or by an operator command.
- Copy a few chunks per tick, nearest first, under a time budget. Unfinished chunks stay
  hidden behind fog.

4. IN AND OUT
- A talisman, used up. Hold it 3 seconds standing still. A hit cancels it and you keep it.
- A black curtain falls in a circle 6 blocks wide. Everyone inside travels together and lands
  on the nearest safe ground.
- To leave: another talisman, or a standing gate. There is always one within 300 blocks, with
  a faint light above it.
- Death is normal: your items stay where you fell and you wake at your own spawn.
- Portals, beds and ender chests don't work here.

5. WHAT LIVES THERE
- Curses only, all our own designs. None can cross into the normal world.
- Weak ones within 200 blocks of where you arrive, strong ones beyond, and one special grade
  far out at its own landmark.
- Few and frightening, not crowds. You hear one before you see it. Break line of sight and
  stay quiet, and it loses you.
- They never spawn in a ruined build while a player is watching.

6. WHAT IT IS FOR
- Curses give far more progress toward the next move than normal mobs.
- The six fighters' items wait here, each in its own small, detailed place.
- Beating the special grade counts as the big fight that unlocks the ultimate.

7. SETTINGS
- Turn it on or off, curse strength, talisman cost, refresh time, and whether builds are copied.
- Adding it must never change an existing world's terrain.

8. BUILD ORDER (stop after each step and show me photos)
1. Dimension, matching land, sky, fog and colour. Same spot in both worlds, side by side.
2. Talisman, curtain, gates and getting home safely.
3. The ruined copy, starting with one small house next to the original.
4. One weak curse, fully finished, and a fair fight with an iron sword.
5. Strong curses, then the special grade.

9. DONE WHEN TESTS SHOW
- Ground height matches in both worlds at 50 random places.
- A copied chest of diamonds is empty, and a copied diamond block drops nothing.
- Blowing up the copy leaves the real build untouched.
- Four players in one curtain all arrive safely, and one leaving midway strands nobody.
- Copying a 100 x 100 base never takes more than 5 ms of any tick.
- No curse is ever found outside the Hush.
```

## Added since

- The colour comes back into the world while a structure's scene plays, and drains away again when it ends.
- Nothing can be duplicated, and nothing from the Hush comes home. Blocks there drop nothing, however they are broken. What somebody
  carries in is marked as theirs (`hush/HushItems`), in their boxes and bundles too; crossing home, whatever has no mark is gone, not
  dropped. Exceptions: a chest or box they brought and put down there is given back, and the fighters' own things from the scenes come home.
- Step 3: every container in the copy is empty (chest, barrel, furnace, shulker box, and anything else that holds items), however full the
  real one is.
- The structures that stand in the Hush by themselves (the fighters' places, the gates) have no counterpart in the overworld: nothing
  marks the spot there, and what players built at that spot is not copied over them.
- **How they stand there** (`hush/HushPlaces`): **one of each in a world**, 1000 to 2500 blocks from the spawn, each in a direction of
  its own, on the flattest dry ground there; saved, so it never moves. They go up chunk by chunk with the ruins, before anybody sees
  them; the land slopes to them; ruins are not copied into them. **Where one is going is never a guess** (`hush/Seek`, `client/hush/HushGuide`,
  `client/hud/SeekScreen`; `hush.guide`): a screen asks whoever is nobody yet who they want to become, and the place's name, whose it is and
  how far stay at the top, with a pointer; a tall light in that fighter's colour stands over it, and small ones run along the ground to it. No
  pick: the nearest. A fighter is led to the detention centre (FINGER_BEARER.md) once their awakening has broken, and before that to the next curse they haven't beaten. Once awakened: to Jogo, Hanami and Dagon ([DISASTERS.md](DISASTERS.md)). A bell sounds from the place they are going to, however far, for whoever is nobody yet. `/jjk place` goes to the nearest. **One of each item in a world** (`sanctums.oneItemEach`):
  once taken there is none for the next; one that burns, falls out of the world or despawns is back in its place, as it is after
  `/jjk sanctum <name> return`. One is led to the pedestals the six items rest on instead, each in a small ruin of its own (RESTS.md); the scenes' places stand far out. Another is added
  to `HushPlaces.KINDS` when it is finished.
- The owner accepted about 6 ms as the worst tick of copying a 100 x 100 base, in place of 5.

## Status

- Step 1 (dimension, land, sky, fog, colour): built and approved. `hush.enabled` turns the way in off. Ground height compared at 50 random places of a real world by `HushClientTest` (opt-in;
  it also takes the photos), the rest by `HushTests`. Not yet heard with sound on: the quiet and the late echo of a step.
- Step 2 (talisman, curtain, gates, getting home): built. Paper, an ink sac and an amethyst shard make two
  talismans; `hush.talismanCost` is how many a crossing takes. A gate stands near the middle of every 380-block square, so one is always
  within 300 blocks; standing in its veil takes one home. Operators: `/jjk hush`, `/jjk hush gate`. Tests: `HushTravelTests`.
- Step 3 (what players built, in ruins): built. `hush/HushBuilds` compares each chunk of the world with what the seed makes and puts the
  difference down through `hush/Ruin`, which ages it the same way every time. `hush.copyBuilds` turns it off, `hush.refreshDays` (7, real
  days with nobody there) is when it is made anew; `/jjk hush refresh <blocks>` asks for that now, once everybody has left. Builds that
  hang in the air stay up; only pieces broken off them go. The game's own structures are left out, also a
  buried monster room that reaches over from a chunk the game never finished, at the edge of explored land. Tests: `HushRuinTests`; timed with `HushClientTest` (`base`, `took`).
- Steps 4 and 5: not started. The owner said to do the rest in order without stopping (Yuji's place comes before them).
- The six fighters' places (docs/SANCTUMS_PROMPT.md) stand in the Hush, not in the normal world; Yuji's is next.
