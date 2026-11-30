# Kasumi Miwa: plan

> **Superseded for the kit:** the final base kit (one stance with branches, nothing automatic, no Awakening yet) is
> in [`MIWA_KIT_PROMPT.md`](MIWA_KIT_PROMPT.md). This file keeps the background and the first ideas.

The sixth character, designed freely (the user gave full creative freedom). Original sounds from the start, no
Jujutsu Shenanigans audio. The plan, written before the code.

## Who she is in play

**Kasumi Miwa: Quick Draw.** A Kyoto second-year with no innate technique, only New Shadow Style: a stance, a
sheathed katana and the fastest draw in the school.

Everyone else in the roster is about pressure and spectacle; Miwa is about **space and patience**:

- You plant your feet, draw a circle, and **anything that crosses it gets cut** before it can touch you.
- Walk out of your stance and the circle breaks.
- She wins by reading the opponent and punishing their approach.
- Against domains she doesn't clash: her **Simple Domain** shields her (and whoever stands in it with her) from the
  sure-hit, like the moment she ran in to shield Maki from Malevolent Shrine.

Her moves are built on one idea: **the cut lands a beat after the draw.**

- **The draw:** a white flash, a thin line hanging in the air.
- **The cut:** a crisp slash a few ticks later. It catches up with whatever was on the line.

Every move uses that rhythm, so she has a recognisable feel of her own.

## The kit

Health 100, cursed energy 100. Her katana is out while she fights; it's sheathed at her hip between draws.

| Key | Base | Resolve (awakened) |
|---|---|---|
| M1 | Katana combo (fast, light) | same, a little faster |
| 1 | **Batto: Quick Draw** | **Batto: Flash Step** |
| 2 | **Simple Domain** (hold) | **Simple Domain: Resolve** (hold) |
| 3 | **Counter Stance** | **Counter Stance** |
| 4 | **Sheath Flurry** | **Final Draw** |
| R | **Iai Step** | **Iai Step** |
| G | **Resolve** (Awakening) · or Simple Domain shield when a domain opens near her | — |

**Base moves:**
- **1 · Batto: Quick Draw** (8 s). She drops into a draw for a beat. Hold to charge, up to 1 second. Then she blinks
  forward up to 6 blocks (9 when fully charged) through everything in a line. The line hangs for 4 ticks, then the
  cut lands on everyone it crossed (7 damage, 11 charged). Blockable.
- **2 · Simple Domain** (hold, up to 6 s, drains energy). She plants her stance, and a circle 2.2 blocks across
  (canon: 2.21 m) etches into the ground.
  - Anyone who steps into it, and every projectile that crosses it, is **cut automatically** by a quick draw:
    5 damage and a short stagger, one cut per target every half second.
  - While it's up she can't move. Jumping or moving out breaks it.
  - Domains' sure-hit can't touch anyone inside the circle.
  - Letting go early refunds part of the cooldown.
- **3 · Counter Stance** (10 s). Half a second with her hand on the hilt. If a melee hit or projectile comes in, she
  isn't hit. She steps aside and draws: an unblockable cut (9) and a stagger. If nothing comes, a short recovery.
- **4 · Sheath Flurry** (14 s). Three quick draws in a row, each a short dash and a slash (3, 3, 5, the last knocking
  back), ending with the sword sheathed with a crisp click. That click is when the last cut lands.
- **R · Iai Step** (5 s). A short, fast sidestep in your movement direction (4 blocks), dodging melee, leaving an
  afterimage. It sets up Quick Draw.

**Resolve (awakening, 50 s).** Her canon moment: everyone calls her useless, and she stands her ground against the
King of Curses anyway.
- **1 · Batto: Flash Step:** the Quick Draw chains, cutting up to 4 enemies one after another, blinking between them.
- **2 · Simple Domain: Resolve:** twice the radius (4.4 blocks). She can shuffle at a crawl without breaking it.
  Every auto-cut refills a little energy.
- **4 · Final Draw:** her one perfect draw. A long, still stance with the world draining to grey. Then a single draw
  across a 10-block line, an impact frame, the screen split by a white line, and one massive delayed cut (20).

**Against domains:** if someone opens a domain near her while her meter is full, G doesn't start a clash. It raises
an instant Simple Domain that shields her for the domain's sure-hit window, 8 seconds.

**Vanilla mode (utility kit):**
- **R · Woodcutter's Draw:** one draw fells the tree trunk you look at (up to 12 logs), dropping the logs.
- **G · Simple Domain: Camp:** a circle on the ground for 30 s. Hostile mobs that cross it are cut and pushed out,
  and arrows aimed in are cut from the air: a safe spot to stand.

## Look and sound

- **Visual signature:** a white, thin, hard-edged cut line that hangs in the air, then snaps; pale blue-white steel
  glints; the Simple Domain circle etched on the ground as a ring of fine lines and runes, with dust kicked up at its
  edge when something crosses.
- **Impacts:** the new impact kit in a steel palette for cuts. The Final Draw gets the full treatment: impact frame,
  hit-stop, screen line.
- **Sounds:** all synthesised, from a new generator:
  - the draw: a bright "shing" with a ring;
  - the cut: a crisp slice with a low thump;
  - the sheath: a "chin" click;
  - the Simple Domain: a low hum with a tick of steel;
  - the Final Draw: silence, then one enormous crack.
- **Character:** a portrait and ability icons from the existing generators. Her animations come from the player rig's
  authoring kit, with stances that hold a draw, read cleanly and snap.

## How it's built

- **Server:** `dev.rick.jjk.miwa`:
  - `MiwaCharacter`, `MiwaCombat`;
  - one class per move;
  - `SimpleDomains` (circles, auto-cut, the sure-hit shield, hooked into `DomainManager`'s sure-hit check);
  - her utility kit;
  - config under `miwa`.
- **Client:** `MiwaFx` (cut lines, the circle, flashes), HUD entries, icons and portrait.
- **Animations:** her clips in `animations/miwa/`, from a generator.
- **Sounds:** `tools/gen_miwa_sounds.py`.
- **Tests:**
  - Quick Draw cuts what's on its line, and only after the delay;
  - Simple Domain cuts an entrant and breaks when she moves;
  - a domain's sure-hit doesn't touch someone inside her circle;
  - Counter Stance answers a hit;
  - the utility kit fells a trunk;
  - a recording of each move, looked at frame by frame.

**Built in two stages:**
1. The base kit, playable end to end.
2. Resolve, the domain shield, and the utility kit.
