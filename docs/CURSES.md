# The curses

Curses from the show, each sculpted to stand beside the Finger Bearer. They are to live in the Hush, and the trees' insight
(docs/SKILL_TREE.md) is to come from them. One at a time: first how it looks, and only once the owner has said yes, its fight.

| Curse | In the show | State |
|---|---|---|
| **Ko-Guy**, the grasshopper | Season 2, episode 8: Yuji's first fight in Shibuya | Sculpted, and alive where he stands. **Waiting for a yes on his look. No fight yet.** |
| **Fly Heads** | Episode 9, Jujutsu High's test box; Toji lets a swarm of them go to blind Gojo | **Done: they look, move, fight and turn up in the Hush** |
| Slit-Mouthed Woman | Geto sets her on Toji | To do |
| Smallpox Deity | Mei Mei and Ui Ui's fight in Shibuya | To do |

## Ko-Guy
`/summon jjk:ko_guy`. Model: `tools/voxel_ko_guy.py` (the Finger Bearer's tools; `--sheet out.png 0,-40,-90 [--face]` draws him without
the game). Entity: `curse/KoGuy`. How he moves: `client/curse/KoGuyRenderer`, worked out every frame. Pictures: `CurseClientTest` (opt-in).

- From the anime: an olive man's body with a cobbled belly and four arms; the long green head with orange drops for eyes; blocks of
  ochre teeth that no lip covers, with tusks; a spotted shell down his back into an abdomen in rings; the purple, ribbed stinger; four
  long lavender wings, torn at the ends.
- Standing there he breathes, his fingers go one after another, his feelers flick, his head tips over all at once, his teeth chatter and
  his wings shiver. Each finger, feeler, wing and ring of his tail is a joint of its own, ready for the fight.
- His abdomen trails behind him. In the show it comes forward between his legs to stab; here it will come over or round him.
- About 55,000 faces to the Finger Bearer's 30,000. What several of them at once cost has not been measured.

### What his fight can use (from the show; not built)
He darts round a closed room off his legs, and bites through metal. Four arms against two. He spits a line of black mucus. He stabs with
his tail when he thinks nobody is looking, and it can be cut off. He talks, mostly about how clever he is.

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
