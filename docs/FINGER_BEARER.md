# The Finger Bearer: the fight before every awakening (built: the curse, the fight, the hall, the music, and the way into the scene)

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
- **While it is playing, it makes you watch: once.** The fake punch, the taps on your guard, its finger, its arms wide, it at your back, you hanging from its
  hand: the **first** time it does each of those to you, for a second or two you are too frightened to move and the view is not yours (`toys` on the
  server says who and when; `client/bearer/BearerCamera` has the shots). Which ones you have seen is kept with you for good (`ModAttachments.TAUNTED`).
  After that a taunt is only a taunt: your own view, and you can hit it for it. Anybody hurting you ends it at once; once it means it there are no more
  games. Camera Work below Full, or Reduced Camera Motion: your own view throughout.
- **When it has you by the arm, it has you by the arm.** `grasp` in `tools/finger_bearer_moves.py` brings its hand to where your wrist will be and closes its
  fingers round that; `client/bearer/Grip` then lays your arm in the hand, from your shoulder to the middle of it, every frame, so it holds whatever either
  of you does (in your own view too, where that arm is drawn by itself). Your own game keeps you under it (`hangs`), so that it doesn't lag.
- **Its blows come up from the floor.** It steps; the front foot is down; the back leg pushes, up on the ball of a foot that turns with it; then the hip, the shoulder on that
  side, and last the fist, straight behind its knuckles, there on the tick it lands. Its head stays up and on you. `blow`, `foot` and `aim` in `tools/finger_bearer_moves.py` build
  them, and the game puts its feet where the clip says (`Alive.plants`).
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
| land a few in a row | has your fist in its hand, looks at it, and **lifts you off the floor by it**: you hang there face to face, kicking, while it puts its head on one side and then the other, shakes you, laughs, and punches you away. Nothing you press does anything; somebody else hurting it enough gets you down. Once in 13 seconds at most | the same, and it hurts |
| swing at nothing | wags a finger | blasts you |
| begin a move of yours | now and then is behind you before that gets anywhere | nearly always, and hits you |
| swing and swing | two fingers, and there is no feeling in your hand | the same, for longer |
| crowd it | | draws everything in and bursts |
| hide behind your guard | taps on it, twice, and flicks it out of the way | drives you back with the back of its hand, or pours it on, or loads a fist: a guard holds against those, but not for ever, and not against a wall |
| run | is there before you, with a fist that stops at the end of your nose | the same, and it doesn't stop |
| turn your back | is at your ear | is behind you, arm already back |
| eat, crouch, or are nearly done for | has a look at you down its nose, hands behind its back | comes and hits you |
| just stand there | beckons; throws its arms wide and lets you have one; then blasts you | blasts you, or jabs |

The blast, the jab and the back of the hand go where they were going once they are on their way: that is how you get out of them. Playing,
it never takes the last of your health.

## What it does on screen, and here
Nothing else goes in. (The spikes and the two-handed slam of the first plan are out: it does neither in the show.)

| In the show (season 1, episodes 4, 5 and 23) | Here | Your way out |
|---|---|---|
| Yuji's hand is gone before he has seen it move | `SEVER`: two fingers, and your hand is numb: no blows or moves for a second and a half; you can run. (Nobody loses a hand, or an item) | guard, or don't keep swinging |
| it laughs, and that alone sends them flying | `LAUGH`: once you have hurt it, while it plays; everybody within six blocks | be further off |
| the blast through the wall | `BLAST` | step aside once its palm is up |
| Yuji holds another off with his hands, and his fingers burn | `POUR`: it goes on for two seconds and turns after you, slowly | go round it faster than it turns |
| a fist full of energy that only just misses Megumi | `PUNCH`: a second and more of it filling; it is in front of you; it lands. Missed, its arm is in the floor and it is yours | move when it is there |
| it is on Megumi, and he is in the stone | `DRIVE`: by the collar; a look; and both of you are at the nearest wall, up to thirteen blocks off | not be within its arm's reach; dodge |
| it lets go of everything at once against the shadows | `BURST`: crowded or hit too often, once it means it | run while it draws in |

**Whatever lands sends you flying** (`bearer/Flung.java`): the picture stops at the contact and judders (no flash, no colours: `client/fx/FreezeFrame.java`), and off you go. Where you come
down, or whatever wall stops you, has a hole in it as big as the blow; after a hard one, a second, smaller one further on, where you slid. What the floor is made
of stands broken up all round the rim, lumps of it fly and lie about, thin cracks run on from there, and its dust rolls out (`client/bearer/Craters.java`).
When it mends, the plates lie down again and the cracks close. (The Impact Frames setting turns the stop off; Screen Shake the judder.)

**Where it goes from there.** It is flat and fast: a jab is some thirty blocks a second, all it has is sixty. You come down once, make the hole, and go on from there on
your back until that is used up. Behind a guard you stay on your feet and go back on your heels, nearly as fast; walk against it, or duck, and you stop in half the
way. A wall in the way of any of this is struck as hard as you were still going: the hole, the shake and how long you lie there all go by that (`Flung.power`), and
your guard doesn't keep that off you: that costs you a little more (under 2, before armour; never the last of you while it plays). Slower than 0.6 blocks a tick a wall is just a wall.
Your own game does the moving (the game's own friction and air drag, turned down for that long), so there is nothing to lag. A dash gets you out of it on your back, as ever.

## How it changes
1. **You're a toy.** It strolls after you with its hands hanging. It throws its arms wide, head over on one side, and lets you have
   one. It flicks you across the room and waits for you to get up. It stops a punch short of your face and laughs. It pulls its
   blows: this part is frightening, but it is not trying to kill you, and you can tell.
   **The turn:** the first time you really hurt it (a stagger, or a wound down to the ring). It stops in the middle of what it was doing. It looks
   down at the hole, puts a hand to it, looks at the hand, and then at you. It does not smile again. (Built: at seven tenths of its health.)
   That moment makes you whole again: from here on it can kill you, and it starts fair.
2. **It wants you dead.** Blinks one after another, the push, walls coming down. Wounds close slower.
3. **The ring is open** (built: at three tenths). You can see the finger. It is at its fastest and it bursts when crowded, but the ring is a place to hit now.
4. **It goes down.** On its knees; looks at its hands; and comes apart, top first. (In the hall it gets up instead, nothing you do hurts it, and the scene starts from there.)

(In the show Yuji never beats it, Sukuna does: that is the scene. So parts 2 and 3, and its wounds closing, are made up.)

**The numbers** (`progression.fingerBearer…` in the config) are for Yuji's base kit, 17 health and no armour: it has 230, and what it lands once it means
it is seven tenths of what the moves say, so three to five of them kill. Armour takes a twentieth off at most (`general.curseArmor`; the same for every curse).

## How it is made
- **The model:** `tools/voxel_finger_bearer.py`. **Standing, walking, the scene's moves:** `tools/finger_bearer_moves.py`.
- **Hits** (`client/bearer/Wounds.java`)**:** the server says where and how hard; the client takes the cubes nearest that spot out of the model as it
  stands, lines the hole, and throws the pieces. What is hidden that way is what heals.
- **What it notices:** `bearer/Reads.java`. **What it does about it:** `answers` in `bearer/FingerBearer.java`.
- **The sounds** are recordings. So are its laugh and **the music** (`tools/gen_bearer_sounds.py`; `client/bearer/BearerMusic.java`): one piece while it
  plays with you, another from the turn on, a third once the ring is open; silence for the turn itself and when it goes down.
- **The place** (`detention` in `tools/gen_sanctums.py`): the detention centre, and its inside as it is once the curse has had it: three tiers of cells round
  one hall, pipes, other buildings hanging out of the ceiling. There are two templates of the same hall, the same to the last stone: `detention_centre`
  stands in the Hush with its door open, and `detention_hall` is what one fights in, its door shut, whole again for every fight.

## The way in
Every fighter comes to it at the end of their flames (`docs/AWAKENING_BACKFIRES.md`): **Eishu Detention Centre** stands in the Hush, one for everybody
(`curse/Lair.java`, `bearer/Chamber.java`). Its hall is empty, always. Whoever still has this curse to beat walks in and looks up; the door falls shut behind them, the
lights go out, tier after tier. What comes back first is the finger, by itself, in the air over the floor; then what has grown round it: crimson and violet, in streams from
every side, and out of them the curse puts itself together, feet first, seen from close by. It hangs there with its arms wide, wakes, and its name stands under it; then it drops.
In the dark they have been taken to a hall of their own, far under the ground (`bearer/Bout.java`), which nobody can tell. So any number can have their fight, at the
same time or years apart, and it is gone for nobody but the one who beat it.

That entrance is played once for each fighter; for another try the lights go out, and it is there. Beaten as Yuji, the curse goes to its knees, laughs, and gets up, and that is his
scene; for anybody else it comes apart, and then theirs plays (a long way off: `hush/HushPlaces.java`); then they are at the detention centre's door. Whoever it beats
doesn't die: they are at that door too, with half their health. Leaving the game does the same. `sanctums.bearerFight` off: straight to the scene.
Creative players find the hall empty. To look at it: `/jjk place detention_centre`.

## Rules it keeps
Nothing drops. Everything broken mends. There is nothing to farm. Losing costs nothing.

## Order of work
1. The model, alive, toying with you, and in its place in the scene: **done**. The phasing and the open palm: **done**.
2. Hitting it: cubes off, holes that close, flinches, staggers: **done**. What it does about you, and how it changes: **done**.
3. Whatever it still lacks once that has been played.
4. What it does in the show; the place, and it breaking; the music; the way into the scene: **done**.

## The others, once this one is good
Who each scene is already against: **Hakari** has Kashimo, **Gojo** Toji, **Yuta** Geto, **Ryu** Yuta and Rika, **Miwa** Kenjaku.
Jogo fits none of those scenes, so he is better as one big boss for everybody.

## To decide
For now winning opens the scene by itself, and the star is the way to the fight. Should it be the last piece of "The unfinished place" (`docs/AWAKENING_PATH.md`)?
The suggestion is yes: its sixth piece is already "win a fight against something that could have killed you".
