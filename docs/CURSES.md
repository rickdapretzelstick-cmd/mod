# The curses

Curses from the show, each sculpted to stand beside the Finger Bearer. They are to live in the Hush, and the trees' insight
(docs/SKILL_TREE.md) is to come from them. One at a time: first how it looks, and only once the owner has said yes, its fight.

| Curse | In the show | State |
|---|---|---|
| **Ko-Guy**, the grasshopper | Season 2, episode 8: Yuji's first fight in Shibuya | Look approved. **Fight built; the owner has yet to play it.** |
| Fly Heads | Small pests in swarms | To do |
| **Roppongi Curse**, the shaggy one | Season 1, episode 3: it takes the boy, loses its arm and runs | Sculpted, and alive where it squats. **Waiting for a yes on its look. No fight yet.** |
| The mannequin | Same building: cracked grey, four red eyes at odd angles on its head, a thin smile | To do |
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

## Roppongi Curse
`/summon jjk:shaggy`. Model: `tools/voxel_shaggy.py` (`--sheet out.png 0,-40`). Entity: `curse/Shaggy`. How it moves: `client/curse/ShaggyRenderer`.
Pictures: `ShaggyClientTest` (opt-in). Sculpted with stills of the episode beside it, from the front, from above and falling.

- As the show has it: one great ball of brown fur, rust where the light is and nearly black beneath, squatting; a bare dome on top with a ragged
  edge and a row of holes; eyes out at the corners in heavy folded lids; a grin of big flat teeth, fur over the upper ones, a bare green lip under
  the lower; bare forearms out of sleeves of fur, three fingers and a thumb with black claws; bare knees and shins; three fat toes, a nail on each.
- Its fur is locks, each of them laid from root to tip and combed away from the crown. What hangs loose (over its teeth, its beard, its hem,
  behind its shins) has joints of its own, for its weight to swing.
- Squatting there it breathes over its planted feet, its fur late for it; each eye looks where it likes, and blinks, by itself; it drums its claws.

### Where it stands among them, and what its fight can use (from the show; not built)
Between the mannequin and Ko-Guy: about 70 health. It is clever and it is a coward: it holds somebody in front of itself, its claws at their head;
its arm comes off; then it runs for it.
