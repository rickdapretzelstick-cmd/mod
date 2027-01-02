# The first awakening goes wrong (the way to earn the awakening scenes)

The first time a Survival fighter with a full meter presses the Awakening key, it starts, and breaks. That happens once
(`Lessons.broke`). It puts the place of their awakening scene into the Hush (`HushPlaces.call`: one of each in a world, 1000 to
2500 blocks from the spawn, clear of the others) and lays a trail to it (`backfire/Trail`: blue flames only they see, always in the
Hush, in the overworld at night). After the scene the awakening works. `JJKConfig.sanctums.awakeningLearned` (on) is the switch for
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

## The nether star (a stand-in)

Until there is a proper way to earn it, a fighter who uses a **nether star** is taken to their awakening scene in the Hush,
goes through it, and is brought back to where they stood (`hush/StarCall`, `sanctums.netherStar`). It uses up one star in
Survival, given back if they can't be taken there; it isn't possible in a fight, or while somebody else is in that scene.
Leaving the game half way brings them home when they come back. Yuji has the Finger Bearer to beat first
(`docs/FINGER_BEARER.md`, `sanctums.bearerFight`).
