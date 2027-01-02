# Jogo, Hanami and Dagon

What there is to go after once a fighter has awakened. For every fighter; none is needed for any of them.

| Who | Where (the Hush, 800-1700 blocks out) | From | Health | Domain |
|---|---|---|---|---|
| Jogo | The Road by the Lake (`lakeside_road`) | Season 1, episode 7 | 480 | Coffin of the Iron Mountain |
| Hanami | The Wood behind Jujutsu High (`jujutsu_forest`) | Season 1, episodes 18 to 20 | 560 | Ceremonial Sea of Light (never shown: ours) |
| Dagon | Shibuya Station, where the Inokashira Line comes in (`shibuya_station`) | Season 2, episodes 14 and 15 | 620 | Horizon of the Captivating Skandha |

- **When.** Nobody is led there, and nothing is there, until the fighter has awakened (`Lessons.learned`); then one after the other. Whoever comes along may fight. Creative: `/summon jjk:jogo`, `/jjk place lakeside_road`.
- **What for.** A heart more for good for everybody within 48 blocks, once for each of the three, whoever they are by then (`disaster/Spoils`); and insight for who strikes last.

**The fight** (`disaster/Disaster`, `Act`, `Hazard`). None of them comes running. Each stands there, sure of itself, and sends things; the way to it is through those.

- The first time you ever see one the camera goes up it from its feet to its face. Only then.
- Everything is announced on the ground where it will be (`Hazard`, `mark`), for as long as its `wait`. Rings and low lines can be jumped, everything can be blocked.
- **Phases** by health: it plays (above 67%), it means it (67%), all it has (26%). Each begins with a rage that throws you back. At 48% it opens its domain, once.
- **Openings.** After a beam, the sky falling, or losing its domain it is `SPENT` for some seconds: head down, and hurt 1.4 times as much. Anything that holds it is shaken off after 14 ticks otherwise, so that nobody can keep it standing.
- **In the domain** there is a sure hit every so often (half behind a guard). Take 9% of its health in there, or beat it with a domain of your own, and it is gone.
- The Hush gives its colours back for as long as one of them is awake near you (`client/hush/HushLook`), and they have their own from the first.
- It never does the same thing twice running, and moving or talking is rest enough (`DisasterTests` lets each fight by itself and holds it to that).
- At nothing it kneels, and then goes: to embers, petals or water.

**What each does** (the show's): Jogo: volcano cones under you, ember insects, fire from his palms, a stream, Maximum: Meteor. Hanami: roots in lines and walls, wooden balls, cursed buds, the field of flowers, the cannon at its shoulder. Dagon: shikigami fish in swarms, waves, pillars of water, a jet, and the dive.

**How they are made.** `tools/disaster_body.py` is the body they share, `tools/voxel_jogo.py`, `voxel_hanami.py`, `voxel_dagon.py` each of them (`--sheet out.png 0,-40`); `tools/disaster_moves.py` how they move; `client/disaster/DisasterRenderer` what goes on by itself (breath, looks, hair, steam), `DisasterFx` what they send, `client/render/DisasterRooms` the inside of the domains. Sounds and music: `tools/gen_disaster_sounds.py` (CC0 recordings). The places: `tools/gen_disaster_lairs.py`.

`disasters` in the config: health of each, damage, domains on or off and how long, hearts.
