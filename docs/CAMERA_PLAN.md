# Camera plan: every ability (built)

Limits: `client/camera/CameraLimits`. Tiers 1 and 2: `client/fx/CameraWork`. Tier 3: `client/fx/MoveCamera`,
`BlackFlashCamera`, `MiwaCamera`. Measured by `CameraWorkClientTest` (every move, every frame).

Goal: each move looks better through the player's own screen, without costing them a combo or making anyone feel sick.

## What existed before
- `CameraDirector` decides who owns the view. Full camera shots exist for: domain clash, beam clash, a lethal Black Flash,
  and Miwa's Batto Rush, Perfect Draw and ultimate.
- `ScreenEffects` gives shake and zoom kicks. They are uneven: Miwa has 48 of them in code, Ryu 1, Yuta 4.
- Shake turns the view by up to 5 degrees sideways, 4 up and down and 3 of tilt at full strength (more when hits stack).
- Settings: Reduced Camera Motion, Reduced Shake, shake strength, zoom effects on/off.

## The rules
1. **Aim is never taken.** In tiers 1 and 2 the crosshair stays exactly where the player put it: only zoom, distance and a
   slight tilt move. Tier 3 may take the view, and hands it back facing the target.
2. **No camera shot while a combo can go on.** Tier 3 needs a confirmed hit AND a target who can't act AND an attacker who
   can't either. If the move can be followed up, it is tier 2 at most.
3. **One mover at a time.** A new effect replaces a weaker one. Nothing adds up: today stacked hits do.
4. **Limits.**

   | | Tier 1: every hit | Tier 2: skills | Tier 3: ultimates, finishers |
   |---|---|---|---|
   | Zoom | up to 2% | up to 6% | free inside the shot |
   | Tilt | none | up to 1.5 degrees | up to 4 degrees |
   | Shake | up to 0.4 degrees, 3 ticks | up to 1.2 degrees, 8 ticks | up to 2 degrees, 12 ticks |
   | Turning speed | none | none | up to 120 degrees a second, or a hard cut |
   | Length | 3 ticks | the move itself | up to 2 s, the ultimate walk excepted |

5. **Cuts over swings.** A clean cut makes people less sick than a fast pan. Inside a shot the target stays near the middle.
6. **A budget.** At most one tier 3 shot every 8 seconds for each player; past that the move plays its tier 2 version.
7. **Hurt means free.** Being hit, dying or losing the target gives the view back at once.
8. **Your screen only.** The victim gets tier 1 or 2, except in a finisher. Bystanders get distance-faded shake only.
9. **Settings.** Reduced Camera Motion: no tilt, no zoom, tier 3 becomes one still shot or nothing. One new setting,
   *Camera Work* (Full / Subtle / Off): Subtle turns tier 3 into tier 2.

## The vocabulary
- **Nudge**: a zoom kick of 1 to 2% on contact (tier 1).
- **Draw-in**: the view closes slowly while charging, and snaps out on release (tier 2).
- **Lean**: a slight tilt into a sideways swing or dash (tier 2).
- **Pull-back**: the camera sits further back so a big effect fits the screen (tier 2, third person only).
- **Lead**: on a homing rush the camera lags a little, then catches up as they arrive (tier 2, third person only).
- **Shot**: a placed camera with cuts (tier 3).

## Every ability
M1 chains, for everyone: hits 1 to 3 a nudge of 1%; the last hit 2% with the short shake. Dashes: a lean of 1 degree.
Blocks and parries: a perfect parry gets a draw-in of 3% for its freeze.

| Character | Move | Tier | Camera |
|---|---|---|---|
| Gojo | Lapse Blue / MAX | 2 | pull-back while it drags; MAX further, for as long as it is steered |
| | Reversal Red / MAX | 2 | draw-in on the charge, snap out on the shot |
| | Rapid Punches | 1 | one slow draw-in over the barrage instead of a kick for each punch; the finisher 2 |
| | Twofold Kick | 2 | lean one way, then the other |
| | Hollow Purple | 3 | shot over the shoulder as the two meet; view back **before** he aims and fires |
| | Limitless travel | 1 | a zoom blink on arrival, no movement between |
| | Infinite Void, Six Eyes | 3 | as the domain and awakening shots are now, held to the limits |
| Hakari | Reserve Balls, Lucky Volley | 1 | nudge for each throw, half strength on the volley |
| | Shutter Doors | 2 | a sharp 4% draw-in as they shut |
| | Rough Energy, Overwhelming Luck | 2 | shake on the last hit only |
| | Fever Breaker | 2 | draw-in, then out on the drop |
| | Lucky Rushdown, Energy Surge | 2 | lead |
| | Door Guard, Rhythm | 1 | nudge on the catch, a small pulse on the beat |
| | Idle Death Gamble, Jackpot | 3 | the existing panels, plus one shot on the win |
| Yuji | Cursed Strikes, Divergent Fist | 2 | nudge on the fist, a second stronger one on the delayed burst |
| | Crushing Blow, Manji Kick | 2 | lean into the turn, shake on the slam |
| | Combat Instincts | 1 | draw-in on a dodge |
| | Black Flash | 2 / 3 | normal: hard zoom snap; lethal: the existing shot |
| King of Curses | Dismantle, Cleave | 2 | lean along the cut |
| | Rush | 2 | lead |
| | Open | 3 | low shot as the flame is drawn; view back **before** he aims |
| | Malevolent Shrine | 3 | wide shot as the shrine rises |
| Yuta | Severing Path, Resolute Slash | 2 | lean along each cut |
| | Outburst | 2 | draw-in while held, out on the swing |
| | Second Wind | 1 | nudge |
| | Rika's Smash, Launch, Haymaker, Slam, Downslam | 2 | pull-back so she fits, shake on the hit |
| | Rika Throw | 2 | the finisher 3: follows the body |
| | Elbow Rush | 2 | lead |
| | Energy Ripple | 2 | pull-back |
| | Copy, Copy Wheel | none | the player is choosing: hold still |
| | True Love Beam | 3 | side shot as Rika's jaws open; view back a second before it fires |
| | True Love, Authentic Mutual Love | 3 | awakening and domain shots |
| Ryu | Granite Blast | 2 | draw-in while held, snap out on the shot |
| | Unsatisfied | 2 | nudge on the three blows, shake on the back clash |
| | Second Helping | 2 | lead on the way in, a 1.5 degree lean with the wheel, a hard drop of 4% on the heel. **Never** turning with the spin |
| | Appetizer | 2 | nudges, then a pull-back for the ray |
| | Restyle | 1 | slow draw-in |
| | What are you after?, I had no idea... | 2 / 3 | 3 only once the exchange has locked both |
| | This is what dessert is like! | 3 | side shot on the flurry, both locked |
| | You weren't invited. | 2 | draw-in while held, lead, snap |
| | Every Last Drop | 3 | low front shot on the charge, pull-back while it pours; the player keeps the aim |
| Miwa | Three-Beat, Crosscut Pursuit | 2 | lean along each cut |
| | Piercing Advance, Iai Step | 2 | lead / lean |
| | Batto Circle, the darkness | none | the view holds dead still: reading movement in the dark is the game |
| | Rising Moon | 2 | a small upward drift of the zoom |
| | Batto Rush, Perfect Draw, the ultimate | 3 | as they are, held to the limits |
| Cursed tools | light tools | 1 / 2 | nudges and leans; the heavy axe shakes on its last hit |
| | rifle | none | zoom is the scope's; recoil only |

## Order of work
1. **The limits first**: one place that caps shake, tilt and zoom and stops them stacking. This alone calms what exists.
2. **Tier 1 for everyone** (small, safe, evens the characters out).
3. **Tier 2**, one character at a time, Ryu first: he has the least today.
4. **Tier 3**: Hollow Purple, Open, True Love Beam, Every Last Drop, dessert.
5. The *Camera Work* setting goes in with step 1.

## How it gets checked
- A test that plays every move and records the view each frame: it fails if anything passes the limits table, or if the
  crosshair moves in tier 1 or 2.
- A combo test: every combo that connects now still connects with the camera work on.
- Photo bursts for how it looks. How it *feels* needs people: two or three friends, ten minutes each, asked about nausea.

## Decided
1. Finishers in a fight of three or more skip the shot and keep the small camera work.
2. Camera Work starts on Full; a line in chat says once, on the first join, where to turn it down.
