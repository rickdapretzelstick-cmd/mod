# The curses

Curses from the show, each sculpted to stand beside the Finger Bearer. They are to live in the Hush, and the trees' insight
(docs/SKILL_TREE.md) is to come from them. One at a time: first how it looks, and only once the owner has said yes, its fight.

| Curse | In the show | State |
|---|---|---|
| **Ko-Guy**, the grasshopper | Season 2, episode 8: Yuji's first fight in Shibuya | Look approved. **Fight built; the owner has yet to play it.** |
| **Fly Heads** | Episode 9, Jujutsu High's test box; Toji lets a swarm of them go to blind Gojo | **Done: they look, move, fight and turn up in the Hush** |
| **Roppongi Curse**, the shaggy one | Season 1, episode 3: it takes the boy, loses its arm and runs | Look approved. **Fight built; the owner has yet to play it.** |
| **The Mannequin** | Season 1, episode 3: Nobara nails it in the abandoned building | **Built: look, fight, and met in the Hush. Waiting for the owner to see it.** |
| Slit-Mouthed Woman | Geto sets her on Toji | To do |
| Smallpox Deity | Mei Mei and Ui Ui's fight in Shibuya | To do |

## Ko-Guy
`/summon jjk:ko_guy`. One also comes for a Survival fighter who stays in the Hush (`curse/Haunts`; `koGuy` in the config: health, damage,
whether, and how often). Beaten, he is worth 4 insight, once a fighter.

**How he looks**: `tools/voxel_ko_guy.py` (`--sheet out.png 0,-40,-90 [--face]` draws him without the game). From the anime: an olive man's
body with a cobbled belly and four arms; the long green head with orange drops for eyes; ochre teeth no lip covers, with tusks; a spotted
shell into an abdomen in rings; the purple, ribbed stinger; four long lavender wings, torn at the ends. About 55,000 faces to the Finger
Bearer's 30,000; each costs about what a face of any of these models does, and those turned away aren't drawn.

**The fight** (`curse/KoGuy`). He is never still, and he is so very clever; his cleverness is what undoes him.

| What he does | What you do about it |
|---|---|
| Runs round you low down, in bursts, and stops dead | The stop is your moment |
| Springs off floor, walls and ceiling (one or two; more once he is angry), and comes at you teeth first | He can't turn in the air: step aside, and his teeth stick in whatever is there. Hit him in the air (3 or more) and he lands on his back |
| Bites: shakes you twice and throws you | Get out of the grab, or don't be there |
| Four arms: one, two, three, four, and then all of them | Guard; the last one breaks it. Parry any of them and he reels |
| Flies, badly: sinks, is caught, sinks; spits from up there and dives | Shoot or jump him down |
| Spits: slows you, and lies there | Don't stand in it |
| "What's that behind you?" His tail comes up behind him, and then under him and at you; breaks guard | Hit him while he is pointing, or step aside: it sticks in the floor, and 12 damage has it off for good |
| Stops to tell you how clever he is | Hit him: both hands over his mouth. Leave him to it and he springs once more next time |

Under 45 % of his health it stops being funny (`cold`): quicker, more walls, six fists, three spits. You can have him in a combination, but
after about 64 ticks or 34 damage he gets a hand free. What he says is ours, not the show's.

**How he moves** (`client/curse`):
- `KoPoses`: how he means to hold himself, whatever he is at. `KoBody`: what comes of it. Hands and feet are weights on springs; every
  joint is one that turns. A leap, a landing or a turn pulls all of them the other way; the air drags at wings, tail and feelers; down is
  down, also when he hangs from a ceiling. Feet stay where they were put, on whatever he stands on, until they have to step; landing goes
  into his knees by how hard it was; a blow shoves the part it lands on.
- `KoSmear`: whatever goes too fast to see is drawn out along the way it really went in the last tick and a bit: its front where it is, its
  back in strands behind. Part by part, so a running foot is smeared and the head over it isn't. Beating wings are a fan of themselves.
- `KoWounds`: what you have knocked out of him, and what is under there.
- `tools/gen_ko_guy_sounds.py`: real insects, and wet things (CC0).

**To look at him move**: `CurseMovesClientTest` (opt-in) takes every move tick by tick; `JJK_KO_MOVES=stalk,leap` only those, `=film` a whole
fight. Rules: `KoGuyTests`.

## Fly Heads
`/jjk flies [count]` puts a swarm in front of you; `/jjk flies come` has one find you the way it does in the Hush; `/summon jjk:fly_head` is one.
Model: `tools/voxel_fly_head.py` (`--sheet out.png 0,-40,-90`). Entity: `curse/FlyHead`. How they move: `client/curse/FlyHeadRenderer`.
Five kinds, and some of each in every swarm. From three pictures: the anime's swarm round Gojo and Toji (season 2, episode 3), the cage in
chapter 21, and the official colour picture of the first of them.

| | |
|---|---|
| `frog` | salmon; a head with a lobe out to each side, a blank round eye on each; three square teeth; a bird's white wings |
| `waist` | brown; green eyes at the sides of a small head, a pinched waist, a fat spotted abdomen; wings in fingers |
| `grub` | ochre, in rings; next to no face; its wings only ever a blur of rags |
| `balloon` | a pink ball with one eye, a tail that curls, a bat's wings much too small for it |
| `hog` | mauve, on four legs; round black eyes, mouth hanging open |

The balloon's eye is a guess at what is small in the picture. They are half as big again as in the show, or nobody would hit one. Hanging about, smearing and clinging
on (they make people's shoulders heavy) go with the show; the scream and the dive are this mod's own.

- **Never seen to fly anywhere.** One hangs there, bobbing; two ticks later it hangs somewhere else. In between it is a smear
  (`client/curse/Stretch`): the whole model laid along the way it really came, round any bend, in bands that don't quite keep up, thin at the
  back, its eyes in it two or three times over. Stopped, it squashes and wobbles. Knocked away, diving or hopping, it is the same code: only how fast it
  goes decides. Within 0.85 of a block of your eye (1.7 in third person) neither it nor its smear is drawn, so it is never a wall.
- **Their fight.** They take turns, a quarter of the swarm at a time, and mostly only where you can see them. One stops dead, its eyes swell, it
  screams (15 ticks; 24 when it is the last one); then it comes in a straight line at where you were.

| What you do | What happens |
|---|---|
| step aside | past you it goes, or into the wall, and lies on its back for two seconds |
| guard | it bounces off, on its back |
| hit it on its way in | dead: it has 4 health |
| swing at one that only hangs there | three times in five it isn't there any more; then it can't do that again for a while |
| nothing | 2 damage, and it hangs on: three at most, never in front of your eyes; you are slower for each, and it gnaws |
| dash, or swing four times | all that hang on are off, on their backs |
| kill one | it is nothing but cubes, and the others scatter |

- **Where:** in the Hush, 4 to 6 of them, 45 to 90 seconds after you get there and then every 4 to 7 minutes: 17 to 24 blocks off and behind
  you. You hear them first. They go when nobody is near. They keep their colour there, as players do. Nothing drops. `progression.flyHeads` off: only by command. `flyHeadHealth`, `flyHeadDamage`.
- **Insight:** the first one a fighter beats is worth 1, as any weak foe is.
- 600 to 1,400 faces each; Ko-Guy has 55,000. Their buzz, scream and squelch are the game's own sounds, pitched up.

## Roppongi Curse
`/summon jjk:shaggy`. Model: `tools/voxel_shaggy.py` (`--sheet out.png 0,-40`). Entity: `curse/Shaggy`. How it moves: `client/curse/ShaggyRenderer`.
Pictures: `ShaggyClientTest` (opt-in). Sculpted with stills of the episode beside it, from the front, from above and falling.

- As the show has it: one great ball of brown fur, rust where the light is and nearly black beneath, squatting; a bare dome on top with a ragged
  edge and a row of holes; eyes out at the corners in heavy folded lids; a grin of big flat teeth, fur over the upper ones, a bare green lip under
  the lower; bare forearms out of sleeves of fur, three fingers and a thumb with black claws; bare knees and shins; three fat toes, a nail on each.
- Its fur is locks, each of them laid from root to tip and combed away from the crown. What hangs loose (over its teeth, its beard, its hem,
  behind its shins) has joints of its own, for its weight to swing.
- Squatting there it breathes over its planted feet, its fur late for it; each eye looks where it likes, and blinks, by itself; it drums its claws.

- Where it stands: Fly Heads, the mannequin, **this one**, Ko-Guy, the Finger Bearer. 70 health; worth 2 insight, once a fighter. It is the first
  that comes for you in the Hush (`curse/Haunts`); once you have beaten it, mostly Ko-Guy does. `shaggy` in the config: health, damage.

**The fight** (`curse/Shaggy`). It is a coward with long arms, and its arms are what undoes it. It taking a hostage, its arm coming off and its
running are the show's. (There Nobara's nail through the arm is the end of it. Owner: no fighter may be needed for a fight, so that is left for
when she is playable, as something only she can do on top.) The rolling, the pleading and the rest are this mod's.

| What it does | What you do about it |
|---|---|
| Hops about after you; crouches before each | Hit it in the air (3 or more) and it lands on its back |
| Rakes at you, one arm and then the other | Guard both, or hit it while it reaches |
| Chomps | Step back, or parry |
| Both hands at your head: it holds you in front of it, squeezes three times, and throws you | Be quicker, or get out of it |
| Rolls itself up and comes at you | Step aside: into a wall it goes, and lies there nearly three seconds |
| "Don't hurt me": both hands over its eyes, once, under half its health | Stay away and hit it from there. Come near and it bites |
| **12 damage while it reaches or holds** | **Its arm comes off, and it runs for it** |
| Runs, one arm short; every three hops it has to stop for breath | Catch it up (a sprint does it) and finish it with whatever you have |
| Gets 24 blocks away from you, and stays there 8 seconds | It is gone, and so is what it was worth |

Stunned for about 70 ticks or 26 damage on end, it gets loose.

**How it moves** (`client/curse`): `ShaggyPoses` is what it means to do, `ShaggyBody` what comes of it, as with Ko-Guy. A hop squeezes it flat,
stretches it out and squashes it again by how hard it lands; legs fold as a frog's; its fur is late for all of it. It shares `KoSmear` and
`KoWounds`; its limbs smear in full and its body less, or its face would be gone at every landing. `ShaggyArm` is the arm.

**To look at it move**: `ShaggyMovesClientTest` (opt-in), `JJK_KO_MOVES` as above, also `sever`. Rules: `ShaggyTests`.

## The Mannequin
`/jjk mannequin [dummies]` puts it in front of you among so many dummies (5); `/jjk mannequin come` as it comes in the Hush; `/summon jjk:mannequin` is it alone
(`{Lifeless:1b}` a dummy, `{Eyes:1b}` with its shell off). Model: `tools/voxel_mannequin.py`. Entity: `curse/Mannequin`. Poses and smears: `client/curse/MannequinRenderer`.

- **From the show:** the room in episode 3: grey jointed shop dummies with a head like a flattened egg and no face on it, each on a plate with a rod. The curse
  is in one of them, and when it is hurt its head has eyes. **Ours:** that it moves only unseen, all of its fight, and what the eyes look like (no picture of that was to be had).
- **Never seen to move.** It has poses, and is in one or in the next. In between every part of it is a smear from where it was to where it is, each along its own
  way (`client/curse/Drag`: works for anything whose parts have a matrix). As with the Fly Heads, nothing is smeared right at your eye.

| | What it does | Your way out |
|---|---|---|
| **Its shell on** | nothing at all, while any player has it in view. Unseen, it stands up to 3.4 blocks nearer, in another pose; or it is another of the dummies | look at it, and hit it: it lets you |
| | close behind you, it creaks, and its arm goes up (15 ticks) | turn round: it stops like that |
| **At six tenths of its health** | holds its head, and the shell flies off: eyes. From here on it doesn't care who looks. One blow can't take it past this | |
| **Eyes** | goes round you from pose to pose, every 8 ticks; every 5 near its end | |
| | one arm far back, all eyes on you (15 ticks): then 6.5 blocks in a straight line | step aside: its arm comes off, and it is down for over two seconds |
| | top half wound up (13 ticks): twice round with both arms, 3 blocks | back off |

- The dummies do nothing, are worth nothing, and fall apart at a touch. When it dies all of them do.
- **Where:** in the Hush, one time in three instead of Fly Heads, with 3 to 5 dummies, behind you. Grey like everything there, until it has eyes.
- 70 health, worth 2 insight. `mannequin` in the config: health, damage, haunts. About 1,700 faces. Its creaks are the game's armour stands, pitched down.

## Armour
Next to nothing to any of them: a full set and its enchantments each take a twentieth off at most (`general.curseArmor`; whoever implements
`curse/Curse` is one). A potion of Resistance works as ever. Blocking and dodging are what helps.
