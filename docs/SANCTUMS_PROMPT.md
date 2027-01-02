# Sanctums: six places in the Hush, each ending with a fighter's item

The ask: well-made structures, one to a fighter. Walking in plays a cutscene; it ends with you getting that fighter's item.
**Using it does nothing: the only way to become the fighter is to be killed while carrying it (the first death).** Status: Yuji's, Hakari's, Yuta's, Gojo's (the resort, "Seven Palms"), Miwa's (the dojo, "The Still Yard") and Ryu's (the diner, "The Last Course") are built.
Section 1 below is the old plan: what is built follows docs/SANCTUM_SCRIPTS.md, and "The Last Lesson" is now the scene that
unlocks Gojo's Awakening (it stands nowhere by itself and gives no item). "The Final Draw" is the same
for Miwa's vow, and "Pure Love" for Yuta's True Love (Rika's own model, 2.6 times her size in a fight). "The King Takes Over" is for Yuji's
King of Curses (curse, texture and clips: `tools/gen_npc_models.py`), "The Fever" for Hakari's (his own domain; the one gory scene, by the user's wish: `client/firstdeath/Gore.java`), "The Sweetest Satisfaction" for Ryu's (clips: `tools/gen_sweetest_anims.py`; what he fires leaves from the end of the hair).

**No drawn-on expressions.** Never paint a smile or any other mouth on a character. They act with the body, the way masked heroes do
in films: head tilts, shoulders, a pause, a lean, larger than life. Ryu's is being built by another session, from docs/RYU_SCENE_PROMPT.md. Everybody who talks does it in blips of their own pitch
(`Scene.voice`, client/sanctum/Voices.java, tools/gen_talk_sounds.py).
Hakari's station, its bullet train and its scene are built and seen in game, and its gametests pass.

## The rules for all six

**The player is the lead in every scene**: on screen from start to finish, and theirs is the choice that everything turns on.

**The places stand in the Hush**, never in the normal world. While a scene plays, the colour comes back into the world around
it; when it ends, it drains away again (`HushLook`, already does this).

Each item is a powerful object that is **exactly what the mod already says it is**. Nobody could destroy it or use it, so
somebody built a place to **contain** it. The containment is failing, and the place has started to act like the thing inside.
You walk in, survive it by doing the one thing that kit is about, and it lets you take it.

The places, their dangers and their stories are **our own**. No location, shot, line or event from the show or manga is
restaged. Who plays the other people is in [NPC_SKINS.md](NPC_SKINS.md); anyone not listed there is our own, grown up and unnamed. Through the scene the object stays
shut in its container, which is our own design. At the end the container opens and the mod's existing item is in your hand.

Every scene is **60 seconds (1200 ticks)**: **arrive** → **it wakes** → **low point** → **answer** (after one full silence)
→ **item** (the view comes back with it in your hand; the kit arrives with your first death). Escape skips to the end
and still gives the item. Test: swap in another item, and the story must stop making sense.

## The six

(All six items rest on pedestals of their own now, and each scene plays when somebody has pulled its item out: `docs/RESTS.md`. "The item is in your hand" at the
end of each is still so.)

### 1. The Last Lesson (Gojo's kit) · holds the blindfold
- **Why it is here:** nothing can get close to it. A teacher of a tiny village school shut it in the one room everybody had
  already stopped trying to reach.
- **Place:** mountains. A small, empty wooden schoolhouse on a ledge above the clouds: one long corridor, one classroom, a
  bell, a swing outside. (Our own school: not one from the show.) Spruce, white terracotta, slate roof, blue glass.
  **Container:** a sphere of blue glass rings, turning, on the teacher's desk.

| Seconds | What happens | Camera |
|---|---|---|
| 0-12 | You walk the corridor to the classroom. Chalk on the wall: "Come in." The door gets no closer | Level, from the far end, tiny figure |
| 12-24 | You run. The corridor grows as fast as you do; its windows show more and more sky | Low behind your heels |
| 24-38 | The roof lifts off and the whole mountain top comes down. You stop chasing. You shut your eyes, and raise one palm. Silence | Straight down, the shadow growing |
| 38-50 | It all stops a hand's width away. Now the distance is yours: one step, and you are in the room | One long orbit through hanging rock and desks |
| 50-60 | The rings slow and open. The school is whole again; the bell rings; the item is in your hand | Close, then wide |

### 2. The Old Collection (Yuji's kit) · where the cursed finger is remembered

- **Why it is here:** a teaching collection took it in with a crate of old curios, and nobody dared unwrap it.
- **It is a school** (the owner's word): a proper school building one walks through, the finger in its old store room. Our own school, not
  the show's.
- **Place:** forest and plains. A quiet brick college building: a corridor, a store room of crates and glass cabinets, one
  long table under one lamp. (Our own school: not one from the show.) **Container:** layer on layer of old paper and seals.
- **Built:** `tools/gen_sanctums.py` (yard, shoe lockers, corridor, classrooms, library, music room, the old wing), `OldCollection`,
  `OldCollectionScene`, clips in `tools/gen_sanctum_anims.py`, people and props in `tools/gen_sanctum_assets.py`.
- **Story, "What's In It" (the user's beats, with our own people):** you and three other college students, all grown, none
  named, none from the show.

| Seconds | What happens | Camera |
|---|---|---|
| 0-10 | The four of you round the table. One tells how they found the bundle among some strange old things, and wants to see inside | Circling the table, slowly |
| 10-20 | Closer. One starts to peel the paper, not sure about it. Another laughs, nervous: why so many layers? | Over shoulders, on the hands |
| 20-35 | The last layers come undone. A shrivelled dark finger. They stare. You pick it up and turn it over | Straight down on the table; then the finger |
| 35-48 | "That's disgusting." "Throw it away." "No, wait." The lamp dims a little; the cabinets tick | Face to face, each cut shorter |
| 48-57 | Nobody speaks. Something is in the room. Uneasy looks. Silence | One long slow push in on the finger |
| 57-60 | Close-up. The lamp goes out; when it comes back on, you are alone with it in your hand | Extreme close, then wide |

### 3. Evening Line Station (Hakari's kit) · holds the scratch-off ticket
- **Why it is here:** the luckiest ticket there is, lying where anybody could have picked it up. Nobody ever looked down.
- **Place:** plains, meadow, savanna. A small country station: brick house and clock tower, a covered platform, one line
  running into a tunnel at each end, a bench under the lamps, a vending machine.
- **Story, "The Evening Line" (the user's own, told with our own two people):** you are a tired commuter. She is another: a
  grown woman with a mustard coat, a teal scarf and always a book. Neither has a name, and neither is from the show.

| Seconds | What happens | Camera |
|---|---|---|
| 0-5 | Another long day. You trudge along the platform and board | Level, tracking with you |
| 5-12 | On the train, moving. She sits by the window, reading, as every day | Past your shoulder to her; then the book |
| 12-17 | You finally walk over. The train stops, the doors open, people pour between you. Her seat is empty | Through the crowd |
| 17-22 | Next morning. She looks up from the book, sees you, and smiles | Close on her |
| 22-28 | Days pass: a wave across the platform; a conversation; her, waiting for you | Three quick cuts |
| 28-37 | Rain. The train is late. You sit under the lamps and talk about where you would go | Slow push in from across the track |
| 37-43 | The train comes. You hold out your hand. Silence. She takes it | On the two hands |
| 43-47 | The doors close, and the train takes you both | From the platform, the lit window sliding away |
| 47-55 | Later, alone, walking on air. By the machine a ticket lies on the ground. You nearly throw it away. Then you check it, number by number. You freeze. Silence | Low by the ticket; then your face |
| 55-60 | Every number. You burst out laughing, and every lamp in the station comes on. The ticket is in your hand | Rising out over the station |

### 4. The Broken Mile (Yuta's kit) · holds the cursed ring
- **Why it is here:** there was a car accident on this road, and something here has never let go since.
- **Place:** forest and cherry grove. A stretch of old mountain road: a bend with a bent guard rail, a shuttered flower
  stall, an old van with grass growing through it, a row of kerb lanterns. **Container:** the last lantern in the row.
- **Rika** is the mod's own model (`models/bb/rika.bbmodel`), on her own clips `mile_rika_loom` and `mile_rika_bend`.
- **Story, "Lamps for the Bend" (ours, not the show's):** two people only: you, and a grown woman of our own in a red raincoat.
  She has no name and is not from the show. You light the lanterns along the bend together every evening.
- **Care:** the accident is in the scene, but the hit itself is a cut to black. No bodies, no blood, nobody shown hurt.

| Seconds | What happens | Camera |
|---|---|---|
| 0-10 | Dusk, rain starting. You light the row together. You give her a ring on flower twine, and you both promise: always. She laughs and slips it on | Warm, close, easy |
| 10-17 | She runs back across the road for the last lantern. Headlights swing round the bend | Along the wet road |
| 17-21 | Tyres scream. The light fills everything. Black. One sound | Your face, white with light; then nothing |
| 21-29 | Silence. The ring rolls out of the dark across the road, circles, and falls over at your feet | On the ground, following the ring |
| 29-38 | You run, and drop to your knees at the edge of the headlights. You pick up the ring and shut your hand on it | From behind you; we see only you |
| 38-48 | You won't let go. Behind you Rika rises out of the road. You hold out an open hand. She bends down to you. Silence | Low, then very close |
| 48-55 | She takes your hand. It all goes up at once: every lantern on the road, down the bend and out of sight | Rising, the lit road |
| 55-60 | The ring is in your hand, and two shadows lie on the road | Long, still |

### 5. The Last Course (Ryu's kit) · holds the comb
- **Why it is here:** it never stops giving off power. So they wired it into the neon of a diner on a pier and burned it off.
- **Place:** beach. A retro diner and barbershop on a long pier: chrome, neon, a checkered floor, a counter, one red
  barber's chair, one table still set for a last course that never came. White and black concrete, copper, iron, cyan and
  pink glass. **Container:** a glass steriliser jar with a riveted copper lid.

| Seconds | What happens | Camera |
|---|---|---|
| 0-10 | Storm. Every sign on the pier is humming, far too bright | From the sea, low |
| 10-23 | The neon bursts tube by tube. The pier starts to go, plank by plank, from the shore end | Inside, sparks past the lens |
| 23-39 | A wave higher than the diner stands up. You walk to the end of the pier with the power crawling after you, and plant your feet. Silence | Feet, hands, the wave past them |
| 39-50 | One shot, all of it. Through the wave, the storm and the clouds | From far out: a thread, then a white sky |
| 50-60 | The last sign settles to a soft glow. The lid turns; the item is in your hand | Behind you, looking out |
- **Built.** `last_course()` in `tools/gen_sanctums.py`; `sanctum/LastCourse` (times, where they stand) and
  `client/sanctum/LastCourseScene` (storm, sea, wave, neon, pier, the shot); clips `course_*`; props from `tools/gen_diner.py`.
- **The barber.** Added at the owner's wish: the chair comes for them, the dryer overloads with the neon, and they have a
  pompadour. They keep it (`ModAttachments.POMPADOUR`: saved, through death, seen by everyone, over a helmet; skipping the
  scene gives it too). `PompadourLayer` draws it, `HairColor` reads its colour off the player's own skin (not their face, not a
  cap if there is hair under it; dark brown for somebody bald). All of Ryu's beams leave from the end of it for whoever has it
  (`RyuCombat.cannon`, `fingertip`); a Ryu made by command has no pompadour and fires as before.

### 6. The Worn Floor (Miwa's kit; built instead as "The Still Yard", from the script in SANCTUM_SCRIPTS.md) · holds the worn katana
- **Why it is here:** it answers any movement near it with a cut. So they kept it where people had learned to stand still.
- **Place:** snowy plains and taiga. A small, poor dojo in the snow: patched paper walls, one floorboard worn hollow by
  thousands of the same step, a rack of cheap practice swords. Spruce, birch, white stained glass, mud brick, blue
  lanterns. **Container:** a long plain box on the rack, tied with cord.

| Seconds | What happens | Camera |
|---|---|---|
| 0-12 | Night. You step in, and the sound of the snow stops. A flake drifts in after you and is halved in the air | One long, level side view |
| 12-25 | The lanterns go out one by one. Shadows of swordsmen stand up on the paper walls, all round | Still; only the dark moves |
| 25-41 | They slide closer, wall to wall. You find the worn board with your foot, and stand on it. You don't move. Silence. One drop leaves the roof | Along the floor; then extreme close on the drop |
| 41-50 | You move once. A white line; every wall falls open along it, out onto the snow | Flat and wide, held |
| 50-60 | Nothing but snow and the floor you stand on. The cord drops in two; the item is in your hand | Rising, the floor a small square of light |

## The bar for the structures

- Each about 30 to 45 blocks across, a different silhouette from 100 blocks away, and good from inside and out.
- Depth on every wall (frames, recesses, buttresses), a three-to-five block palette with weathering, lit on purpose, rooted in
  the ground, no floating edges. An approach that frames the entrance.
- Built by `tools/gen_sanctums.py` (never by hand), in the real world by biome, roughly as rare as a mansion's little
  brother, findable with `/locate structure jjk:<name>`.
- One trigger zone past the threshold, one mark where the player stands, one where the item is.

## The bar for the animation

- The container is on screen in the first third of every scene.
- Every act has its own body clips (about six to a scene), and no shared "pick up" clip: each container opens in its own way. Anticipation, contact,
  follow-through and settle in each; weight in the hips; feet planted (docs/ANIMATION.md).
- The hand meets the container on the contact tick, exactly. The existing item is given to the player as it opens.
- Moving set pieces (rock and desks, chains and weight, the train, lamps and petals, wave, walls) are drawn for the scene only. The real blocks never change,
  so nothing can be left broken.
- Cameras come from the shot kit (`client/camera/Shots`), stay out of walls, and obey Reduced Camera Motion.
- Sound: a bed that builds act by act, one great hit, one full silence before it, from sounds already in the mod or vanilla.

## Rules of play

- Only for somebody who is nobody yet. Walk in as a fighter and it is a building; a line of text says so.
- Each player gets their own scene. Others nearby see them stand and take the item. For that whole minute nothing can hurt or move
  the player, mobs forget them, and Escape ends it at any time.
- Logging out, dying or leaving in the middle: still nobody, and walking in again starts it over. The item is given once; an unused one stays in the inventory.
- `oneOfEach` is respected. A `sanctums` config section turns it off or changes the spacing.
- First deaths stay as they are: a second way in, now with somewhere to go looking.
- For testing: `/jjk sanctum <name>` builds one where you stand and `/jjk sanctum <name> play` runs its scene.

## Order of work

1. One whole one first, **Evening Line Station**: structure, item, the full minute, kit. A rough cut first (cameras,
   timing, sound) to check that sixty seconds holds, then the finished animation. Server tests, then a client recording checked
   frame by frame. It sets the standard.
2. The other five, one commit each, to the same checks.
3. World generation and spacing checked in a fresh world; full green build; new release jar.
