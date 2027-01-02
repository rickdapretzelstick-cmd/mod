# The first awakening goes wrong (the way to earn the awakening scenes)

The first time a Survival fighter with a full meter presses the Awakening key, it starts, and breaks. That happens once
(`Lessons.broke`). It puts the place of their awakening scene into the Hush (`HushPlaces.call`: one of each in a world, 1000 to
2500 blocks from the spawn, clear of the others) and lays a trail to it (`backfire/Trail`: blue flames only they see, at home at night; in the Hush `hush/Seek` lights the way,
or those flames with `hush.guide` off). After the scene the awakening works. `JJKConfig.sanctums.awakeningLearned` (on) is the switch for
all of it; Creative players awaken as ever. `/jjk backfire` plays the current fighter's at any time.

| Kit | What goes wrong |
|---|---|
| Ryu | The beam comes in gulps and chokes. His pompadour **smokes, and then catches fire**: he can run about slapping at it for six and a half seconds, or put it out in water or rain. It stays burnt for a minute, and he overheats. (User's own idea.) |
| Yuji | **Sukuna gets out: Shibuya Incident bad.** Eight cuts through everything, his shrine in the open taking down all within 34 blocks, and "Open" at the rest. Then Yuji drags him back in, and sees it. (User's own idea.) |
| Gojo | Everything at once: a white screen, and he is on his hands and knees. |
| Yuta | Rika comes, does not know him, and strikes him down (a fifth of his health, never the last of it). |
| Hakari | 7, 7, 7... 6. The lights go out. |
| Miwa | The blade stops halfway out, three pulls, and it goes home by itself. It stays shut a while. |

**Damage heals** (the user's decision): every block Sukuna breaks goes through `Destruction`, so `WorldRestoration` puts it back as it
was, chests with what was in them, `restoration.delayTicks` later. Nothing drops. He kills players and monsters only; animals,
villagers and named mobs are set down unhurt, because they could not come back.

Code: `backfire/` (server), `client/fx/BackfireFx` and `BackfireCamera`, clips `animations/backfire/` from `tools/gen_backfire_anims.py`,
numbers `JJKConfig.backfire`, tests `BackfireTests`.

## What waits at the end of the flames

The **Finger Bearer**, for every fighter (the user's decision). Whoever walks into the detention centre in Survival is taken to a hall of their own
(`docs/FINGER_BEARER.md`, `hush/StarCall.enter`, `bearer/Bout`). Beat it, and the scene plays; that gives the awakening. For Yuji it gets up
again, because it is in his scene; for the others it comes apart. Lose, and nobody dies: they are at the door of the detention centre, and may walk in
again at once. It has to be beaten once as each fighter; leaving the game before the scene is over doesn't undo that.
`sanctums.bearerFight` off: straight to the scene. In Creative the hall is empty; the scenes' own places play them still.

**The nether star** was the stand-in for this and is off (`sanctums.netherStar`). On, it takes any fighter who has learned the awakening
on their tree to all of the above from wherever they are, and brings them home after; it costs one star, given back if they lose.

