# The Finger Bearer: Yuji's fight (being built: it is in the game and alive, with one attack so far)

**In one line:** the special grade from the detention centre, in small cubes, fought in a place that gets smashed to pieces
as you go; faster than it has any right to be, and made so you feel every hit you get in. Beat it, and it gets back up: that is where "The King Takes Over" begins.

The curse in that scene is already the Finger Bearer, so the fight runs straight into it. The new model has its place there already.

## What makes it fun
- **You can always tell what is coming.** Every attack has its own wind-up in the whole body, its own sound, and one right answer.
- **Every miss costs it.** A dodged charge puts its head in a wall; a dodged slam leaves its arm stuck. That is when you hurt it.
- **It never repeats itself.** No attack twice running, and it notices what you do: run away and it is suddenly there, hide
  behind a block and it takes it from you.
- **The place is part of the fight.** Pillars stop a charge once and then are gone. Floors give way. All of it mends afterwards.
- **No long health bar to chew through.** You see what you have done to it. Three to five minutes if you play well.

## What it looks like
As in the show: tall, white and all muscle; four strings of dark blue swellings down a bare head, with round eyes sitting in them;
big flat teeth; hands and feet red to the knuckle; a dark ring in its breastbone with the finger behind it. About one head taller than
a player, no more.

## What makes it alive
It isn't played back; it is worked out every frame (`client/bearer/Alive.java`), so no two minutes of it are the same.
- **Its feet are put down and stay down.** They are planted in the world until it has to take a step. Its hips are carried by them, over whichever one bears it.
- **Eyes, then head, then chest, then feet.** The eyes find you first; the head waits, and is there in an instant. Now and then one of the four looks at something else.
- **Its face moves** (`client/bearer/Face.java`): the corners of its mouth, its upper lip and all its lids, every cube of them a little. Amused, one
  corner goes up first and then the other, the lids come half down, and the eyes slide off you and back. Caught or hurt, the grin goes and the eyes open wide.
- **It breathes** in its ribs and shoulders, harder after an effort. When it goes dead still, that stops too.
- **Whatever hangs, swings.** Arms, wrists, fingers and cloth all hear of a move late and run on after it.
- **It fidgets:** fingers, neck, jaw, shoulders, a glance away, a lean in; never at the same pace, and never the same one twice running.
- **Struck,** it gives where it was pushed, looks down at the place, and then looks at you and keeps looking.
- **Afraid,** it stands lower, straighter and tighter, and the fidgeting stops.

A move that is a clip (a taunt, a blow) is laid over this. `/summon jjk:finger_bearer` shows it. For now it does five things: stands
and watches, comes at a slow walk, taunts, is suddenly behind you, and fires the blast.

## Fast, and frightening
- **It is never seen to run.** It walks, slowly, because it can; or it phases (`client/bearer/Phasing.java`): dead still for a moment, and then it
  is somewhere else, mostly behind you. What it left behind stands there an instant longer and comes apart in slices. Turn round on it
  and it is behind you again. Nothing it does, here or in the scene, is ever a run in between.
- It goes quiet and still just before the worst ones, and its eyes stay on you through all of it.
- It plays with you: lets you get up, leans in to look, laughs at nothing. Then stops.
- Fast still has to be fair: every attack has a shape and a sound you can learn. They get shorter as the fight goes on, never absent.

## When you land one, you know it
- **Cubes come off where you hit it, the way you were swinging.** They have weight: they fly, bounce off walls and floor, roll, come
  to rest, and then crumble away. A light hit chips it; a heavy one takes out a chunk you can see into.
- **The dent stays** in that spot, dark inside, and closes up over the next seconds. Keep hitting the same place to go deeper.
- **Its body takes it there.** Hit in the shoulder, the shoulder goes back; in the head, the head snaps round; in the leg, it buckles.
  This lies on top of whatever it was doing, so no two hits look alike.
- **A short stop on contact,** longer for a heavier blow, a real crack of a sound, a small kick of the camera.
- **Enough in a short time and it staggers:** the attack it was making is off, and it is yours for a moment. A Black Flash always does.
- A tap won't stop a wind-up, but the cubes still fly, so a hit never feels like nothing.

## Its attacks
In the show it has no technique at all: it is far too strong, far too fast, and throws raw cursed energy about. "The show" here
counts the second one too, the one Megumi fights under the bridge. The fine detail is from written accounts of those fights, not
from going through the episodes.

| Attack | From | What you see | The answer | If it misses |
|---|---|---|---|---|
| **The blink** | the show: it is past Megumi before he can move | stands dead still, head tips over, gone | dodge as it vanishes, not when it arrives | its back is to you |
| **Loaded punch** | the show: a fist full of cursed energy, only just missed | the fist goes dark and everything near it leans in | step past it; a block costs you ground | fist in the wall, stuck |
| **The snatch** | the show: Yuji's hand is off, and how is hard to see | fingers flick, no wind-up in the body, only the sound | keep off when its hand goes up | small opening. (Takes your block away, not your hand.) |
| **Open palm** (built) | the show: a burst of raw cursed energy that throws Yuji back; what colour or shape, the written accounts don't say | palm out, light gathering between the fingers | sidestep; a wall stops it once | a beat of nothing |
| **The push** | the show: Yuji trying to hold one off, and losing fingers | both palms, leaning into it | hold block and walk in, or get behind a pillar | tired: a long opening |
| **Outburst** | the show: blows everything round it away when it is swamped | curls up small, then opens | back off when it curls | drained for a while |
| **Lunge** | the show: goes for Sukuna when he makes it an offer | drops low, and is right there with its arm out | put a pillar between you | head in the rubble |
| **Hook and back of the hand** | added, for fighting close up | arm right back behind its hip | under it, then hit | turns itself round |
| **Two-handed slam** | added | both arms up, floor cracking under you | off the cracks | fists in the floor |
| **Spikes** | half: said of its kind, not of this fight | long thin shapes come up round it | keep moving; hit one back | none: it is for when you run away |

It never uses one twice running, and it notices what you do: run and it blinks, sit behind your block and it snatches.

## How it changes
1. **You're a toy.** It strolls after you with its hands hanging. It throws its arms wide, head over on one side, and lets you have
   one. It flicks you across the room and waits for you to get up. It stops a punch short of your face and laughs. It pulls its
   blows: this part is frightening, but it is not trying to kill you, and you can tell.
   **The turn:** the first time you really hurt it (a stagger, or a wound down to the ring). It stops in the middle of what it was doing. It looks
   down at the hole. The laughing cuts out, the music with it, and it is quiet for a breath. It does not laugh again.
2. **It wants you dead.** Blinks one after another, the push, walls coming down. Wounds close slower.
3. **The ring is open.** You can see the finger. It is at its fastest and it bursts when crowded, but the ring is a place to hit now.
4. **It goes down. Then it gets up.** Nothing you do now hurts it. The scene starts from there.

(In the show Yuji never beats it, Sukuna does: that is the scene. So parts 2 and 3, and its wounds closing, are made up.)

## How it is made
- **The model:** `tools/voxel_finger_bearer.py`. **Standing, walking, the scene's moves:** `tools/finger_bearer_moves.py`.
- **Hits:** the server says where and how hard; the client takes the cubes nearest that spot out of the model as it stands and lets go
  of them, with a limit on how many are about at once. What is hidden that way is what heals.
- **The sounds** are recordings. **The music** comes in with the first blow and steps up with each part.

## Rules it keeps
Nothing drops. Everything broken mends. It can't be farmed: beaten once, it is done for that player. With friends it has more
health and changes its mind about who it is after. Losing costs nothing but the walk back.

## Order of work
1. The model, alive, toying with you, and in its place in the scene: **done**. The phasing and the open palm: **done**.
2. Hitting it: cubes off, dents, flinches, staggers. With the blink, the loaded punch and the hook, so it can be tried.
3. The rest of its attacks and how it changes.
4. The place breaking, the music, and the way into the scene.

## The others, once this one is good
Who each scene is already against: **Hakari** has Kashimo, **Gojo** Toji, **Yuta** Geto, **Ryu** Yuta and Rika, **Miwa** Kenjaku.
Jogo fits none of those scenes, so he is better as one big boss for everybody.

## To decide
Does winning the fight open the scene by itself, or is it the last piece of "The unfinished place" (`docs/AWAKENING_PATH.md`)?
The suggestion is the second: its sixth piece is already "win a fight against something that could have killed you".
