# Jujutsu — Gojo Satoru, Kinji Hakari, Yuji Itadori, Yuta Okkotsu, Ryu Ishigori and Kasumi Miwa

Fabric mod for **Minecraft 26.3** (Java 25, Fabric API). Install the jar plus Fabric API. The latest build is
[`release/jujutsu-0.17.0.jar`](release/jujutsu-0.17.0.jar). What is in each version: [`CHANGELOG.md`](CHANGELOG.md).


## The guide book

**Sorcerer's Guide**: a book and a lump of coal (or charcoal); the recipe is known from the start. How to become a fighter, every
fighter's moves with the keys *you* have set, the Hush, awakenings, domains and cursed tools. Tabs, links, the arrow keys and the
scroll wheel turn it, and it opens where it was shut. The text is `assets/jjk/guide/guide.json`; the book, its faces and its
model come from `tools/gen_guide_assets.py`. When a move changes, change its line there too.

## Controls

The Jujutsu Shenanigans PC layout. In combat mode 1-4, Q and F belong to the mod (the hotbar, drop and offhand swap on
those keys are held back); Vanilla Minecraft mode gives them back. Everything can be rebound in Controls.

| Key | Base Gojo | Six Eyes (awakened) |
|---|---|---|
| Left click | M1 chain · hold to run the whole chain (there is no heavy; always the M1 in combat mode, whatever you hold; it never mines) | same |
| 1 | Lapse Blue | **Lapse Blue MAX** (hold to steer) |
| 2 | Reversal Red | **Reversal Red MAX** |
| 3 | Rapid Punches | **Hollow Purple** |
| 4 | Twofold Kick | **Infinite Void** |
| R | Limitless (Special) | Limitless |
| G | **Awakening** (meter full) · the domain counter | counter |
| F | Block (hold; tap early = parry) | same |
| Q | Dash · ragdoll escape while ragdolled | same |
| W W | Sprint (Minecraft's double tap) | same |
| Space | Jump | same |
| *(unbound)* | Combat / Vanilla Minecraft mode | same |

Melee variations: click in the air near a foe for an air combo (you snap level with them and both hang in the air a
second, each swing another, the last a downslam; any move ends it; otherwise air swings fall as usual), hold jump on the
4th hit for an uppercut, click while sprinting for a lunge, look down at a knocked-down enemy for a stomp.

### Satoru Gojo — Honored One

Tuned after the [Jujutsu Shenanigans wiki](https://jujutsu-shenanigans.fandom.com/wiki/Honored_One) (the `gojo`,
`red`, `maxBlue`, `maxRed` and `purple` config sections).

- **Lapse Blue** (13s): only usable with someone in the crosshair within 35 studs who isn't blocking. The vacuum always
  opens at the same spot, right in front of Gojo at kick distance, pulls them into it (5) and holds them there — he gains
  melee i-frames — and he follows with an unblockable kick (7.5). Blocking during the wind-up stops the pull.
- **Reversal Red** (20s): a short wind-up, then an orb that flies 40 studs and bursts in a 15-stud blast (12.5; half,
  with no knockback and never fatal, through a guard). Limitless during the wind-up: he teleports behind the target and
  fires it point-blank while upside down.
- **Rapid Punches** (15s): a spinning kick locks a nearby enemy (it can't catch a ragdoll); bullet i-frames, 15 punches,
  3 heavy punches, then a final blow that ragdolls them — nearly twice as far if they had just got up. Limitless right
  after it lands is **Face Grater**: he appears before them, drags them along the floor and tosses them (10.2).
- **Twofold Kick** (18s): a rising kick (a guard stops the rest); melee i-frames and an unblockable second kick that
  bounces them higher.
- **Limitless** (Special, 15s, 6% of the meter in the base kit): hand up, the glass shatters, and he is right in front
  of the target under the crosshair; turn the camera during the wind-up to choose where around them. Airborne target:
  he appears over them and kicks them to the floor (8).
- **The first time goes wrong** (every fighter, Survival): the first G on a full meter starts the awakening, and it breaks, each
  fighter's in its own way: Ryu's pompadour catches fire, Sukuna gets out of Yuji and levels everything round him (it all mends
  itself later). The Hush then leads them (name, distance, lights) to the Eishu Detention Centre, where the Finger Bearer waits in a hall of each player's own; beat it, and that fighter's awakening
  scene plays; after it, G works as below.
  `/jjk backfire` replays it. See `docs/AWAKENING_BACKFIRES.md`.
- **Six Eyes** (G on a full meter): the blindfold comes off, 25% health back, 60 seconds of Awakening.
  **0.2 Domain**: press R during the Awakening sequence. Infinite Void for two tenths of a second — every enemy in a wide
  range is overloaded for 7 seconds — then a three-phase rush (7×5, 6×20, 65) with i-frames during each run. Two
  targets held at the end are both finished. Afterwards he is burnt out: base kit, all on cooldown except Limitless.
- **Lapse Blue MAX** (17s): a steerable vortex (hold to guide it; walk or hang in the air meanwhile), 20 ticks of 2.2.
  If it kills someone it lingers and keeps pulling everyone else in at half damage.
- **Reversal Red MAX** (10s): a little over a second of charge, then a piercing orb for 100 studs, 30 falling to 7 with
  distance. Airborne: he hovers and aims freely. Limitless during the charge (free): it rebounds to him — a target it
  caught is pulled in for a Black Flash (10), an empty return hits Gojo (15).
- **Unlimited Purple**: Red MAX into the orb Lapse Blue MAX left behind after a kill. Three seconds later it erases
  everything within 48 blocks (three times its old 16: the dome, the damage, the knockback and the crater all follow
  that one radius; 50-100 by distance) and drains the whole Awakening. The crater is carved outward over a few ticks
  within the per-tick block budget. It plays like the JJS GIF:
  1. A black impact frame as Red tears into the orb, magenta flares streaking across the view, and the world lit magenta.
  2. The orb's dark-blue ink turns magenta around a swelling white-hot core. Lightning crackles out across the whole
     blast radius, and a pink dome marks what it will erase.
  3. A dark shell collapses in onto the core.
  4. The detonation whites out everything near it, then pink sparkles drift up out of the crater.
- **Hollow Purple** (40s): Blue and Red combine and it rushes forward about three seconds in (70, unblockable, erases
  blocks); airborne he hovers with free aim. Blue crackles with lightning in one hand while red wind whips round
  the Red in the other. As they meet, magenta lightning lashes out, and the mass (a white-hot core in a ragged ring
  of dark magenta) is held, then fired.
- **Infinite Void** (4 while awakened, 120s): the domain below, 14 seconds; everyone caught is stunned until it ends.
- **Finishers** (under 20% health): Lapse Blue crushes them in rubble, Red shatters them, Rapid Punches ends in a Black
  Flash, Twofold Kick holds them up for a point-blank Red.

**Infinite Void** builds a real, sealed dome of blocks (walls, ceiling, floor and underground shell) around the fight for
14 seconds. Everything it replaces (including chest contents, block states, waterlogging) is saved to disk first and
restored exactly afterwards. The barrier can't be mined, blown up or pushed. If the server stops or crashes mid-domain,
the world is restored on the next start.

## Characters

Press **K** (or pause menu → *JJK Settings* → *Choose Character...*) to open the character select screen and click a
card. Every registered character gets a card from its own name, title, description, theme and portrait, so adding a
character never touches the screen. Switching only works from a neutral state: not mid-attack or mid-cast, not
awakened or in Jackpot, not in or near a domain or clash, not stunned, and not hit in the last few seconds. The old
kit's techniques, toggles and states are cleared and the new moveset, HUD icons and theme load at once.

| Key | Gojo (Honored One) | Hakari (Restless Gambler) | Hakari in Jackpot | Yuji (Vessel) | King of Curses |
|---|---|---|---|---|---|
| 1 | Lapse Blue | Reserve Balls | Lucky Volley | Cursed Strikes | Dismantle |
| 2 | Reversal Red | Shutter Doors | Lucky Rushdown | Crushing Blow | Open |
| 3 | Rapid Punches | Rough Energy | Overwhelming Luck | Divergent Fist | Rush |
| 4 | Twofold Kick | Fever Breaker | Energy Surge | Manji Kick | Malevolent Shrine |
| R (Special) | Limitless | Door Guard (hold) | Rhythm | Combat Instincts | Cleave |
| G | Awakening (Six Eyes) | Idle Death Gamble | — | Awakening (King of Curses) | counter |

Yuta has four movesets: his own and Rika's, each in base and awakened form. R with Rika out switches between his and
hers.

| Key | Yuta (Cursed Partners) | Rika | True Love (awakened) | Awakened Rika |
|---|---|---|---|---|
| 1 | Severing Path | Rika Smash | Elbow Rush | Rika Downslam |
| 2 | Resolute Slash | Rika Launch | Copy | Rika Slam |
| 3 | Outburst (hold) | Rika Haymaker | Energy Ripple | True Love Beam |
| 4 | Second Wind | — | Authentic Mutual Love | Rika Throw |
| R (Special) | Rika | Rika (back to Yuta) | Rika | Rika (back to Yuta) |
| G | Awakening (True Love) | True Love | Copy Wheel | Copy Wheel |

Ryu has his base kit and Decadence, the awakened kit Every Last Drop can give him.

| Key | Ryu (True Cannon) | Decadence (awakened) |
|---|---|---|
| 1 | Granite Blast (hold) | "What are you after?" |
| 2 | Unsatisfied | "I had no idea..." |
| 3 | Second Helping | "This is what dessert is like!" |
| 4 | Appetizer | "You weren't invited." (hold) |
| R (Special) | Restyle | Restyle |
| G | Every Last Drop | — |

![Hakari](docs/screenshots/hakari_showcase.png)
![Idle Death Gamble opening](docs/screenshots/hakari_idg_cutin.png)
![The rush](docs/screenshots/hakari_idg_rush.png)
![Idle Death Gamble](docs/screenshots/hakari_idg_interior.png)

### Kinji Hakari — Restless Gambler

Tuned after the [Jujutsu Shenanigans wiki](https://jujutsu-shenanigans.fandom.com/wiki/Restless_Gambler): the wiki's
cooldowns and durations, its studs as blocks (about 3.6 studs to a block), all in the `hakari` section of the config.

- **Reserve Balls** (12s): one steel ball flicked about 65 studs, ricocheting off surfaces while it has distance left
  (much further inside his domain). It stuns whoever it hits, or ragdolls them if it hit within 15 studs.
  *Shutter Doors during the wind-up*: the doors manifest where the ball lands and bounce a target it stunned.
- **Shutter Doors** (15s): two grey doors flash into being, drop flat onto the floor either side of the target from up to
  25 studs away and slide shut under them (Door Guard's double door and Fever Breaker's are the ones that stand up). The target is stunned and Hakari's melee chain jumps to its 3rd hit. Doors that catch nobody
  linger for 7 seconds: jump on them to bounce high (they shatter), and a ragdolled enemy falling on them bounces three
  times, taking damage each time.
- **Rough Energy** (14s): a long wind-up, then an unblockable punch that sends them flying. *In the air*: a short
  hover with the knees drawn up, then a two-footed stomp that throws the ground up in whole blocks (farther from
  higher up; they are restored like all battle damage) and whose shockwave launches everyone around upward. *From higher than a jump*: the stomp is
  unblockable and does double damage.
- **Fever Breaker** (23s): a reaching kick suspends the target in front of two shutter doors, then a dropkick launches
  them wherever Hakari is facing. *Fever Crush* (Shutter Doors during the wind-up): the doors clamp them while he
  raises his foot, and an unblockable axe kick crushes them. On a ragdolled target the axe kick does double damage and
  shatters the doors, unless he looks slightly away from them to keep them standing.
- **Door Guard** (Special, hold; 16s): a melee hit in the first 0.6s is answered with a punch through the doors that
  repels the attacker. A bullet (projectile) only shatters the doors.
- **Idle Death Gamble** (full Awakening meter; 80s, heals 15% on cast, invincible through the hand sign), presented
  the way Jujutsu Shenanigans does it:
  - **The opening**: a white slash cuts across the screen and opens into a teal band patterned with double helices,
    Hakari's close-up in it and "DOMAIN" / "EXPANSION" on its edges. White smoke bursts off him, white floods out over
    the ground from his feet with ink splashing along its edge (the real domain building), and everything goes white as
    it seals. Everyone inside then rushes through a tunnel of train cars with black speed lines, until the cars
    tumble away.
  - **The room**: endless glowing white. Floor, walls and ceiling are the same flat, self-lit white, with no shading,
    no ambient occlusion and no shadows, and the view blooms white at its edges, so there is no depth to judge by. Only
    the train-car kiosks standing about the floor, and the people in it, stand out. The giant red seven-segment
    counters and a winding train appear for each Riichi.
  - **The rules** stay on screen for everyone inside, their colour cycling: how to reach a Riichi, the pity jackpot and
    the odd/even bonuses top left, the scenarios top right. Everyone caught is frozen in place while they appear; the
    sure-hit does no damage.
  - **Visual moves**: using Reserve Balls or Shutter Doors (the two combined count twice), landing Fever Breaker's
    dropkick, Fever Crush, or a successful Door Guard. Two of them start a **Riichi**.
  - **Riichi**: Transit Card (one star) or Travel Emergency (two stars, better odds). A cut-in plays, the first two
    reels lock and the third spins down.
  - **Four attempts**: a miss goes back to spinning. The fourth scenario is a guaranteed **pity jackpot** with half
    the usual Jackpot time, as long as someone was caught in the domain; without one the domain breaks after it.
  - **Bonuses**: an odd jackpot number gives the next domain better odds, and an even one makes its Riichi scenarios
    play twice as fast. Both are lost on death.
  - **Renewal**: inside the domain, pressing Reserve Balls again within 8 seconds of a ball landing rewinds to that
    moment. Everyone goes back where they stood, and any damage Hakari took since is undone.
- **Jackpot** (100s, or 50s after a pity jackpot): infinite cursed energy, and a Reverse Cursed Technique that runs on
  its own. He is essentially immortal: every hit he survives is healed instantly, back to full; only a single blow
  big enough to kill him from full health ends him. Damage still drains the Jackpot meter (empty after 3.33 times his
  max health). Surviving to the end refunds 40% of the Awakening meter, and 25% more for each Jackpot in a row. Missing
  a jackpot or dying resets that. The kit becomes:
  - **Lucky Volley** (10s): a flurry of punches he can walk forward, ending in an unblockable swipe that launches them.
  - **Lucky Rushdown** (15s): a long run; whoever he meets is grabbed by the leg, dragged and thrown. Unblockable.
  - **Overwhelming Luck** (20s): a rushing strike that tosses them, then he sprints after them, grabs everyone it
    caught and finishes with a string of hits and a final punch. Unblockable.
  - **Energy Surge** (25s): a dash punch launches them skyward, and he blinks up and kicks them down.
  - **Rhythm** (8s): he does his dance — arms spread wide, shifting his weight side to side on each beat, a V to finish. Finish the dance uninterrupted to get a stacking speed boost to his moves
    and special, and every cooldown finishes 0.6s sooner.
- **Finishers**: on a target at 20% health or less, Shutter Doors shut them in completely, Lucky Volley's swipe sends
  them flying, and Lucky Rushdown drags them further, hurls them into the air and ends with a leaping punch.

### Yuji Itadori — Vessel

Tuned after the [Jujutsu Shenanigans wiki](https://jujutsu-shenanigans.fandom.com/wiki/Vessel) and its GIFs: the wiki's
damage, cooldowns and durations, studs as blocks, move timings from the GIFs (the `yuji` section of the config). Every
sound is the JJS audio. 85 max HP.

- **Cursed Strikes** (14s): eyes glowing red, he slides forward; whoever he meets eats a flurry of punches (bullet
  i-frames) and a calf kick that stuns them in place. His M1 count carries over and his front dash is shut off for a
  moment. A guard cuts the slide short; 360 blockable; can't bypass ragdoll. *In the air*: a hop, then a dropkick diving
  at the ground that grounds whoever it lands on (unblockable). *Finishers*: a kick, the floor struck to launch them, a
  spin kick; in the air, a Black Flash on landing.
- **Crushing Blow** (15s): cursed energy charges in his hand; a target close enough is grabbed, slammed twice and flung
  skyward; nobody close and the floor takes it (a shockwave that catches people getting up). *In the air*: he dashes
  across the air at them first. *Finisher*: one slam, then a German suplex.
- **Divergent Fist** (18s): a blow, then the cursed energy lagging behind it launches them a beat later (a stun instead
  if it interrupts what they were doing). **Black Flash**: press it again while his body flashes white (the cast bar
  reads BLACK FLASH!). **Black Flash Chain**: a Black Flash on someone's back stuns them and keeps Divergent Fist off
  cooldown; up to four in a row, the fourth a heavy one ("KOKUSEN"), and his side dash comes back after each. Each link
  is a punch, an uppercut or a dropkick at random, and the last one's launch follows it (away, skyward or far).
  *Finishers*: the body shatters; a finishing Black Flash sends them extremely far.
- **Manji Kick** (20s): 0.6s counter stance. A melee hit is answered with an upward roundhouse to the side; a bullet is
  dodged and he swoops in on the shooter. *Finisher*: a leg lock, a spin and a slam that crushes them.
- **Combat Instincts** (Special, 2s): during an M1's or a move's wind-up (not Manji Kick) it cancels it with no endlag
  and keeps the move off cooldown; with the aerial variants the hop is kept for mobility. Takes 3% Awakening if there
  is any. Next to a throwable (barrel, composter, anvil, bookshelf...) it punches the prop across the field for 15
  (needs the 3%).
- **King of Curses** (full meter; 60s, heals 45 HP): he faints and Sukuna takes over — "You're such an annoying brat,"
  the marks and the second pair of eyes on his face, a red aura. **Shrine**: his M1s become slashes reaching three
  times as far (24 studs), 360 blockable, cutting through walls, with no uppercut or downslam.
  - **Cleave** (Special, 12s): a grab, a pause, then a storm of slashes: 40% of their current health, at least 10.
  - **Dismantle** (13s): a barrage of slashes on whoever he faces within 30 studs (17.5; 10 through a guard, which also
    can't be finished by it). *In the air*: a flip and one long unblockable slash down the line.
  - **World Cutting Slash**: Rush during Dismantle's wind-up, then Open, then Cleave. He chants "SCALE OF THE DRAGON",
    "RECOIL", "TWIN METEORS" (uninterruptible), then swings a slash that cuts the world itself (80, less the more it
    hits), with total i-frames. Puts Open on its full cooldown and doubles Dismantle's.
  - **Open** (40s): fire in his hands, a clap, a bow drawn; with i-frames he looses an arrow of fire and a pillar of
    flame goes up where it lands, lifting everyone in it (30, unblockable). A firestorm runs out from the pillar to
    Unlimited Purple's original radius (16 blocks), hitting everyone in it once, from 18 next to the pillar down to 8
    at the rim, and throwing them outward. The drawn blast is that same zone, and so is the crater: the whole 16-block
    radius is blown out of the terrain (carved over a few ticks, restored later with the rest of the battle damage).
  - **Rush** (15s): straight ahead at incredible speed; whoever he hits is hurled, chased down, kneed skyward and
    slammed back down.
  - **Malevolent Shrine** (120s, 18s): played like the JJS GIF. A cut-in of him in a band of teeth and red pillars, the
    world going black around you, then a white flash as it seals. The camera turns to face him and the shrine rises
    behind him, grey and colourless. It stands on a stone platform: red pillars, a grinning mouth filling the doorway,
    brick eaves and a hipped roof. Its colour floods in with a red flash, over a black void and a pool of blood. Then
    the sure hit: a ceaseless stream of Dismantles, white slashes with black cores tearing through the world and across
    your screen (2 each, 218 over the domain). The slashes don't stun, so you can still move and guard. Guarding is
    the only way to blunt them: 0.5 each, and they can't finish you.

![Malevolent Shrine opening](docs/screenshots/yuji_shrine_cutin.png)
![The shrine rising](docs/screenshots/yuji_shrine_reveal.png)
![Malevolent Shrine](docs/screenshots/yuji_shrine_interior.png)

### Yuta Okkotsu — Cursed Partners

Tuned after the [Jujutsu Shenanigans wiki](https://jujutsu-shenanigans.fandom.com/wiki/Cursed_Partners) and its GIFs:
the wiki's damage, cooldowns and durations, studs as blocks, every move keyed from its GIF (the `yuta` section of the
config). 90 max HP. Rika is the new model, animated with the same clip framework as the players.

- **Swordsmanship**: his M1s draw the katana from the sheath at his left hip. It stays out for 8 seconds after his last
  katana move or M1, then goes back in. The necklace with Rika's ring hangs on his chest.
- **Severing Path** (15s): an 18-stud slide sweeping the floor with the blade (4). Whoever it catches is locked in
  front of him for three quick swings (2.3 each), the last launching them. A guard pushes him off. *Finisher*: the last
  slash beheads them. **Veilstep** (walking backwards): a 27-stud back roll with melee i-frames that launches anyone in
  the way (9).
- **Resolute Slash** (15s): he vanishes mid-swing and reappears at a spot within 25 studs to cut at the target's neck
  (12, unblockable). **Resolute Black Flash**: press it again the moment he reappears (the cast bar reads BLACK FLASH!).
  He vanishes once more and lands a heavy blow amplified by a Black Flash (12), with i-frames.
- **Outburst** (hold, 16s): a hand on the holstered katana, energy pouring in. The draw (2) sets off a burst (4) in
  a 13-stud radius that throws everyone upward. It deals its damage through a guard but can't kill through one. Held,
  it grows through three stages (the bar at his right), each adding 2 damage and about 2 studs of radius. The last
  stage is fully unblockable unless he was hit first. *Counter*: hit in the first 0.25s, the swing parries. A melee
  attacker is stunned, and a projectile is sent back.
- **Second Wind** (16s): a 20-stud rush with melee i-frames. He grabs the face (2) and slams them into the floor (8).
  A whiff leaves a second try. *Variant*: Severing Path right as he collides turns it into a pummelling. That is five
  blows; with the katana out, a few swings and a spinning axe kick.
- **Rika** (Special): the first press manifests her partly at his side. After that, R switches to her moveset (the
  ring glows under the crosshair) and his movement keys fly her about, up to 100 studs from him. Press R again, or use
  one of her moves, and his moveset comes back while she returns to his side. Hold R instead and she stays where she
  is. A double press dismisses her. Whoever the crosshair is on when R is pressed becomes her target. Her three moves
  share one 10s cooldown:
  - **Rika Smash**: her fist swells over the target and slams down (10). A target in the air is dunked into the
    ground (8).
  - **Rika Launch**: a boost forward, or upward in the air. Used mid-move it **feints** that move (6s).
  - **Rika Haymaker**: a slow, heavy blow that knocks them far back (12; 18 through a guard).
- **True Love** (G on a full meter; 60s, heals 25): "Come, Rika. Give me everything." He tears off the necklace and
  puts the ring on. Rika manifests fully and wraps a steel casing around his right arm. She stands off his right
  shoulder, out of his own camera's line, and eases after him when he turns or jumps; when she has to plant behind him
  (True Love Beam) she drops out of *his own* view so she never fills his screen (everyone else still sees her).
  **Steel Arm**: his
  fists, each of the first three M1s followed by a quick jab of the casing.
  - **Elbow Rush** (15s): a 38.5-stud dash into an elbow (4). Then he appears behind them with Rika in front, and both
    barrage them (5; 8 with Rika). A last blow launches them (6).
  - **Copy** (15s; 25s for an Awakening move): the technique picked on the Copy Wheel. His own is **Cursed Speech**:
    "動くな!" ("Don't move!") stuns everyone within 35 studs for 2.5 seconds. The rest are taken from whoever Rika
    attacks or kills, and play that sorcerer's move with Yuta as its user: Limitless from Gojo (Reversal Red MAX),
    Doors from Hakari (Shutter Doors), Shrine from Yuji (Dismantle), and Dismantle from Sukuna (Strong Dismantle).
  - **Copy Wheel** (G while awakened): two pages of four around the crosshair, each with its own cooldown. 1-4 pick
    one, R turns the page, and G closes it. Copies are lost on death.
  - **Energy Ripple** (18s): the katana driven into the floor sends out a dome of energy that pushes every enemy within
    27 studs away (19, unblockable). **Fakeout** (press again before the blade lands): a sudden swing instead (7) whose
    energy bursts inside them (12).
  - **Awakened Rika** (R): her moves each have their own cooldown.
    - **Rika Downslam** (13s): her arm slams down on them (8 + 4).
    - **Rika Slam** (13s): she grabs a leg and slams them five times.
    - **True Love Beam** (40s): a pink orb conjured together while he aims. Rika then plants herself behind him, jaw
      opening wide over his head, and the charge gathers, compresses and turns white while its path is traced on the
      ground. Then it erupts: a **5x5 square** torrent of cursed energy with square edges, for exactly 5 seconds from
      firing. Its layers move independently: a white core 2.5 blocks across, the pink main body filling the square,
      and an unstable aura of arcs, streaks, spiralling light, lightning and dark bands. It surges every 0.4 s, and
      a mass of energy 7-9 blocks across sits where it strikes. Damage is periodic: 20 on first contact, then 8 every
      half second a target stays in it, less the more players it catches. Its drawn shape is its hitbox. It carves an
      irregular 5x5 tunnel through the temporary battle damage system, so the terrain comes back later. Press it again
      in the wind-up for the quick beam from his hands (22.4, 15s). It stops for everyone if he dies or Rika is gone.
      It can be answered with Every Last Drop (see Beam clashes).
    - **Rika Throw** (13s): she picks him up and hurls him. An enemy he crashes into takes 8-18 by airtime. If he hits
      no one, he takes it himself and is truly ragdolled.
  - **Authentic Mutual Love** (4 while awakened; 120s, 45s): a pale stone platform under a black sky, grave crosses,
    rope knots circling overhead and Rika looming; the crosses rise out of the stone as it seals. Blades rain down and
    four land within reach, each carrying a technique you can read from across the arena: a column of its colour, a
    ring on the stone and its name (Shrine crimson, Thin Ice Breaker ice blue, Clairvoyance gold, Cursed Speech violet,
    Shikigami white). Standing by one, he takes it up, runs about 55 studs at the nearest enemy and swings (8), and the
    technique goes off:
    - **Shrine**: four Cleaves; missed, a horizontal Dismantle.
    - **Thin Ice Breaker**: the sky breaks like ice and their ragdoll can't be cancelled.
    - **Clairvoyance**: a manga panel marks them, and their attacks on him are dodged for 10 seconds.
    - **Cursed Speech**: "落ちれ!" ("Plummet!"); missed, "止まれ!" ("Stop!") freezes everyone.
    - **Shikigami**: three flying Rika heads swarm them.

    It breaks if no enemy is inside, and gives no Awakening progress. **Jacob's Ladder** unlocks after four direct
    blade hits: a gold burst round him, a gold glow while it's ready, and a banner above the hotbar naming the key.
    Press 4 again with a target in front of you inside the domain. A gold circle marks them, a ray comes down from
    the sky, and they are lifted and held. Then one blow takes 62.5 HP and 35% of their Awakening meter (50% if
    awakened), once, and the domain shatters with it.
- **Finishers** (under 20% health): Severing Path beheads, Resolute Slash cuts through the head, and Outburst bisects.
  Rika Smash leaves a puddle. True Love Beam atomizes into black mist. Jacob's Ladder lifts the soul while the body
  falls.

![Cursed Partners](docs/screenshots/yuta_showcase.png)
![True Love Beam](docs/screenshots/yuta_true_love_beam.png)
![Authentic Mutual Love](docs/screenshots/yuta_domain.png)

### Ryu Ishigori — True Cannon

100 HP. His Cursed Energy Discharge comes from the "cannon" of his pompadour, and Every Last Drop from his fingertip.
Discharges heat him up. Numbers follow the JJS wiki's *True Cannon* page, converted at about 3.6 studs per block.

- **M1s**: a 3-hit chain (3, 3, 4). While Overheat is under 90%, the neutral third hit is a ray from his head
  instead: 6.7 blocks, 8 damage, +10% Overheat.
- **Overheat** (the bar above the hotbar). The M1 ray adds 10%, Granite Blast 20% (40% held), each Appetizer blast
  10%, and Every Last Drop sets it to 100%. At 100% his discharges shut off and his head smokes until he cools down.
  The mark at 80% shows where Every Last Drop starts to awaken him.
- **Granite Blast** (1, 0.5s): tap for a blast that stuns the first target (5.5; ragdolls if they're already
  stunned). Hold 1.1 s for a piercing, unblockable blast that ragdolls everyone on the line (12, falling to 5.5 with
  distance). Right after a front dash, it loops a blast round him and dashes him on (4, 6s).
- **Unsatisfied** (2, 20s): three blows of 3, a back clash of 3 and a toss of 6. Each landed hit takes 0.5 s off
  Restyle's cooldown.
- **Second Helping** (3, 15s): homes in on someone up to 19.5 blocks away, in the air too, and as he reaches them turns a
  whole wheel, heels over head, into an axe kick: 12 into the floor, bouncing them skywards. Caught in the air they hang there
  for the wheel and are kicked straight down (6), then hit the floor (6). Getting away during the wheel makes it miss. Takes 3 s off Restyle.
- **Appetizer** (4, 18s): two blasts of 4, then a ray of 8 rising from the ground ahead, pulling targets up and in.
  Overheated, the blasts are cut and the ray pushes away instead.
- **Restyle** (R, 17s): cools him by 60% over a second. From 100% it is the comb instead: 2.75 s, all the way to 0%.
  Under Decadence he cracks his knuckles instead (+10 HP and +10% meter over 2 s).
- **Every Last Drop** (G, full meter): his whole reserve fired from his fingertip as the same 5x5 square torrent as
  True Love Beam (the same shape, size, layers and torn tunnel), in his blue. It charges for
  2.5 s and its aim locks 0.7 s before it fires. It deals 104, falling off with distance and the more players it
  catches, is unblockable and uninterruptible, and carves a round tunnel through the temporary battle damage system.
  It sets Overheat to 100%. Fired from 80% or more, it gives him **Decadence** for 90 s and heals 25.
- **Decadence**: no natural regeneration and Overheat locked at 100%. Below 30% health his meter absorbs damage
  (200 worth), and a fatal hit is survived at the cost of the awakening. Feinting or cancelling one of his first three
  moves costs 5 HP and puts that move on a 6 s cooldown.
    - **"What are you after?"** (1, 18s): floor slam 10, punch 20, launch 5. Costs him 5.
    - **"I had no idea..."** (2, 15s): armoured wind-up, grab 3, an exchange of seven punches each way, push 3.
    - **"This is what dessert is like!"** (3, 20s): kick 7, swing 3, four blows of 5, push 6, with full armour. The
      awakening's drain stops during the exchange.
    - **"You weren't invited."** (4, 20s): a punch of 20 (40 held 1.9 s) that sends them left. Aimed at a wall, the
      wall flies on as debris: 27.8 blocks (69.4 held), 20 to everyone it hits.

His sounds are the game's own, from the JJS Skill Builder's Ryu list. Every beat of every move has its own
clip, and Decadence brings its music with one of its two vocal takes. One clip (the first hit of "I had no idea...") is
on neither Roblox nor the mirror, so that move's second-hit clip stands in.

Choices where the wiki leaves room: natural regeneration is stopped by holding his hunger below the regeneration
threshold. Self damage from his awakened moves can't kill him, but feints follow the wiki. The awakening only comes
from Every Last Drop, so the Awakening key never transforms him on its own.

![Every Last Drop](docs/screenshots/ryu_every_last_drop.png)
![Appetizer](docs/screenshots/ryu_appetizer.png)
![Decadence](docs/screenshots/ryu_decadence.png)

### Player against player
The moves' damage is written for 100 health, as in Jujutsu Shenanigans. Against mobs (and players without a technique) the
numbers are used as they are; between two players who both have one, each point takes a hundredth of a normal bar (`Duel`):

- a base move takes about 6 to 17% of a full bar and an awakened one up to about 45%; no single blow takes more than 60%
  (`playerHitCap`), and finishers only kill below 10% (`playerFinisher`);
- a full set of armour takes at most 30% off, its enchantments and potions 20% more; swords and arrows between fighters are
  on the same scale;
- a full stomach doesn't heal for 8 s after trading blows (`playerRegenPause`). Golden apples and potions do;
- the Awakening meter fills as it does against anything else. What moves cost their own user is on the same scale.

All of it is in the config under `general`.

### Kasumi Miwa — New Shadow Style

90 HP. No innate technique: a sheathed katana and **Batto Circle**, the Simple Domain her style is built on. Like
Yuta's Rika mode, she has two movesets on the same four keys: pressing R plants the circle and turns 1, 2, 3 and 4 into
draw-cuts and a parry; pressing R again (or its time running out, a stun, or Batto Rush) ends it. She uses no cursed energy, only
cooldowns. Every cinematic touch (her camera, the impact frames, Batto Rush's delayed reaction) waits for a hit the server has
resolved, never the button press. Full design and timings: `docs/MIWA_MOVESET.md`. Her sounds are CC0 recordings the
audio judge accepted for the matching moves of other characters plus `tools/gen_miwa_sounds.py` for the rest
(`docs/MIWA_AUDIO_REPORT.md`).

| Key | Normal | In Batto Circle |
|---|---|---|
| M1 | Katana combo: every cut a draw from the sheath · hold M1 to run the chain | the same |
| 1 | **Three-Beat Form** (the opener): a diagonal cut, a reverse cut level at the waist, then the blade comes up from low right and pops them up in front of her (4, 4, 7); once it lands she is free to follow | **Perfect Draw** (ends the circle): a still beat, one explosive step, the fastest horizontal draw (20); pressed within 0.5 s of someone crossing the circle it is the true one on them (30, unblockable, knockdown, hit-stop) |
| 2 | **Evening Moon Sword Drawing**: a low slip whichever way she is moving (toward them if she is not); melee and projectiles pass over her. Then the sword shows only a hand of steel and is home again: a low crescent of light, and the cut lands on the click (8). It comes in under a guard (half of one) and staggers them long enough for 1 or 3; a miss leaves her down for a moment. 8 s | **Parry**: a 0.35 s window; a blow is negated and staggers the attacker, and 1, 3 or 4 is free for 1.2 s; a projectile is cut down and sent back. A whiff only costs 2 (6 s) |
| 3 | **Piercing Advance**: coil, then a real lunge (about 5 blocks) with a narrow thrust that staggers (7) and carries them; turn and withdraw | **Rising Moon** (ends the circle): sink, step, a low-to-high crescent that launches (7) with a burst under the target |
| 4 | **Crosscut Pursuit** (the chase): she bursts at them, up into the air if they are there, cuts on the way in (3.5), runs on through, cuts back through the other way (3.5), and finishes flat from where she started (7, knockback). A dodged or blocked cut ends it | **Batto Rush** (spends the stance): a held preparation, a burst with afterimages, three cuts from three sides (2.5 each), a planted finisher with hit-stop (6), then the cuts open as her sword clicks home (4, unblockable, knockdown). Breaks off if the first cut finds nothing |
| R | **Batto Circle**: plant the feet and sink; a fine etched circle (3.6 blocks) on the ground. She can't walk or jump in it (a dash leaves it), and her own screen goes dark: she only makes out whoever moves, or is inside the circle. Up to 8 s | leave the stance (its 10 s cooldown starts) |
| G | **Never Again** (spends a full Awakening meter): she stops and slides the sword home, and on the click the colour and the sound go out of the world. Then up to 6 s in the draw stance: she can turn but not walk, blows and shots are parried, an ultimate's beam or Hollow Purple goes back. The longer she waits, the farther (6 to 26 blocks) and harder (25% to 60% of a fighter's health) one straight cut goes; the line on the ground shows how far, and turns gold when it will break a guard. **G** again, or the time running out, and she is past everyone on it; then it lands on all of them at once, and whoever it kills comes apart. The price: 15 s with the sword sealed (short, weak blows with the sheath, dash and guard only). A grab breaks the vow | the same |
| R, during Never Again's wait | **Domain Expansion: Moon on Still Water** instead of the swing (an original domain; she has none in the story). Her circle races outward and closes over: black water under a pale moon, 13 s. **Move and you are cut**: walking, jumping, dashing, swinging or using a move costs 7 every half second. It never stuns, so paying for a counterattack is a choice. Stand still, guard up or not, and nothing comes, but she can walk, and her own hits don't count as you moving. At the end she sheathes the sword; on the click the moon splits, and whoever is moving then takes 22 and falls. It clashes with other domains, and with a full meter G answers someone else's as it opens. No price on the sword afterwards | |

What each one is for: **2** gets in under a guard and staggers, **1** opens and lifts, **3** closes distance and carries, **4**
catches whoever is in the air or running, and in the circle **1** punishes, **2** turns a blow aside, **3** launches, **4** is the
big finish. Routes that hold (each is a gametest or built from ones that are):

| Route | |
|---|---|
| **2 → 1 → 4** | the everyday one: slip in, three beats, chase them into the air |
| **2 → 1 → jump, M1 M1 M1 M1** | the same start, ended with the air chain's downslam |
| **2 → 3** | slip in, then carry them (to a wall, off a ledge) |
| **R, 3 → 4** | Rising Moon launches, Crosscut Pursuit goes up after them |
| **R, 2 (parry) → 3 → 4** | the same off a parried blow, the 3 free |

As a Simple Domain, the circle keeps a domain's sure-hits and effects off her. A part-filled Awakening meter pays for that
time; with an empty or a full one the circle runs out three times as fast. Off-stance finishers take time off Batto Circle's cooldown (M1 0.5 s, Three-Beat 1.5 s, Piercing Advance 2 s,
Crosscut Pursuit 2.5 s, Evening Moon 2 s and a blow slipped with it 3 s).


### Mahito (in progress)

`/jjk character mahito`. Only **Idle Transfiguration (2)** and its wheel (**R**) are built so far; moves 1, 3 and 4, his ultimate and domain are not.

- **2** is an open palm; bare hits before it make it stronger. If it kills, the body is remade, voxel by voxel, into whatever is picked on his wheel instead.
- **Hold R** for the wheel (release to pick, right-click to forget one). The last creature he transfigured waits there with a **+**: let go on it to keep it. Anything can be kept except the ender dragon, the wither and the warden.
- **Players live on as the creature** (or die, if he turns that round in the middle of the wheel): its size, eye height, view, health, speed and abilities, with **R** for its special power. No kit and no items until it wears off (`mahito.playerTicks`, 45 s), then they are back with half their health. Killed as the creature, they are dead.

## The survival system (archived)

The mod is the six characters, their movesets and the cursed tools. Everything that used to wrap them, the village news
board and contracts, cursed spirits and the Finger Bearer, the cursed glasses and bottles, cursed realms, relic
storylines and training trials, the Prison Realm, Mastery, strength contests, finishers and the Grade 1 guardians, has
been taken out of the build and kept, file for file, in [`archive/survival`](archive/survival/README.md). Any character is
picked from the **K** menu; nothing is earned or owned.

### Cursed tools

Craft one from an ordinary tool and a **ghast tear** (shapeless): an iron sword gives the Slaughter Demon, an iron axe the
Cursed Cleaver, a netherite sword the Cursed Blade, and a crossbow, a spyglass and a ghast tear the Cursed Rifle. They are
also in the creative tools tab and given by `/jjk test tools`. (They used to be made in a cursed-energy cauldron and
unlocked through Mastery; both went with the archived survival system, so every tool move is available from the start.) A cursed tool still works in the hand, but its real use is
the **Cursed Item slot**: a dedicated slot in the inventory (next to the player, outlined in violet; in the Creative
inventory beside the armour) that takes only cursed tools. **Whatever is in it gives you its complete moveset**, built
on the same ability system as the techniques: moves on 1-4, an R variant, an ultimate on G, its own M1 chain and
passives, its own cooldowns.

- **No technique?** The tool's moves are simply yours.
- **Have a technique?** Press **X** ("Switch moveset", rebindable) to swap between your technique and the tool. It only
  works from a free moment (not mid-move, mid-swing or stunned), is locked for a moment after, and **never resets or
  refunds a cooldown**: each moveset keeps its own, and they keep running while the other is in use.
- Death drops the equipped tool with the rest of the inventory (keepInventory keeps it).
- **Rarity**: the starter tools are common (anyone can make as many as they like). Only a cursed **weapon of
  technique-level power is one per world**: so far, the Cursed Rifle.

| Key | Slaughter Demon (from the iron sword: short, fast) | Cursed Cleaver (from the axe: slow, crushing) | Cursed Rifle (unique: the hunting lodge) |
|---|---|---|---|
| 1 | **Quickstep**: dart forward, cutting the first in your path. R during it: **Return Cut** back the way you came | **Heavy Swing** (hold): wind up, release; a full charge breaks guards. R during it: **Whirl** | **Snap Shot**: snapped to the shoulder, fired on the 3rd tick |
| 2 | **Flurry** (learned): four quick cuts. R: **Rising Flurry** launches | **Shoulder Charge**: drive through, slam into walls | **Aimed Shot** (hold): raise the scope, let it settle, let go |
| 3 | **Severing Point** (learned): a weakened Grade 3-or-lower curse is cut apart | **Ground Splitter** (learned): a crack runs along the ground | **Suppressing Volley** (learned): braced and scoped, three rounds 4 ticks apart |
| 4 | **Mirror Parry** (learned): a stance; a blow caught in it is turned and answered from behind | **Iron Wall** (learned, hold): absorb blows, then swing back harder for each | **Lens Flare** (learned): canted on its side, a lens flashes where you aim (3rd tick): blinded and staggered |
| R | **Draw Cut**: a wide sweep from the sheath | **Haft Strike**: a fast interrupt | **Stock Bash**: a butt-stroke for room (lands on the 2nd tick) |
| G | **Thousand Cuts** (awakening node): flicker between up to five foes | **Executioner's Arc** (awakening node): leap and crash | **Unfolding Array** (hold): the beam |

**How they look.** Each tool has a grip profile (one hand, dagger, spear, two hands, heavy, ranged). Holstered (your
technique in use) it rides on your body where everyone can see it: the Slaughter Demon hangs at your left hip, edge down,
the point trailing back; the Cleaver and the Rifle are slung diagonally across your back, head and muzzle up at the right
shoulder. Switch to the tool and you draw it (a short reach to the hip or over the shoulder, and the sound of it) into
your hand, even with the hand slot empty, in first person and third; two-handed tools bring the off arm in. Every move
has its own animation, shaped by the grip (`animations/tool/`, generated by `tools/gen_tool_kit_anims.py`): the blade's
low darts and decisive cuts, the Cleaver's wide stances and blows the whole body drops into; the Rifle's body is built
live by its stance (below). Whether a tool is drawn is synced, so other players see the same.



- **Cursed Blade** (from a **netherite sword** in a full Cursed Energy cauldron): a great cleaver of a blade with two
  round holes through it, a white cloth wrap at its base, black thorns bursting from the guard and a wooden grip. It is
  held in **both hands** (slung across the back while your technique is in use), and with it drawn your stance changes:
  a low two-handed guard at rest, the blade carried forward at a walk and swept back at a run. Its M1s are its own heavy
  two-handed cuts (four-hit chain, air chain, uppercut, down-slam, sprint cut, stomp, charged heavy), stronger and longer
  than a fist.

  | Key | Move |
  |---|---|
  | 1 | **Heavy Slash**: a two-handed diagonal cleave throwing a crimson arc; breaks guards. R during it: **Crimson Cross**, the blade comes straight back across the first cut |
  | 2 | **Cursed Wave** (learned, hold): charge, let go: a crescent of cursed energy flies out (further the longer you charge), cutting everyone it passes and the grass, leaves and loose blocks in its way (put back like all battle damage); a wall stops it. R: **Twin Wave**, two splayed crescents |
  | 3 | **Thorn Lunge** (learned): drive forward through everyone in a line; black thorns then erupt under them |
  | 4 | **Thorn Guard** (learned): the blade raised, thorns bristling: a blow caught in the window is stopped and thorns burst up under the attacker (with Thorn Bloom, everyone near them) |
  | R | **Rising Cut**: an upward cut that launches |
  | G | **Black Thorn** (awakening node): the blade raised high and plunged into the ground; rings of black thorns tear outward, launching everything they reach and cratering the ground (restored later) |

  Every move has its own full-body animation (wind-up, strike and recovery, timed to the hit) and its own HUD icon, red
  arcs and black thorns, played the same for everyone nearby. Numbers are in `JJKConfig.cursedToolKits`
  (`cb*`). The model, textures and icons come from `tools/gen_cursed_blade_assets.py` (a Blockbench project of the model
  is written to `tools/blockbench/cursed_blade.bbmodel`).
- **Cursed Rifle** (from the hunting lodge, below; **one per world**): a scoped rifle with four folded support arms round
  its barrel. It is a ranged tool for anyone, technique or not, and it **fights only from the Cursed Item slot**: put it
  there and switch to its moveset (with no technique it is simply yours). Held in the hand it is just an item, and use
  only tells you where it goes. Holstering it, taking it out of the slot, dying, leaving or changing dimension end
  whatever it was doing, and the array's cooldown survives all of them. Its own **reserve** (100, refilling 5 a second,
  kept per player) pays for everything, and the server decides every shot and every hit.
  - **How it is held** (`client/rifle/RifleStance.java`): the whole body fights with it. A bladed stance (support foot
    forward, knees soft), the stock in the shoulder pocket at a relaxed low ready; aim runs head, shoulders, torso, arms.
    Both hands are solved onto the rifle every frame (trigger hand on the pistol grip, support hand under the fore-end,
    the shoulders reaching forward when they must), so they never float: through walking, strafing, backing up, the
    high-port carry while sprinting, jumping, falling, landing, crouching, hit reactions and every move. Aiming brings
    the scope's eyepiece to the eye. Each shot kicks the rifle back into the shoulder. Unfolding Array plants the feet
    wide and sinks into a brace as the arms deploy, shudders through the charge, holds a live brace, is driven back by
    the beam, then straightens. The rifle model's own clips (arms, iris) play on it in step. First person shows the same
    action (`RifleFirstPerson`): both arms on the rifle, the eyepiece up to the eye before the scope view, the brace, the
    kick, the bash. Everything follows the server's phase and move timing, so every client sees the same; shots and the
    beam leave the drawn muzzle. Every move has its own HUD icon.
  - **Normal shots**: Aimed Shot (2, hold) raises the scope (the view zooms, the reticle settles); let go to fire. Snap
    Shot (1) fires from the hip. Each shot costs 12, deals 7 and needs 18 ticks for the bolt to cycle. There is no sway
    or spread: every shot (and the beam) goes exactly where the crosshair, or the scope's centre, is; the round is seen
    leaving the end of the barrel, and a barrel blocked by a wall stops it there. The rifle plays its `normal_shot`
    clip, with a muzzle flash, a tracer from the barrel to the impact and the kick in the rifle, never a turn of the view.
    The scope rises with the rifle, tightens the view smoothly and fades its optic in; sprinting drops it.
  - **The beam** (once Unfolding Array is learned; it is the rifle's ultimate: **G with the meter full**, which it
    spends). Press G: the arms unfold (`deploy`) and the lenses build (`charge`). Let go any time: it fires the moment
    it's ready (`beam_fire`: the arms stay out for the whole beam), then it vents (`cooldown`) and folds away
    (`retract`); 12 seconds before the next. Keep G held and it waits ready (`charged_hold`, draining 4 a second,
    still able to answer a beam clash) until you let go. Holstering, running the reserve dry, dying or leaving cancel it
    and the arms retract. Every client nearby plays the same clips at the server's timing. The beam is the shared square torrent
    (the same profile as True Love Beam and Every Last Drop: the drawn beam is the hitbox), starting at the model's
    `beam_origin`; it carves terrain that is restored like all battle damage.
  - **Upgrades**: the rifle's old upgrade tree (steady hands, quicker bolts, the unfolding array, Maximum Output) went with Mastery; it now has the full kit from the start, at Maximum Output.
  - **Beam clashes**: the rifle is one more ultimate beam in the shared system (below), with no special rules. A rifle
    holding its charge can answer True Love Beam, Every Last Drop or another rifle in the counter window (it opens when
    the opponent starts charging; let go of G to answer), and is answered the same way from the moment its arms start
    to deploy. Charging alone never starts a clash. Its clash strength is freshness x output: the first unlock is
    overpowered by a fresh full-power beam; Maximum Output meets one on even terms (the full, doubled duel).


## The tree

Somebody who becomes a fighter in Survival starts with **moves 1 and 2** and learns the rest on their tree (**J**): 3, 4, R, a few twists
on them, and last the awakening. It is paid for with insight, which comes from beating a kind of foe for the first time. In Creative
everything on it is free, in any order. Fighters from before there were trees keep everything. See [docs/SKILL_TREE.md](docs/SKILL_TREE.md).

## HUD and Vanilla Minecraft mode

The HUD is painted in ink, laid out the same for every character, in that character's colours. The moves sit right of the
hotbar, each a plain round button with the key it is bound to (following your Controls settings); block and dash are in the
opposite corner. On cooldown a button shows the seconds left, and for a move you lack the CE for, "low" (there is no CE bar). When Awakening starts, the buttons flip over to the new moves, which are named for a
moment. The Awakening meter is one stroke over the hearts: in the character's colour as it fills, white when it is ready,
when the ultimate's button lights up.

Turning Combat Mode on or off (or changing character) plays the character's own entrance and exit, about a second at most:

| Character | On | Off |
|---|---|---|
| Gojo | everything spirals out of one blue point | drawn back into it, and it bursts purple |
| Hakari | a slot machine pops up: the keys roll by like reels and stop one by one | they drop off the screen like pachinko balls |
| Yuji | each move is punched on to the screen | Sukuna's cut goes through all of it, and the halves fall |
| Yuta | rises out of a pool of shadow, as Rika does | sinks back into it |
| Ryu | a beam fires along the row and leaves the moves in its wake | overheats, and is shot off the screen |
| Miwa | one white line is drawn, and everything opens from it | closes to the line, which is sheathed with a glint |
| Mahito | squirms into shape | melts |

**Vanilla Minecraft mode** (pause menu → *JJK Settings* → *Combat Mode: VANILLA*, or bind *Toggle Combat / Vanilla
Minecraft mode* in Controls) hides every JJK HUD element and switches off the mod's combat moves, melee and clash inputs,
so you can build and mine without setting anything off. The choice is saved in `config/jjk.json`.

### Techniques outside combat

In Vanilla mode the Special (**R**) and Awakening (**G**) keys carry your character's utility kit instead of nothing. It
costs cursed energy and has its own short cooldowns, separate from the combat moves; a use that can't happen (nowhere to
land, not enough energy) costs nothing. Combat Mode keeps the combat moves exactly as they are.

| Character | R | G |
|---|---|---|
| Gojo | **Limitless travel**: bends space to the block under the crosshair (up to 48 blocks) and stands you on it: on top of a ledge or pillar when there's room, otherwise beside the face you aimed at. Aimed at the sky, or at a spot you can't fit, it fizzles. The height gained is never fall damage. 15 CE. | **Lapse Blue pull** (hold): your arm reaches out and loose items within 10 blocks fly to you and hang in front of your face, spinning; let go (or wait a moment once they've all arrived) and your arm sweeps across, snatches them out of the air and pockets them (a full inventory drops the rest at your feet). Experience flies straight in, creatures are drawn in and stop short of you. Never pulls players, other players' pets or bosses. 5 CE, then 4 CE a second. |

| Yuta | **Rika, lift / set down**: look at a block up to 24 blocks away and Rika tears it out of the world into her arms, any block you could break and the hardest too (obsidian, reinforced deepslate), never an unbreakable one (bedrock, barriers, portal frames, command blocks). Doors, beds, tall plants and double chests come whole. Press again, looking at a spot, and it flies from her arms into it, turned by however far you've turned. With no room (or someone standing there) she keeps holding it. 8 CE. | **Use what she holds**: the block in her arms still works. A chest, barrel, shulker box, hopper, dispenser or double chest opens its inventory; an ender chest opens yours; a crafting table, anvil, stonecutter, loom, grindstone, cartography, smithing or enchanting table opens its menu; a furnace or brewing stand opens its slots (it pauses while carried). Everything changed stays with the block. |

Whatever Rika carries is never lost: its data (a chest's items, a sign's text) goes with it, and if she can't keep holding
it (you die, log out, switch to Combat Mode or another character, dismiss her, or the server stops) she sets it down
by you, or, with nowhere to put it, it drops as its item with its contents.

The others' kits are planned one character at a time. Numbers are in `JJKConfig.utility`.

Infinity is implemented but not currently part of Gojo's moveset; `infinity.inMoveset` in the config brings it back.

![Ability HUD](docs/screenshots/ability_hud.png)

## Animation

Players are jointed and animated from data, JJS-style. The full reference is [docs/ANIMATION.md](docs/ANIMATION.md).

**Never stuck.** A held pose (a charge, a stance, a guard) belongs to something going on: a cast, a melee charge, a
guard, a clash or the player's own domain. If one is left showing with none of those for a second, the server releases
it and everyone's view of that player blends back to idle or movement; each client also lets go of a held pose its
server stopped backing (a missed packet), and an entity reloaded or respawned under the same id starts from a clean
pose. A cast that runs far past the length it declared (an end event that never came) is ended cleanly by the caster's
watchdog: its own cleanup, the pose released, the cooldown kept. Long actions such as clashes and open domains are
never cut short.

- **A real skeleton:**
  - 17 bones: root, hips, chest, neck, head, and shoulder/elbow/wrist and hip/knee/ankle on each side.
  - The skin, its overlays and armour are cut at the joints; at rest the model looks exactly like vanilla.
  - The root carries the whole body visually: it spins, dips and jumps without moving the hitbox.
- **Animations are JSON:**
  - One folder per character (`assets/jjk/animations/gojo/...`), plus shared poses; they hot-reload.
  - Gameplay only says `Anim.play(user, "rapid_heavy")`.
  - Keys go in ms, or in the reference GIF's own frame numbers. A key can pose some bones and leave the rest.
  - Easing per key or per bone: linear, ease in/out, step, overshoot or spring. Clips and poses mirror.
- **Layered playback:**
  - Base, lower-body, upper-body and head layers.
  - Priorities from idle up to ragdoll, and interrupt windows.
  - Authored blend times, with 0 meaning a hard cut onto an impact frame.
  - Holds, loops and playback speed.
  - Bones a clip leaves alone keep vanilla's walk and look.
  - Hit reactions (flinch, launch, knockdown, guard break) are clips too.
- **A debugger:**
  - `/jjkanim ui` gives play, pause, frame step, 0.25x–2x, restart and target.
  - A skeleton overlay shows joints, bone names and axes.
  - A readout shows time, frame, key, phase, blend, priority and layer.

Rapid Punches, Twofold Kick, Lapse Blue, Reversal Red, Hollow Purple and Infinite Void (Gojo), and Shutter Doors,
Fever Breaker, Lucky Volley, Jackpot and the Rhythm dance (Hakari), and Yuta's whole kit with Rika's, are keyed
frame by frame from the JJS GIFs. Their
contact frames sit on the ticks where the hits resolve. `tools/anim_ref.py` numbers a GIF's frames for that work.
Everything held in a fist (Blue, Red, Purple's two halves, Divergent Fist) follows the real hand through the elbow and
wrist.

The client tests:
- `AnimFrameworkClientTest` checks that every clip gameplay names exists, that the rig reproduces vanilla and bends
  the way its conventions say, and the blending, priority, loop and interrupt rules.
- The opt-in `PoseGalleryClientTest` renders exact clip frames for side-by-side comparison with the references.

## Visual tiers

Every technique has its own look, and power reads at a glance:

1. **Basic** — melee: thin swing arcs, sharp impact stars, crisp rings, small ripples. A hit flash holds at full
   strength for its first moments, so even a three-tick flash is seen.
2. **Base techniques** — Blue (a compact core with light spiralling *in*, arcs of light winding down into it), Red (a
   jittering core throwing spikes *out*, wind whipping round the finger, then a fireball with smoke rolling off it),
   Infinity (faint ripples where attacks stop), Teleport (space folds shut, snaps open).
3. **Awakening** — the reveal pillar and ground waves; Max Blue (event horizon, accretion disk, dark-blue ink, the
   world's light winding in) and Max Red (white wind turning red round his arm as it charges, red lightning,
   catastrophic blast, triple shockwave) as inward/outward equals.
4. **Hollow Purple, Unlimited Purple and Infinite Void** — the only effects with impact frames; Purple is
   awakening-only and lights the world magenta.

The effects are built from a small set of shapes:
- Light: glows, rings, beams and crisp shock shells. A shell is bright only at its silhouette, and the bigger it is,
  the fainter.
- Lightning bolts that re-fork every tick, so they crackle.
- Comet-tailed swirls: wind and energy whipping round a charge.
- Alpha-blended ink: dark energy and smoke, which additive light can't draw.
- A screen tint that holds while a technique lights the world.

The opt-in `FxGalleryClientTest` plays every one of the ~200 effects in front of a fixed camera, and Unlimited Purple
shot by shot, for comparing them.

![Unlimited Purple](docs/screenshots/unlimited_purple.png)

![Base vs Max](docs/screenshots/base_vs_max.png)

Effects fade when the camera is inside them, spawn fewer particles past 48 blocks, and small ones are sound-only past
96 blocks. `particleQuality` (0–3) in the client config scales every particle count.

### Motion blur

Fast moves blur the way they do in the anime. Every move's look is one entry in `core/fx/MotionBlurStyle`, drawn by
`client/render/MotionBlur`:
- **Limb smears** on every M1, kick, swing, launcher and slam. The fist or foot leaves a sharp, bright band right behind
  it that tapers away within about a tenth of a second, with thin speed lines along its outer edge. A finisher's peak
  stretches the limb itself for a couple of frames. Light hits smear short, heavies long, and Rika's swings wide.
- **Afterimages** on dashes, steps and lunges: the body's last poses stay behind as glowing silhouettes in the
  character's cursed-energy colour (Gojo blue, Hakari green, Yuji red, Yuta white-violet, Ryu orange, Miwa steel blue).
  A teleport or Limitless leaves one cracking ghost where it started and a tear to where it landed.
- **Screen streak** on your own dash, lunge, teleport and slam: a blur of about 0.13 s that is sharp at the centre and
  grows toward the edges. It never plays over an impact frame or slowed time.
- **Barrages** (Rapid Punches, Lucky Volley, Cursed Strikes, Rika's barrage...) add many short fist smears in front and
  a ring of speed lines where the blows land.

Everything is sampled every drawn frame with game time, so it reads the same at any frame rate. `client.motionBlur`
sets it: 0 is off and draws or keeps nothing, 1 is subtle (smears only, shorter and thinner), and 2 is full (the
default). `client.screenBlur` turns off just the screen streak, for motion-sensitive players. `particleQuality` scales
it too. `MotionBlurTests` checks that every attack animation has a style. The opt-in `MotionBlurFilmClientTest` films
each character's M1 chain and dash, plus Gojo's barrage, Limitless and a first-person dash.

![Afterimages: Gojo, Hakari, Yuji, Yuta, Ryu, Miwa](docs/screenshots/motion_afterimages.png)

![Screen streak on your own dash](docs/screenshots/motion_streak.png)

### Camera work

Every move has camera work on its user's own screen, inside limits nothing may pass (`client/camera/CameraLimits`; the
plan and the table of moves are in [docs/CAMERA_PLAN.md](docs/CAMERA_PLAN.md)). The aim is never moved for a move you can
follow up:

- **Hits**: a zoom of 1%, 2% on the blow that ends a chain, with a shake under half a degree. A barrage gets one slow
  draw-in instead of a kick for every punch.
- **Skills**: a draw-in while charging, a lean of up to 1.5 degrees into a cut, the third-person camera sitting back so
  Rika or a beam fits, or lagging a little behind a rush (`client/fx/CameraWork`: one table, by animation clip).
- **Ultimates and finishers**: a placed shot of up to 2 seconds while there is nothing to aim (`client/fx/MoveCamera`,
  `BlackFlashCamera`, `MiwaCamera`): Hollow Purple, Open, True Love Beam, Every Last Drop, Ryu's locked exchanges,
  Jackpot. The view is back before the move is aimed, and at once if you are hit. At most one every 8 seconds, and
  finishers skip theirs with a third fighter within 16 blocks.
- A new effect replaces a weaker one; shakes and zooms never add up. In Miwa's darkness the view holds still.

Pause menu, JJK Settings: **Camera work** Full, Subtle (no placed shots) or Off (`client.cameraWork`), and **Reduced
motion** (no tilt, zoom or shots at all). Domain and beam clashes keep their own camera.

### Black Flash

Every Black Flash in the game looks the same way and is decided the same way: by what the blow **actually did**, as
resolved by the server (never by what was hoped for). It is modelled on JJS's Cursed Partners → Finishers → Resolute
Black Flash ("the user amps the power up, creating intense sparks before the target is launched away").

- **Anticipation**: the timing caught (Yuji's press in Divergent Fist, Yuta reappearing for Resolute Black Flash):
  crimson crackling gathers in the fist or round the blade, black and crimson motes drawn in.
- **Contact**: a white-hot core at the point of impact inside a crimson bloom, the black pressure behind it.
- **Impact frame**: the crimson inked frame (bodies as black silhouettes on crimson, focus lines rushing in, an
  inverted beat), only for the striker and anyone close, plus a **local hit-stop**: both fighters hang in the contact
  for 3 ticks (the target's launch is held, then given back).
- **Fracture**: a jagged crimson tree breaking open out of the contact, white-hot at its heart. Yuta's is the full size;
  everyone else's is the same thing turned down (about three fifths of it, with less of the light round it).
- **Streaks**: black, crimson and white-hot speed lines driven through along the blow.
- **Follow-through**: smaller arcs snapping on for a few ticks after, then black and crimson embers falling and scorch
  lines on the ground that fade. Drawn only: **no block is ever changed**.
- **Audio and camera**: the layered Black Flash sounds; a restrained shake and FOV kick, near it only.

**Lethal**: when the blow kills (the target is dead after the resolved hit), every layer escalates: a longer inked
sequence (crimson, inverted, crimson, the hard negative, crimson), a brief slowed-time look, the world washed crimson,
a bigger tree, a 6-tick hit-stop. It is shown **once per body**; an execute that is refused
(the target can't be hit, or the blow is negated) never shows a kill; a blow that's blocked or negated only **fizzles** (a spark,
no frame). Damage, kills and rewards stay with the move and the combat pipeline, so the presentation can't execute
anyone or hand anything out twice.

**Accessibility** (pause menu → JJK Settings, or the client config): **Reduced flashes** (`client.reducedFlashes`)
drops the impact frames, inverted and strobing frames and the screen wash, and dims every flash, while the shapes,
sounds and particles still read; **Reduced shake** (`client.reducedShake`) cuts shake and FOV kicks to a gentle
fraction. None of it needs shaders. Hit-stop length: `general.blackFlashHitStop` / `blackFlashLethalHitStop`.

| Black Flash | Who | Trigger | Presented from |
|---|---|---|---|
| Divergent Fist Black Flash | Yuji | Press again in the timing window | its resolved hit (lone flash, chain link, or the fourth "KOKUSEN" with its own layer) |
| Divergent Fist finisher | Yuji | Black Flash on a finishable target | the execute's result: lethal only if it kills |
| Cursed Strikes air finisher | Yuji | Air dive onto a finishable target | the execute's result |
| Finisher cinematic | Yuji | Finishing a reeling curse | the kill itself |
| Resolute Black Flash | Yuta | Use again as he reappears | its resolved hit (or the execute on a finishable target) |
| Rika Throw finisher | Yuta | A long throw into a finishable target | the execute's result |
| Max Red rebound | Gojo | Max Red's return pulls a caught target in | its resolved hit |
| Rapid Punches finisher | Gojo | The final punch on a finishable target | the execute's result |

![Black Flash impact frame](docs/screenshots/black_flash_frame.png)

![Black Flash lightning](docs/screenshots/black_flash_impact.png)

## Opening a domain

A domain physically builds itself out of blocks, starting at the caster's feet: the ground spreads outward to the
outer ring, the walls rise and curve over into the ceiling, then the underground half seals and a pulse confirms it —
about two seconds, with a bright energy edge tracing the newest blocks. The barrier and sure-hit switch on only once
it is sealed. Everything replaced (including paintings and item frames inside) comes back exactly when it ends.

Every opening is presented: the caster gets a short cinematic (portrait, energy, the structure forming, then
"DOMAIN EXPANSION — INFINITE VOID"); nearby players see it build in their world with a light banner.

**Staying open:** a domain lasts its full duration whoever walks where. Its owner can step out and back in, and
victims can leave it (its sure-hit applies only inside), without collapsing it; it ends when it expires, when its owner
cancels it or dies, or when it loses a clash, and its structure is restored as always. (Authentic Mutual Love still
breaks at once if it opens on nobody.)

**Always ends:** no domain lasts forever. Whatever phase it is stuck in (forming, clashing, a clash that never
settles), it expires once its life passes its forming time + duration + a 60-second clash allowance, and never later
than 4 minutes (`domain.maxLifetimeTicks`, `domain.clashAllowanceTicks`).

**After a clash:** the winner runs by its own rules, however it got into the clash (countered while still forming, or
already open). Authentic Mutual Love plants its blades, and doesn't break as if it had opened on nobody. Idle Death
Gamble's reels run, paused through the clash itself and resumed after. Malevolent Shrine slices and Infinite Void
overloads whoever is inside. The same holds when a clash is called off or the other side vanishes mid-duel.

**Counter:** when someone nearby starts opening a domain and your Awakening meter is full, your Awakening key becomes
a counter for a moment — instant Awakening, your domain opens at once, a "DOMAIN EXPANSION VS DOMAIN EXPANSION" card
presents both of you, and the domains collide into the clash below. Miss the window and the key is a normal Awakening.

![Formation](docs/screenshots/domain_formation.png)
![Counter](docs/screenshots/domain_counter_versus.png)

## Domain clashes

When two domains overlap they don't just fight on stats — the owners duel for control in a rhythm minigame. Both get
the same chart of prompts (← ↓ ↑ →, played with the arrow keys or A S W D). Each press is judged on timing
(PERFECT / GREAT / GOOD / MISS, windows configurable) and pushes a shared tug-of-war meter; streaks push harder (capped,
so consistency matters more than a lucky run). Every PERFECT sends an energy pulse out of the player through their
domain; misses make it flicker. Whoever holds the meter at the end — or drives it all the way across — wins.
Dead-even clashes go to sudden death. Domain strength, stats and who expanded first never decide it.

**Split territory.** During the clash both interiors are really there, side by side. The space is split down the
middle between the two centers: each side is built from its own domain's blocks and drawn with its own interior (the
Infinite Void's starfield on one side, Idle Death Gamble's white room and trains on the other), and each owner stands
on their side. Where the two spheres overlap their walls open up into one enclosed room. The boundary is driven by
the clash meter, so the side that plays better pushes it back; every PERFECT sends a pulse from the player's side into
the boundary. The rhythm lanes stay over the battle.

**Conquest.** When the duel is decided nothing swaps instantly: the winner's side sweeps across the loser's space over
about three seconds (50/50 → 60/40 → 75/25 → 90/10 → all of it), repainting it block by block. Then the loser's
domain ends, its space becomes the winner's territory (the barrier holds across all of it), and the winner's domain
carries on under its normal rules. When the winner's domain ends, the blocks of both are restored exactly.

![Domain clash](docs/screenshots/domain_clash.png)
![Split territory](docs/screenshots/domain_clash_split.png)
![Conquest](docs/screenshots/domain_clash_conquest.png)

## Beam clashes

True Love Beam and Every Last Drop can meet head on, and so can two of the same: Yuta against Yuta, Ryu against Ryu.
What makes a clash is who fires the beams, never their kits; nobody ever clashes with their own beam. One session on
the server owns each clash from start to end.

**The counter.** The moment an ultimate beam starts charging, the server picks the one opponent who can answer it.
While it charges the window follows it: if nobody could answer when it began, whoever steps into its path gets it.
That is the closest who:

- stands in its path within reach;
- can see its source;
- is not in another clash;
- can act;
- has their own answering beam ready.

Ties go to the lower entity id. That player sees **PRESS [G]** from the first tick of the charge. Pressing their
Ultimate inside the window, which runs from the start of the charge until just after the beam fires, fires their beam
straight back after a short wind-up; answered early, it waits, held, for the charge to finish. Each charge can be
answered once; a press before the charge or after the window is an ordinary Ultimate. Every pairing works: Ryu
answers True Love Beam or another Every Last Drop with Every Last Drop, and Yuta answers either with True Love Beam.
If Yuta isn't awakened yet, a full meter turns True Love on in the same breath. Two such beams fired straight at each
other clash without a counter.

**The duel.** The first beam out is held a few blocks short of the answer still coming. When both are out they lock
onto one line, and a churning mass of both energies forms where they meet: each beam's colour on its own side, a
white heart, lightning and rings thrown off by every push. A beam that had already poured out more than half its
strength before the other met it is **overpowered on contact**: no struggle, straight to the breakthrough. Otherwise,
for about 10 seconds (twice the original length) each contestant gets skill checks: a needle sweeps round a dial, and
the space bar stops it. The same rules judge both sides whoever they are; nothing favours the one who fired first.

**The camera.** From the moment the beams meet until the breakthrough is over, both contestants watch from a distant
side-on shot that frames both fighters, both beams and the collision point (the dial sits over it). Nothing else takes
the view meanwhile. When the clash ends, is cancelled, or the player dies or disconnects, their own view comes back.

- **GREAT** (the thin gold arc at the zone's leading edge): +2.
- **GOOD** (the white arc): +1.
- **MISS**: -1.

The zone's position is random every time, and checks get faster as the clash goes on and the harder it presses. The
score difference moves the collision itself: the tug-of-war bar at the top of the screen is where the beams meet in
the world. The winning beam blazes and churns harder, and the losing one flickers.

**The outcome.** The winner's beam punches through the collision, the loser's collapses, and the loser takes the
winning beam plus the burst. On a tie both beams detonate together with balanced damage to each.

**Fairness and safety.**

- The server judges every press. The client reports how far round the needle was, and the server only believes it
  within what that player's round-trip time can explain.
- Bots judge their own checks on the server.
- Death, disconnecting, changing dimension, turning spectator, the beam being interrupted, or the server stopping
  ends the clash and releases both players. Their lock re-applies each tick, so it can never outlive the session.
- Everyone nearby sees the beams and the collision. Only the two contestants see their dials.

![Beam clash](docs/screenshots/beam_clash_dial.png)
![The collision](docs/screenshots/beam_clash_side.png)
![The counter prompt](docs/screenshots/beam_clash_counter.png)

## Fall damage in fights

Height a move creates never turns into fall damage. Launched by a move (Shutter Doors, an uppercut, a juggle, a leap of
your own), only how far you land *below the point you were launched from* counts as a fall: thrown 20 blocks up and
landing back where you started, nothing; thrown 20 up and landing 10 blocks lower (30 in all), a 10-block fall. Being
juggled again in the air keeps the first launch point. The same goes for height a move gives without a push: a
teleport upward (Gojo's Teleport, a blink behind an airborne target, Energy Surge) counts from where you teleported
from, and anyone left in the air mid-move or mid-combo (casting, in hitstun, launched, spiked, hovering) counts from the
ground they last stood on. So Sukuna's Rush (knee, leap, slam) never hurts him or his victim on the way down. Ordinary
jumps and falls work as always.

## Wounds

Whoever is hurt shows it, to everyone. Each blow marks the place it landed with what it was: fists bruise, blades leave
a few small nicks in a blot of blood, arrows and bullets a dark hole, falls and claws a scatter of it, and fire, blasts and beams burn,
with embers that flicker in the char until it cools (in the move's own colour). All of it is in whole pixels of the skin.
The harder the blow, the bigger the mark; the heaviest knock a small square hole in the body. Marks only close as far as health
has come back, and slowly (half a minute from half health), so a meal does not wipe someone clean. A Jackpot closes them in green as they open. `/jjkwounds` turns them
off and on, for you only. `/jjkvoxels` does the same for everything drawn in cubes: Gojo's Blue, Red and Purple, the two
great beams and their clash, Jackpot's sound bars, the blocks knocked out of a body, and every domain: how it opens, clashes
and comes down, and what stands inside it. The shrine stands in the middle of Malevolent Shrine; while anyone is inside it, its
walls draw back so that nobody can hide there. The Evening Line's train is cubes too (`tools/voxel_train.py`), and so is Rika (`tools/voxel_rika.py`):
with voxels off she has her older model.

## Temporary battle damage

Every block a technique destroys comes back exactly — state, container contents, the torch on it, the painting on
the wall, the sand that fell — three minutes after *that block* was damaged. Nothing drops, so nothing duplicates.
Player changes made in the meantime are kept (`restoration.conflictPolicy`). Pending restorations survive restarts.
Domain structures are separate and restore as soon as the domain ends. `/jjk restore status|now|forget`.

## Commands (op)

**Playtesting: `/jjk test`.** One clickable menu in chat for testing everything: click a category, then click an
action (hover one to see the command it runs). Categories: **Setup** (heal and reset, no cooldowns, full energy and
awakening, game mode, dummies), **Characters** (become any of the six), **Black Flash** (Yuji or Yuta and a target),
**Cursed tools** (the rifle and the three blades), **Domains** and **Cleanup** (clear dummies, restore terrain). Its
shortcuts work typed too: `/jjk test clear` · `/jjk test heal`.

`/jjk arena` test arena with dummies · `/jjk dummy [stand|jump|fight] [n]` · `/jjk dummy domain <void|idg|shrine> [skill]` (solo clash practice: the nearest dummy opens that domain; press Awakening in the counter window to clash it; skill 0–1 is how well it plays) · `/jjk nocooldown true|false` ·
`/jjk awakening <amount>|end` · `/jjk reset` · `/jjk character gojo|hakari|yuji|yuta|ryu|miwa|none` · `/jjk domain cancel [all]` ·
`/jjk status [target]` · `/jjk config reload` · `/jjk rifle ...` (see Cursed tools)

## Config

`config/jjk.json` holds every tunable (damage, cooldowns, costs, Awakening gain/drain/move costs, domain size/duration,
destruction limits, particle quality, screen effects, motion blur (`client.motionBlur` 0/1/2, `client.screenBlur`),
sound volume). `/jjk config reload` applies changes.

## Development

- `./gradlew build` — mod jar in `build/libs`
- `./gradlew runGameTest` — server GameTests (combat, techniques, Awakening, domain structure restore/crash recovery)
- `./gradlew runClientGameTest` — drives a real client through the whole kit with real input and takes screenshots
  (headless: run under Xvfb with Mesa; see `src/gametest` for the test-only headless mixin)
- `tools/roblox_sounds.py` rebuilds every sound from the Jujutsu Shenanigans audio (the Roblox IDs per move, fetched from
  Roblox or the JJS Skill Builder mirror at ossaamm.github.io, plus the wiki's jackpot sound); `tools/gen_textures.py`
  regenerates the textures
- Miwa's generated sounds (`tools/gen_miwa_sounds.py`: the events no judged recording covers, see
  `docs/MIWA_AUDIO_REPORT.md`) are built from real weapon recordings in Still North Media's "Medieval
  sound effects" library (katana draws, sheaths, swings and blade-on-blade strikes; CC0, no rights reserved, from
  [OpenGameArt: weapon textures](https://opengameart.org/content/medieval-sound-effects-weapon-textures) and
  [weapon impacts](https://opengameart.org/content/medieval-sound-effects-weapon-impacts)), layered with synthesised
  body hits. The raw library isn't kept here: `python3 tools/sfx_library.py fetch` downloads it into a cache
  (`~/.cache/jjk-sfx`, or `JJK_SFX_CACHE`) before regenerating. Thanks to Still North Media and their Kickstarter backers.
- `DomainCinematicClientTest` (opt-in, with `build/cinematic.txt` choosing the scenes) records every domain, both clashes
  and the True Love Beam into the camera with the game frozen and each tick drawn at several sub-tick moments;
  `tools/make_domain_cinematic.py` rebuilds that into a 60 fps film (a hook, the disclaimer cards, each scene, the beam
  out to white) and `tools/make_domain_soundtrack.py` scores it with the JJS soundtrack, each theme and hit landing on
  the picture's flashes. Mux them with ffmpeg: the film itself is silent.
