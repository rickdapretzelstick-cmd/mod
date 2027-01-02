# The tree

A new Survival fighter has moves 1 and 2, M1s, dash and block. Everything else they learn on their tree (**J**), built of the same cubes as
their HUD. Hold a button down to learn it. The tabs (or the left and right arrow keys) turn to the other
fighters' trees. How far you got is kept for each of them; you learn on the one you are, and in Creative on any, without becoming them.

## Insight
Beating a **kind** of foe for the first time as that fighter gives insight. Each kind counts once, so there is nothing to farm.

| Foe | Insight |
|---|---|
| A hostile mob | 1 |
| One with 40 health or more (an enderman) | 2 |
| One with 80 or more (the big bosses) | 4 |
| Another fighter, once for each of the seven | 3 |

Animals, and what Mahito makes, give nothing. **For now these are Minecraft's own monsters, as the Hush has no curses yet.** Curses count
by themselves once there are any (`Trees.kind`, `Trees.worth`).

## What it costs
A move 4, a twist 2, the awakening 6 and only once 3, 4 and R are learned: 18 to the awakening, 22 to 28 for all of it.
**A Black Flash is always an upgrade:** never there from the start, never the first thing to learn, and no finisher is one before that.

| | Starts with | To learn | Twists |
|---|---|---|---|
| Gojo | Lapse Blue, Reversal Red | Rapid Punches, Twofold Kick, Limitless | Black Flash (only a finisher, so straight after Rapid Punches), Face Grater, Point Blank |
| Hakari | Reserve Balls, Shutter Doors | Rough Energy, Fever Breaker, Door Guard | Balls and Doors, Fever Crush |
| Yuji | Cursed Strikes, Crushing Blow | Divergent Fist, Manji Kick, Combat Instincts | Black Flash, then Chain; Throw |
| Yuta | Severing Path, Resolute Slash | Outburst, Second Wind, Rika | Veilstep, Last Stage, Feint, Pummel, then Black Flash |
| Ryu | Granite Blast, Unsatisfied | Second Helping, Appetizer, Restyle | Full Charge, Looping Shot |
| Miwa | Three-Beat, Evening Moon | Piercing Advance, Crosscut Pursuit, Batto Circle | Rising Moon, Batto Rush |
| Mahito | what is made of him (2 and R) | nothing until the rest is made | |

What an awakened fighter does comes whole with the awakening. That goes as before: the first one breaks, and the flames lead to the scene.
The nether star does nothing until the awakening is learned.

## Who has one
- Whoever becomes a fighter by a first death. It starts again with a new first death.
- **Fighters from before this, and those made by command or from the menu, have everything.**
- In **Creative** anything on the tree is free, in any order, with whatever comes before it; it stays in Survival. **Start over** (on the
  screen, Creative only) goes back to two moves.
- `tree.enabled` in the config turns it off. Operators: `/jjk tree start [insight]`, `/jjk tree insight <n>`, `/jjk tree all`.

## Ryu
Only Restyle cools him, so until he has it he cools by himself (`tree.ryuCoolPerSecond`, 5 a second).

## The code
`progression/tree/Trees.java` is every tree and every rule; `client/tree/TreeScreen.java` draws it with the HUD's `Vox`. A move that isn't
learned is refused in `AbilityCaster.input` and left off the HUD in `buildSync`; twists are asked for through `Mastery.unlocked`.
Tests: `TreeTests`; `TreeClientTest` (opt-in) plays it by hand and takes pictures.

## Still open
- The Finger Bearer is balanced for Yuji's base kit, and he comes to it with all his moves, but perhaps without Black Flash, which is a twist.
- When the nether star goes, the way to the Finger Bearer has to move to the end of the flames.
- Curses in the Hush, and whether the numbers feel right: nobody has played this yet.
