# Prompt: build Ryu's scene, "The Last Course"

You are working in the repo `rickdapretzelstick-cmd/mod`, a Jujutsu Kaisen Fabric mod (Minecraft 26.3, Java 25, Mojang mappings).
Read `CLAUDE.md` first and follow it. Your job is **one thing: Ryu's place in the Hush and its 60-second scene, a diner on a
pier**, finished, tested and pushed. Other sessions have the rest: Miwa's, Yuta's and Yuji's scenes, and the HUD. Leave those alone.

## Start here
1. `git fetch origin claude/dreamy-planck-wia2qd`, and make your own branch from it: `claude/ryu-last-course-<short id>`. That
   branch has the scene tools; the shared branch does not have all of them yet. Push only to your own branch, and never force-push.
   Open a draft pull request **into `claude/dreamy-planck-wia2qd`**.
2. Check that you can build: `JAVA_HOME=<jdk 25> ./gradlew build`. If you can't, say so and follow "Can your session build?" in `CLAUDE.md`.
3. Read `docs/SANCTUMS_PROMPT.md` (the rules, and section 5: the story), `docs/THE_HUSH.md`, and the two scenes to copy the shape of:
   `StillYard` + `StillYardScene` (Miwa's dojo) and `SevenPalms` + `SevenPalmsScene` (by the sea).

## The scene
A storm. A chrome and neon diner and barbershop at the end of a long pier, one table still set for a last course that never came.
The comb is shut in a glass steriliser jar with a riveted copper lid, and its power has been burned off through the neon for years.

| Seconds | What happens | Camera |
|---|---|---|
| 0-10 | Storm. Every sign on the pier hums, far too bright | From the sea, low |
| 10-23 | The neon bursts tube by tube. The pier goes, plank by plank, from the shore end | Inside, sparks past the lens |
| 23-39 | A wave higher than the diner stands up. The player walks to the end of the pier with the power crawling after them, and plants their feet. Silence | Feet, hands, the wave past them |
| 39-50 | One shot, all of it: through the wave, the storm and the clouds | From far out: a thread, then a white sky |
| 50-60 | The last sign settles to a soft glow. The lid turns; the comb is in their hand | Behind them, looking out |

## The owner's rules
- **The player is the main character**: their own skin, on screen all through, and theirs is the act that decides it.
- About 60 seconds (1200 ticks), epic, animated as well as you possibly can. Make real models where blocks aren't enough.
- It **ends with Ryu's item, `comb`, in the player's hand**. Being killed while carrying it gives them the kit (the first death).
- It stands in the Hush by itself, with no counterpart in the normal world: **one per world**, not insanely far away, and **one of each item
  per world**. No duping: nothing from the Hush comes home, blocks broken there drop nothing, containers there are empty. The real world is never touched.
- The colour comes back into the world while the scene plays. Doors must be right.
- Anybody who talks has a voice blip of their own pitch (`Scene.voice`). Ryu's is there already.
- The place, the staging and any people are our own: nothing restaged from the show. Other people are grown up and unnamed. No gore.

## How a scene is put together
- **The place**: a function in `tools/gen_sanctums.py` (copy `still_yard` or `seven_palms`), called at the bottom of the file. y 0 is where feet are,
  the floor is y -1, and you walk in along +z. `b.save(name)` writes the structure and prints the `heart`.
- **The script, both sides**: `src/main/java/dev/rick/jjk/sanctum/LastCourse.java`: the times as constants, `Track`s for where people are
  (two marks at the same time = a cut; yaw 0 looks to +z, -90 to +x), `SCRIPT` with the clips, `inside` and `heart`.
- **Registering it**: a line in `sanctum/Sanctum.java` with `Thought.RYU` (without the final `true`, which is for scenes that give no item),
  the place in `KINDS` of `hush/HushPlaces.java`, and clips that hold their last pose in `HELD` of `core/anim/Anim.java`.
- **What is seen**: `src/client/java/dev/rick/jjk/client/sanctum/LastCourseScene.java`, plus its case in `Scene.of`. It overrides `hour`, `rain`, `sky`,
  `people`, `holding`, `shots`, `tick`, `render`, `lines`, `black`.
- **Tools you have**: `ScenePieces` (blocks, bits, items, props, sounds, notes), `SanctumClient.set` (a block changed on this screen only: use it for the
  pier and the neon, so the real structure is untouched), `SceneMesh` (smooth models: `tools/gen_van.py`), `Glow` (light: beams, strips, rings, bolts),
  `SevenPalmsScene.sea` (the Hush's own water is black, so the sea is drawn). `Solid` and `Loose` cut things apart.
- **Clips**: `tools/gen_sanctum_anims.py` (`pose`, `clip`, `loop`, `mix`, `walk`, `reach`). Ryu's own `ryu_restyle_comb`, `ryu_granite_*` and `RyuBeams` can be used.
- **Props and looks**: `tools/gen_sanctum_assets.py`. Change the scripts and run them again; never edit what they made by hand.

## Check it before you push
1. **Watch it.** `tools/live_client.sh commands.txt` runs a real client that follows the lines you add to that file:
   `jjk character ryu`, `jjk hush`, `wait 100`, `jjk sanctum last_course`, `wait 60`, `jjk sanctum last_course play`, then `until <tick>` and `shot <name>`,
   and `quit`. Look at every shot of the scene. Things to look for: a camera inside a wall or behind a post, feet off the ground, a hand that misses what it holds,
   a cropped face. Fix them and look again.
2. **Test it.** Copy `theStillYardEndsWithTheSword` in `src/gametest/java/dev/rick/jjk/test/HushPlaceTests.java` for the diner and the comb.
3. **Build it.** The full `./gradlew build` must be green, with every gametest passing.
4. `git status` must show `src/gametest/resources/fabric.mod.json` unchanged (the live script swaps it for its run and puts it back).
5. Edit the shared files (`Sanctum`, `HushPlaces`, `Anim`, `Scene`, the `tools/gen_sanctum*` scripts, `HushPlaceTests`) only by adding your lines: other sessions
   are adding theirs to the same places.
6. Put the status in `docs/SANCTUMS_PROMPT.md`, commit, push, and send the owner photos of the scene. Say plainly what you did not check.
   Don't make a release: the owner asks for those.
