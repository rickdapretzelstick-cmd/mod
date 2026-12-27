# Prompt: the Hush (the dark copy of your world)

Build a dimension for this Fabric mod (Minecraft 26.3, Java 25, Mojang mappings): `jjk:hush`. It is the player's own world
with the life gone out of it. You only go there on purpose, and it is the only place curses exist. Original look, sounds and
creatures throughout.

## 1. The land
- Same generator, noise settings, biome layout and seed as the overworld, so every hill, river and coast is where you know it.
- No villages, animals, ordinary mobs or vanilla structures.
- One spot matches one spot: x, y, z here is x, y, z there.

## 2. The look
- The sun never rises. A flat charcoal sky, no stars, one pale ring low on the horizon that never moves.
- Colour drained to cold greys. Only two things keep their colour: other players, and whatever you came to find.
- Water is black, still and mirror-like. Leaves hang without moving. Ash drifts slowly upward.
- Fog closes in at about 60 blocks and thins on high ground, so climbing is how you find your way.
- Nearly silent. Your own footsteps come back a moment late. No music.
- Dark but playable: you can always make out the ground 10 blocks ahead without a torch.

## 3. Your builds, ruined
- The first time a chunk is entered, compare the real chunk with what the seed alone would make. What differs was built or dug
  by players: copy that over, then age it.
- Ageing, from a fixed random per position so it is the same every visit: glass mostly gone, one block in eight missing (never
  leaving floating scraps), lights out, doors open, cobwebs in corners, wood and stone swapped for worn versions.
- Copied blocks drop nothing. Containers are empty. Signs, frames and block entities bring no data across.
- One way only: nothing done here ever changes the real world.
- It is a snapshot. Refresh a chunk only when nobody has been in it for a week, or by an operator's command.
- Read and write a few chunks a tick, nearest first, under a time budget. Never load the whole base at once. A chunk not ready
  yet stays behind fog instead of popping in.

## 4. In and out
- A talisman, used up. Held for 3 seconds while standing still; a hit cancels it and it is kept.
- A black curtain falls in a circle 6 blocks wide. Everyone inside goes together and arrives at the same place, moved to the
  nearest safe ground.
- Out: another talisman, or a standing gate (at least one within 300 blocks of any point, with a faint light above it).
- Death is ordinary: your things stay where you fell, and you wake at your own spawn.
- Portals, beds and ender chests do not work here.

## 5. What lives there
- Curses only, our own designs. None of them can cross over.
- Danger grows with distance from where you arrived: weak ones within 200 blocks, strong ones beyond, one special grade far out
  at its own landmark.
- Few and frightening, not crowds. You hear one before you see it. They lose you if you break line of sight and stay quiet.
- They never spawn inside a player's ruined build while the player watches; something may already be in there.

## 6. What it is for
- Curses pay far more toward the next move than anything in the normal world.
- The six fighters' items wait here, each in its own small, detailed place. (How each is won: to be decided.)
- The special grade counts as the big fight that opens the ultimate.

## 7. Rules
- Server settings: on/off, curse strength, talisman cost, refresh time, whether builds are copied at all.
- With it off, nothing about the normal world changes. Adding it must not alter an existing world's terrain.

## 8. Build it in this order, and stop after each for a look
1. Dimension, matching land, sky, fog and colour. Photos of one place in both worlds, side by side.
2. Talisman, curtain, gates, coming back safely.
3. The ruined copy, starting with one small house. Photos next to the original.
4. One weak curse, finished properly: look, sound, movement, a fair fight with an iron sword.
5. Strong curses, then the special grade.

## 9. It is done when tests show
- The same column has the same ground height in both worlds at 50 random places.
- A chest full of diamonds copied over is empty, and breaking a copied diamond block gives nothing.
- Breaking and exploding a copy leaves the real one untouched.
- Four players in the curtain all arrive, none inside a block; one leaving mid-way strands nobody.
- Copying a 100 x 100 base never takes more than 5 ms of any tick.
- No curse is ever found outside the Hush.
