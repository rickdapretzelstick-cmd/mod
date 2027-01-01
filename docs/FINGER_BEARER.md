# The Finger Bearer: Yuji's fight (being built: you can fight it, from toying with you to its knees; the place, the music and the way in are still to come)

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

A move that is a clip (a taunt, a blow) is laid over this. `/summon jjk:finger_bearer` starts a fight with it.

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

## What it does about you (built)
It stands dead still, smiling, with only its eyes moving, and waits. Everything it does is an answer to something you did; it takes as
little as will do; and then it is dead still again. Only the extreme ones are a burst.

| You | While it is playing | When it isn't |
|---|---|---|
| swing at it | its top half isn't there; the **next** swing is yours | the same, more often |
| land a few in a row | has your fist in its hand, looks at it, and gives you back | the same, and it hurts |
| swing at nothing | wags a finger | blasts you |
| begin a move of yours | now and then is behind you before that gets anywhere | nearly always, and hits you |
| hide behind your guard | taps on it, twice, and flicks it out of the way | goes through it with the back of its hand |
| run | is there before you, with a fist that stops at the end of your nose | the same, and it doesn't stop |
| turn your back | is at your ear | is behind you, arm already back |
| eat, crouch, or are nearly done for | has a look at you down its nose, hands behind its back | comes and hits you |
| just stand there | beckons; throws its arms wide and lets you have one; then blasts you | blasts you, or jabs |

The blast, the jab and the back of the hand go where they were going once they are on their way: that is how you get out of them. Playing,
it never takes the last of your health.

Not built: the outburst when it is crowded, spikes, the two-handed slam, the push.

## How it changes
1. **You're a toy.** It strolls after you with its hands hanging. It throws its arms wide, head over on one side, and lets you have
   one. It flicks you across the room and waits for you to get up. It stops a punch short of your face and laughs. It pulls its
   blows: this part is frightening, but it is not trying to kill you, and you can tell.
   **The turn:** the first time you really hurt it (a stagger, or a wound down to the ring). It stops in the middle of what it was doing. It looks
   down at the hole, puts a hand to it, looks at the hand, and then at you. It does not smile again. (Built: at seven tenths of its health.)
2. **It wants you dead.** Blinks one after another, the push, walls coming down. Wounds close slower.
3. **The ring is open** (built: at three tenths). You can see the finger. It is at its fastest and it bursts when crowded, but the ring is a place to hit now.
4. **It goes down.** On its knees; looks at its hands; and comes apart, top first. (Later it gets up instead, nothing you do hurts it, and the scene starts from there.)

(In the show Yuji never beats it, Sukuna does: that is the scene. So parts 2 and 3, and its wounds closing, are made up.)

## How it is made
- **The model:** `tools/voxel_finger_bearer.py`. **Standing, walking, the scene's moves:** `tools/finger_bearer_moves.py`.
- **Hits** (`client/bearer/Wounds.java`)**:** the server says where and how hard; the client takes the cubes nearest that spot out of the model as it
  stands, lines the hole, and throws the pieces. What is hidden that way is what heals.
- **What it notices:** `bearer/Reads.java`. **What it does about it:** `answers` in `bearer/FingerBearer.java`.
- **The sounds** are recordings. **The music** comes in with the first blow and steps up with each part.

## Rules it keeps
Nothing drops. Everything broken mends. It can't be farmed: beaten once, it is done for that player. With friends it has more
health and changes its mind about who it is after. Losing costs nothing but the walk back.

## Order of work
1. The model, alive, toying with you, and in its place in the scene: **done**. The phasing and the open palm: **done**.
2. Hitting it: cubes off, holes that close, flinches, staggers: **done**. What it does about you, and how it changes: **done**.
3. Whatever it still lacks once that has been played.
4. The place breaking, the music, and the way into the scene.

## The others, once this one is good
Who each scene is already against: **Hakari** has Kashimo, **Gojo** Toji, **Yuta** Geto, **Ryu** Yuta and Rika, **Miwa** Kenjaku.
Jogo fits none of those scenes, so he is better as one big boss for everybody.

## To decide
Does winning the fight open the scene by itself, or is it the last piece of "The unfinished place" (`docs/AWAKENING_PATH.md`)?
The suggestion is the second: its sixth piece is already "win a fight against something that could have killed you".
