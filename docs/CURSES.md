# The curses

Curses from the show, each sculpted to stand beside the Finger Bearer. They are to live in the Hush, and the trees' insight
(docs/SKILL_TREE.md) is to come from them. One at a time: first how it looks, and only once the owner has said yes, its fight.

| Curse | In the show | State |
|---|---|---|
| **Ko-Guy**, the grasshopper | Season 2, episode 8: Yuji's first fight in Shibuya | Sculpted, and alive where he stands. **Waiting for a yes on his look. No fight yet.** |
| Fly Heads | Small pests in swarms | To do |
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
