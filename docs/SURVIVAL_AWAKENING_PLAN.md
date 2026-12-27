# Survival: "Your first death doesn't kill you"

Status: **the first death and its six scenes are built** (`firstDeath.enabled`, on by default; everyone starts as nobody and survival has no fighter menu). "Learning the rest" is not: it is still only proposed, and the scene gives the whole kit. Agreed with the user: the concept and all six scenes.
Shot by shot, camera and multiplayer: `AWAKENING_SCENES.md`.
Marked *(proposed)*: my own suggestions, not agreed yet.

**The rule everything is measured against: Minecraft stays the game.** No menus to live in, no new dimensions, no forced
events. The old survival system (`archive/survival`) is not coming back.

## The loop

1. You join as nobody: normal Minecraft, no kit.
2. You find a fighter's item (how is still open: no recipes, creative or `/give` only for now) and carry it.
   The first attack that should kill you then doesn't. Time stops, and the item decides who you are. With several on you,
   each has its thought and you pick one; with none it is an ordinary death, and a line says why.
3. Your fighter's biggest moment plays once and saves you.
4. It fades. You keep **one** basic move, and you have seen what you could become.
5. You discover the rest by living moments that feel like them.

It is a world setting. With it off, everyone picks from K with everything unlocked, as now.

## The six items

`firstdeath/Keepsakes.java`. Used up when the scene begins (given back if you leave the game in the middle of it). Each scene
opens with it in their hand, about two seconds long, at negative scene time (`Thought.lead`).

| Item | Fighter | What they do with it |
|---|---|---|
| Blindfold | Gojo | Looks at it, ties it over his eyes; Infinity comes up |
| Cursed Finger | Yuji | Swallows it. Sukuna's marks come up on his face twice, and he fights them down |
| Scratch-Off Ticket | Hakari | Scratches it, likes what he sees, flicks it away in pieces |
| Promise Ring | Yuta | Closes both hands on it and holds it to his chest |
| Comb | Ryu | Does his hair while the blow hangs there; and once more when it is over |
| Worn Katana | Miwa | Bows to it and puts it in her belt |

`firstDeath.itemNeeded` false: any of the six without an item, as before.

## The moment

| Beat | What happens |
|---|---|
| 1. The hit | The blow that would kill you lands. Sound cuts out. The world drains to near-black. |
| 2. The stop | You and the attacker hang there, lit. A heartbeat, nothing else. |
| 3. The thoughts | Six lines float around you. No names, no icons. Look at one and it sharpens; click to choose. |
| 4. The answer | The scene below plays, on the real attacker, in the real place. |
| 5. The return | Colour and sound slam back. Half health, three seconds of safety, one move on your bar. |

### The six scenes

| Thought | Fighter | The scene |
|---|---|---|
| "Don't let it touch me." | Gojo | The blow stops an inch from his face. He walks forward. Infinity pushes the attacker back, step by step, into the wall, and he keeps walking until it is **slowly crushed**, like Hanami. |
| "Hit it back." | Yuji | He steps through the hit and kills with a **Black Flash**. |
| "Bet everything." | Hakari | The reels spin while the blow hangs there. 7... 7... **7. Jackpot.** The hit that should have killed him heals off, and he finishes it to the music. |
| "Don't leave me alone." | Yuta | **Rika is summoned.** She launches the attacker into the air, then slams it into the ground. |
| "Give it all I've got." | Ryu | His ultimate: one enormous beam, straight through it. |
| "Draw." | Miwa | One cut. Nothing happens. She sheathes. Then the attacker **slides apart along the cut, in two halves**, and dies. |

Hakari always hits the Jackpot here. The suspense is real for the player; losing would just be a death screen.

## The cases that would break it

| Case | Answer |
|---|---|
| Fall, lava, drowning, hunger | Ordinary death. The moment needs an attacker, or five of the six scenes have nobody to hit. |
| Creeper | It has already blown up when the hit lands. Put it back for the scene, mid-swell. |
| Skeleton or other ranged attacker | Yuji and Miwa close the distance first. The arrow hangs in the air during the stop. |
| Several attackers | The scene takes the one that landed the blow. The rest are thrown back at the return. |
| Another player landed the blow | They get hit hard and thrown, never killed, never cut in half. |
| Warden, Wither, dragon | A heavy hit, not a kill. Miwa's cut leaves a glowing line instead of two halves. |
| Other players nearby | The world can't stop for them. Only the two of you freeze; others see it happen. 10 seconds to choose (6 if a player hit you), then "Hit it back." |
| Disconnect mid-scene | You wake up alive and unchosen. The next deadly hit starts it again. |
| Hardcore | Works the same, and matters most there. |
| Ryu's beam near your house | It uses the mod's battle damage, which repairs itself. |
| Reduced Flashes on | The Black Flash and beam use their existing calmer versions. |

## Learning the rest *(proposed)*

Rules: one moment, never a count. Locked moves show a one-line hint. When it happens, time slows and the move fires itself.

| Fighter | You keep | Then, for example |
|---|---|---|
| Gojo | Rapid Punches | **Blue**: reel a mob into you with a fishing rod. **Red**: fall to one heart and heal back mid-fight. **Six Eyes**: survive a second deadly hit. **Purple**: Blue and Red on one target at once. **Infinite Void**: hold an enderman's stare in the End. |
| Yuji | Cursed Strikes | **Divergent Fist**: hit the same target twice in a heartbeat. **Black Flash again**: time it yourself this time. **King of Curses**: fall to one heart with a finger eaten. |
| Hakari | Steel balls | **Shutter Doors**: slam a real door on a mob. **Domain**: a lucky piglin trade. **Jackpot again**: spin for it like everyone else. |
| Yuta | His katana slide | **Rika**: a tamed animal dies near you, and she comes back. **Copy**: be hit by another fighter's technique. |
| Ryu | Granite Blast, tap only | **Charged blast**: burn in lava and live. **Full Release**: fight at full heat until it almost kills you. |
| Miwa | Three-hit combo | **Batto Circle**: kill something in total darkness. **Parry**: turn an arrow with your blade. |

**Changing fighter:** die holding a Totem of Undying and the moment plays again. Moves you learned before are kept.

## What exists and what doesn't

| Piece | State |
|---|---|
| Stopping a death | Exists: `ALLOW_DEATH` in `CharacterService` (Hakari's Jackpot already uses it) |
| Remembering who you are and what you know | Exists: persistent player attachments (`ModAttachments`) |
| Black Flash, Rika's launch and downslam, the reels, the Ryu beam | Exist as moves; need a scripted version aimed at one target |
| The world going dark with two lit figures | Close: Miwa's dark (`BattoDark`) |
| The six thoughts | New: a small in-world picker |
| Locked moves and hints | New |
| **The cut in half** | **New, and the hardest part** |

### The cut in half

Draw the dead mob twice, each copy clipped by the plane of the cut, and slide the halves apart along it. Clipping the
triangles as they are drawn, rather than modelling halves, is what would make it work on any mob, including other mods'.
The cut faces are filled with one flat colour and a bright edge: clean and stylised, no gore.

Order: a zombie first, then odd shapes (spider, slime, ghast), then mobs wearing armour or carrying items.
If clipping doesn't work on some mob, that mob gets the glowing line and falls, never a broken model.

## Build order

1. **The moment with Yuji only.** Freeze, thoughts, Black Flash, return. If this doesn't give chills, stop here.
2. **Miwa's cut.** The riskiest piece, and the best clip for a video.
3. Yuta, Ryu, Hakari, Gojo.
4. Locked moves and hints, with Gojo's path as the first full one.
5. The other paths, the totem, server options.

Each step ships with gametests (no double trigger, no lost items, disconnects, player attackers, bosses) and photo bursts
to look at.
