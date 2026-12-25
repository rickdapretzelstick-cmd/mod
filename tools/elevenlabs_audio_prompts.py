#!/usr/bin/env python3
"""Every sound in the mod, described for ElevenLabs, so the whole soundtrack can be made original.

    python3 tools/elevenlabs_audio_prompts.py      # writes docs/ELEVENLABS_AUDIO_PROMPTS.md and docs/elevenlabs_audio_prompts.csv

Each entry: (sound name, seconds, kind, what happens in the game, the prompt). Kinds:
  sfx   - ElevenLabs Sound Effects (text to sound effect)
  loop  - Sound Effects with looping on (a bed that plays under something)
  music - Eleven Music (instrumental)
  voice - a spoken line: Voice Design for an ORIGINAL voice, then text to speech (never imitate a real actor)

It checks the list against ModSounds.NAMES, so a sound added to the mod without a prompt here is reported.
"""
import csv
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
STYLE = ('Anime fighting game sound effect, punchy and clean, tight start with no silence before it, '
         'no music, no voices unless described.')

S = []  # (group, name, seconds, kind, context, prompt)


def g(group, *rows):
    for r in rows:
        S.append((group,) + r)


# ---------------------------------------------------------------------------------------------------------------------
g('Shared combat (every character)',
  ('swing', 0.5, 'sfx', 'An M1 swing that misses or starts.', 'A fast fist swinging through the air: a short sharp whoosh.'),
  ('swing_heavy', 0.8, 'sfx', 'A finisher or launcher swing.', 'A heavy, wide arm swing tearing through the air: a deep whoosh with weight.'),
  ('hit_light', 0.5, 'sfx', 'A normal M1 landing.', 'A quick punch landing on a body: a tight, meaty thump with a crisp snap on top.'),
  ('hit_heavy', 0.8, 'sfx', 'The 4th M1 / a heavy blow landing.', 'A heavy punch landing hard on a body: a deep thud with a cracking impact and a short rumble tail.'),
  ('hit_slam', 1.2, 'sfx', 'A downslam driving someone into the ground.', 'A body slammed into stone ground from above: a big crunching thud, debris crackle, low rumble.'),
  ('block', 0.5, 'sfx', 'A hit blocked by a guard.', 'A punch stopped by crossed forearms: a dull padded knock with a short shove of air.'),
  ('parry', 0.7, 'sfx', 'A perfectly timed guard (parry).', 'A clean parry: a bright ringing clang-like smack and a quick shimmering sweep upward.'),
  ('guard_break', 1.0, 'sfx', 'A guard shattered by too many hits.', 'A guard breaking: a hard crack like splitting wood and glass at once, then a stagger whoosh.'),
  ('dash', 0.5, 'sfx', 'A dash in any direction.', 'A quick body dash: a short burst of rushing air and a scuff of feet on stone.'),
  ('side_dash', 0.5, 'sfx', 'A side dash.', 'A fast sideways step-dash: a crisp swish of air and a light skid.'),
  ('ground_impact', 1.0, 'sfx', 'Landing hard / a body hitting the floor.', 'A heavy landing on stone: a deep thump with gravel scatter.'),
  ('ragdoll_fall', 1.0, 'sfx', 'A ragdolled body hitting the ground.', 'A limp body tumbling onto the ground: two soft heavy thuds and a scrape.'),
  ('heavy_charge', 1.5, 'sfx', 'Charging a strong attack (kept for kits that still use it).', 'Energy gathering in a clenched fist: a rising hum with crackling static, building tension.'),
  ('no_energy', 0.6, 'sfx', 'Trying a move without enough cursed energy.', 'A dry failed fizzle: a short muted electric sputter, like a spark that won\'t catch.'),
  ('awaken', 2.5, 'sfx', 'Any Awakening starting.', 'A surge of power awakening: a deep rising boom, a swelling roar of energy and a bright shimmering burst at the peak.'),
  ('awaken_end', 1.5, 'sfx', 'An Awakening running out.', 'Power draining away: a descending whoosh and a fading low hum, deflating.'),
  ('awaken_grab', 1.5, 'sfx', 'The Awakening cut-in grab.', 'A dramatic cut-in sting: a sharp whoosh into a heavy impact hit and a short reverberating tail.'),
  ('finisher', 2.0, 'sfx', 'A finishing blow that kills.', 'A final, fatal blow: a huge impact boom with a cracking echo and a long ringing tail, cinematic.'),
  ('max_charge', 1.2, 'sfx', 'A held move reaching full charge.', 'A charge completing: a quick rising whine that snaps into a bright chime-like ping.'),
  ('black_flash', 1.8, 'sfx', 'A Black Flash (a perfectly timed blow, space distorts).', 'A distorted impact where reality cracks: a sharp punch, a black electric crackle, a reverse-reverb whoosh and a heavy bass thump.'),
  ('black_flash_chain', 1.5, 'sfx', 'A Black Flash chained into another.', 'A second distorted impact, faster: punch, black lightning crackle, quick bass hit.'),
  ('black_flash_windup', 0.8, 'sfx', 'The moment a Black Flash can be timed.', 'A tense electric flicker: a short crackle of black lightning and a held breath of air.'),
  ('black_flash_heavy', 2.5, 'sfx', 'A heavy, final Black Flash.', 'An enormous distorted impact: a massive punch, black lightning tearing outward, a deep sub-bass boom and debris.'),
  ('kokusen', 2.0, 'sfx', 'The 4th Black Flash in a chain ("KOKUSEN").', 'A colossal reality-cracking blow: a sharp crack, a black lightning storm burst and a sub-bass drop.'),
)

g('Impact kit (shared hit layers)',
  ('kit_hit_light', 0.5, 'sfx', 'A layer under light hits.', 'A tight close-up punch impact: dry thump, cloth snap.'),
  ('kit_hit_heavy', 0.8, 'sfx', 'A layer under heavy hits.', 'A thick heavy body impact: low thud, crack, short air push.'),
  ('kit_slam', 1.2, 'sfx', 'A layer under slams.', 'A body slammed into the ground: crunch, thud, small debris.'),
  ('kit_uppercut', 0.8, 'sfx', 'A layer under uppercuts.', 'An upward punch connecting and lifting: a rising whoosh into a sharp smack.'),
  ('kit_crush', 1.0, 'sfx', 'A layer under crushing blows.', 'A crushing pressure impact: a squeeze, a crack, a deep thump.'),
  ('kit_shockwave', 1.5, 'sfx', 'A layer under ground shockwaves.', 'A shockwave rippling across the ground: a booming thump with a rolling rumble outward.'),
)

g('Beam / domain clashes',
  ('clash_start', 2.0, 'sfx', 'Two beams or domains collide and a clash begins.', 'Two huge energy beams colliding: a roaring crash of energy, crackling and grinding against each other.'),
  ('clash_countdown', 0.5, 'sfx', 'Each beat of the clash countdown.', 'A tense countdown tick: a short deep drum hit with a metallic edge.'),
  ('clash_beat', 0.3, 'sfx', 'The rhythm beat during a clash.', 'A single crisp rhythm beat: a tight kick drum with a click on top.'),
  ('clash_hit', 0.5, 'sfx', 'Hitting a clash beat on time.', 'A successful timed press: a bright punchy hit with a sparkle.'),
  ('clash_perfect', 0.8, 'sfx', 'A perfect clash press.', 'A perfect hit: a bright crystalline chime layered on a strong punch.'),
  ('clash_miss', 0.6, 'sfx', 'Missing a clash beat.', 'A missed beat: a dull thud and a short descending buzz.'),
  ('clash_win', 2.5, 'sfx', 'Winning the clash.', 'A clash won: the beams surge and burst, a triumphant energy explosion with a long tail.'),
  ('clash_music', 90, 'music', 'Music during a beam / domain clash (rhythm game).', 'Intense instrumental anime battle music, 140 BPM, driving drums on every beat, distorted bass, rising synth stabs, constant urgency, loopable.'),
  ('domain_clash', 3.0, 'sfx', 'Two domains clashing.', 'Two domains grinding into each other: a deep rumbling roar, cracking space, a rising whine of pressure.'),
)

g('Domains (shared)',
  ('domain_charge', 2.0, 'sfx', 'The hand sign before a domain.', 'A hand sign forming: a quiet focused rush of energy rising into a held, trembling hum.'),
  ('domain_expand', 3.0, 'sfx', 'A domain expanding.', 'A barrier expanding outward: a deep whoosh swelling into a huge resonant boom, reality folding.'),
  ('domain_ambient', 15, 'loop', 'The air inside a domain.', 'An eerie enclosed space: a low resonant drone with faint distant shimmering tones, seamless loop.'),
  ('domain_collapse', 2.5, 'sfx', 'A domain ending.', 'A domain collapsing: glassy cracking, a descending rumble, then a hollow rush of air.'),
  ('domain_surehit', 1.0, 'sfx', 'A domain\'s sure-hit landing.', 'An unavoidable hit striking: a sharp metallic ping and a heavy body thud.'),
  ('domain_block', 1.0, 'sfx', 'A domain\'s barrier stopping something.', 'Something hitting an invisible barrier: a deep glassy thunk with a ringing hum.'),
)

# ---------------------------------------------------------------------------------------------------------------------
g('Gojo — Honored One',
  ('infinity_on', 1.0, 'sfx', 'Infinity (Limitless) turning on.', 'A soft high shimmer rising into a calm resonant tone, like the air going perfectly still.'),
  ('infinity_off', 0.8, 'sfx', 'Infinity turning off.', 'A shimmering tone falling away into silence.'),
  ('infinity_ripple', 0.6, 'sfx', 'An attack stopped by Infinity.', 'An attack freezing in midair: a soft glassy ripple with a slowed-down whoosh.'),
  ('infinity_hold', 6, 'loop', 'Something held still by Infinity.', 'A faint, steady high-pitched hum with gentle glassy shimmering, seamless loop.'),
  ('blue_cast', 0.8, 'sfx', 'Lapse Blue cast.', 'A small sphere of attraction appearing: a quick inward suck of air and a deep blue hum.'),
  ('blue_spawn', 1.0, 'sfx', 'The blue orb appearing.', 'A vortex forming: a deep inward whoosh pulling air in, with a low pulsing hum.'),
  ('blue_hum', 6, 'loop', 'The blue orb pulling.', 'A deep swirling vortex: a low pulsing hum with air rushing inward, seamless loop.'),
  ('blue_collapse', 1.2, 'sfx', 'The blue orb ending.', 'A vortex imploding: a sharp inward rush ending in a dull thump.'),
  ('max_blue_wind', 3.0, 'sfx', 'Lapse Blue MAX forming.', 'A massive vortex winding up: roaring wind spiralling inward, rising in pitch.'),
  ('max_blue_hum', 10, 'loop', 'Lapse Blue MAX steering.', 'A huge vortex: deep roaring wind and crackling blue energy, seamless loop.'),
  ('max_blue_absorb', 1.5, 'sfx', 'Lapse Blue MAX swallowing a target.', 'A body sucked into a vortex: a violent inward rush and a crunching thud.'),
  ('max_blue_collapse', 2.0, 'sfx', 'Lapse Blue MAX ending.', 'A giant vortex collapsing in on itself: a heavy implosion boom and debris falling.'),
  ('red_charge', 1.2, 'sfx', 'Reversal Red wind-up.', 'Repelling energy charging at a fingertip: a rising crackling whine with an outward pressure.'),
  ('red_fire', 0.8, 'sfx', 'Reversal Red fired.', 'A red orb launched: a sharp outward blast and a fast fizzing travel whoosh.'),
  ('red_explosion', 2.0, 'sfx', 'Reversal Red bursting.', 'A repulsion blast: a punchy explosion that pushes outward, a crack and a rolling boom.'),
  ('red_amplified', 1.5, 'sfx', 'Red fired point-blank / amplified.', 'A point-blank repulsion blast: a huge sharp crack and a violent outward shockwave.'),
  ('red_compress', 1.2, 'sfx', 'Red MAX compressing.', 'Energy compressing tighter and tighter: a rising, straining electric whine.'),
  ('max_red_charge', 1.5, 'sfx', 'Reversal Red MAX charging.', 'A massive repulsion charge: a deep rising roar of energy with crackling red sparks.'),
  ('max_red_fire', 1.0, 'sfx', 'Reversal Red MAX fired.', 'A piercing red beam-orb fired: a cannon-like blast and a screaming travel whoosh.'),
  ('max_red_explosion', 2.5, 'sfx', 'Reversal Red MAX impact.', 'A huge repulsion explosion: a massive crack, a deep boom and a long rumble.'),
  ('red_max_blackflash', 2.0, 'sfx', 'Red MAX rebounding into a Black Flash.', 'A rebound into a reality-cracking punch: a whoosh, black lightning crackle and a deep bass impact.'),
  ('purple_form', 2.5, 'sfx', 'Hollow Purple: Blue and Red forming in each hand.', 'Two opposite energies charging: a deep vortex hum on one side and a crackling whine on the other, growing.'),
  ('purple_fusion', 2.0, 'sfx', 'Blue and Red colliding into Purple.', 'Two energies fusing: a violent crackling collision, magenta lightning, a rising pressure whine.'),
  ('purple_fire', 1.5, 'sfx', 'Hollow Purple fired.', 'An imaginary mass launched: a huge deep blast, a sudden vacuum of sound and a roaring forward rush.'),
  ('purple_travel', 4, 'loop', 'Hollow Purple travelling, erasing everything.', 'A massive erasing sphere moving: a deep grinding roar, crackling energy and crumbling debris, seamless loop.'),
  ('purple_end', 2.0, 'sfx', 'Hollow Purple fading out.', 'A massive energy fading: a long deep whoosh dispersing into a hollow ring.'),
  ('purple_collision', 2.0, 'sfx', 'Unlimited Purple: Red tearing into the Blue orb.', 'Two massive energies colliding: a black-frame impact crack, magenta lightning storm, a sub-bass drop.'),
  ('unlimited_purple_start', 3.0, 'sfx', 'Unlimited Purple swelling (three seconds before it detonates).', 'A colossal core swelling: a deep rising rumble, crackling lightning spreading out, a long building whine.'),
  ('unlimited_purple_explode', 4.0, 'sfx', 'Unlimited Purple detonating (a 48-block crater).', 'A world-erasing detonation: an enormous whiteout boom, a long crushing roar, debris raining and a ringing tail.'),
  ('purple_music', 60, 'music', 'Hollow Purple / Unlimited Purple theme.', 'Dramatic instrumental anime climax music: choir-like pads, slow powerful drums, a rising string melody, awe and dread.'),
  ('teleport', 0.6, 'sfx', 'Limitless teleport.', 'An instant teleport: a sharp glassy snap and a tiny implosion of air.'),
  ('teleport_out', 0.5, 'sfx', 'Vanishing.', 'A body vanishing: a quick inward pop of air with a faint glassy shimmer.'),
  ('teleport_in', 0.5, 'sfx', 'Appearing.', 'A body appearing: a quick outward pop of air with a glassy snap.'),
  ('twofold_swing1', 0.6, 'sfx', 'Twofold Kick: the rising kick.', 'A fast rising kick: a sharp upward whoosh.'),
  ('twofold_swing2', 0.6, 'sfx', 'Twofold Kick: the second kick.', 'A second, stronger kick: a whipping whoosh.'),
  ('twofold_hit1', 0.6, 'sfx', 'Twofold Kick: first kick landing.', 'A kick landing under the chin: a sharp smack lifting upward.'),
  ('twofold_hit2', 0.8, 'sfx', 'Twofold Kick: second kick landing.', 'A powerful kick landing: a heavy smack and an upward air burst.'),
  ('face_grater_drag', 2.0, 'sfx', 'Face Grater: dragging a face along the floor.', 'A body dragged face-down across stone: a long harsh grinding scrape.'),
  ('face_grater_throw', 0.8, 'sfx', 'Face Grater: the toss.', 'A body flung away: a heavy whoosh and a thud.'),
  ('uv_music', 60, 'music', 'Infinite Void (Gojo\'s domain) theme.', 'Ethereal instrumental music: vast cosmic synth pads, slow shimmering arpeggios, a sense of infinite space and calm superiority.'),
  ('zero_two_open', 1.5, 'sfx', '0.2-second domain: Infinite Void for an instant.', 'A domain opening for a split second: a sudden vast whoosh into a frozen silence-like hum.'),
  ('zero_two_music', 30, 'music', '0.2 Domain rush.', 'Fast intense instrumental: racing drums, distorted synth, a frantic climax, 30 seconds.'),
  ('zero_two_hit', 0.5, 'sfx', '0.2 Domain rush hit.', 'A blindingly fast punch: a sharp smack with a quick whoosh.'),
  ('zero_two_barrage', 2.5, 'sfx', '0.2 Domain barrage.', 'A barrage of dozens of punches in two seconds: rapid machine-gun impacts.'),
  ('zero_two_boost', 1.0, 'sfx', '0.2 Domain speed boost.', 'A sudden burst of speed: a rising whoosh with a sonic snap.'),
  ('zero_two_slowdown', 1.5, 'sfx', '0.2 Domain time slowing.', 'Time slowing down: a descending, stretching whoosh with a deep warble.'),
  ('zero_two_breathe', 2.0, 'sfx', 'Gojo catching his breath after the rush.', 'A calm exhale after exertion: a soft breath out and a gentle settle of air (no words).'),
)

g('Hakari — Restless Gambler',
  ('ball_throw', 0.5, 'sfx', 'Reserve Balls: a steel ball flicked.', 'A small steel ball flicked hard: a sharp ping and a fast whistle.'),
  ('ball_hit', 0.5, 'sfx', 'The ball hitting someone.', 'A steel ball striking a body: a hard metallic clack with a thud.'),
  ('ball_ricochet', 0.5, 'sfx', 'The ball ricocheting off a wall.', 'A steel ball ricocheting off stone: a bright metallic ping-zing.'),
  ('shutter_rise', 0.8, 'sfx', 'Shutter Doors appearing.', 'Heavy metal shutter doors materialising: a quick rising metallic shimmer and a clank.'),
  ('shutter_slam', 1.0, 'sfx', 'Shutter Doors slamming shut.', 'Metal shutter doors slamming shut: a loud clanging slam with a rattle.'),
  ('shutter_divide', 1.0, 'sfx', 'The doors sliding shut under a target.', 'Two sliding metal doors meeting: a fast grinding slide and a hard clang.'),
  ('rough_charge', 1.5, 'sfx', 'Rough Energy wind-up.', 'Rough cursed energy building in a fist: a gritty rising crackle, like sparks on sandpaper.'),
  ('rough_impact', 1.2, 'sfx', 'Rough Energy punch landing.', 'A rough energy punch exploding on impact: a crunchy blast with gritty crackling sparks.'),
  ('rough_air', 1.2, 'sfx', 'Rough Energy stomp from the air.', 'A stomp from the air sending a shockwave: a heavy thud and a gritty energy burst outward.'),
  ('fever_kick', 0.6, 'sfx', 'Fever Breaker: the reaching kick.', 'A long reaching kick: a whipping whoosh and a smack.'),
  ('fever_rush', 1.0, 'sfx', 'Fever Breaker: rushing in.', 'A fast rush forward: a burst of rushing air and quick footsteps.'),
  ('fever_hit', 0.8, 'sfx', 'Fever Breaker dropkick landing.', 'A dropkick landing: a heavy double smack and a whoosh.'),
  ('fever_break', 1.2, 'sfx', 'Fever Breaker launching them.', 'A body launched through shutter doors: a heavy impact and a clattering metal crash.'),
  ('fever_crush', 1.2, 'sfx', 'Fever Crush: the axe kick.', 'An axe kick crushing a body between metal doors: a deep crunch and a metal clang.'),
  ('door_open', 0.8, 'sfx', 'Door Guard raised.', 'Metal shutter doors snapping up as a shield: a quick clanking rise.'),
  ('door_block', 0.6, 'sfx', 'Door Guard blocking a hit.', 'A blow hitting a metal shutter: a hollow clang.'),
  ('door_slam', 0.8, 'sfx', 'Door Guard counter punch through the doors.', 'A punch blasting through metal shutters: a bang and a clattering burst.'),
  ('gamble_visual', 0.8, 'sfx', 'A "visual" move counted in the domain.', 'A pachinko-style reward chime: a quick sparkling ding.'),
  ('gamble_spin', 3.0, 'loop', 'The slot reels spinning.', 'Slot machine reels spinning: fast rhythmic mechanical clicking and whirring, seamless loop.'),
  ('gamble_riichi', 2.0, 'sfx', 'A Riichi starting (the cut-in).', 'A pachinko riichi alarm: an excited rising jingle with flashing bell tones and a drum roll.'),
  ('gamble_signal', 1.0, 'sfx', 'A good-odds signal.', 'A lucky signal: bright ascending chimes and a sparkle.'),
  ('gamble_stop', 0.4, 'sfx', 'A reel stopping.', 'A slot reel stopping: a crisp mechanical clunk.'),
  ('gamble_miss', 1.2, 'sfx', 'A missed jackpot.', 'A slot machine miss: a deflating descending buzzer.'),
  ('jackpot', 3.0, 'sfx', 'JACKPOT!', 'A jackpot win: a triumphant fanfare of bells and chimes, a coin cascade and a big bright hit.'),
  ('jackpot_heal', 0.8, 'sfx', 'Jackpot healing a hit instantly.', 'Instant regeneration: a quick warm whoosh with a bright healing shimmer.'),
  ('jackpot_end', 2.0, 'sfx', 'Jackpot ending.', 'The jackpot ending: a slowing slot-machine wind-down and a soft final chime.'),
  ('lucky_hit', 0.4, 'sfx', 'Lucky Volley punches.', 'A fast punch in a flurry: a crisp smack.'),
  ('lucky_final', 1.0, 'sfx', 'Lucky Volley final swipe.', 'A big launching swipe: a heavy smack and a powerful whoosh.'),
  ('rushdown_rush', 1.5, 'sfx', 'Lucky Rushdown: the long run.', 'A sprinting rush: pounding fast footsteps and rushing wind.'),
  ('rushdown_grab', 1.0, 'sfx', 'Lucky Rushdown grab and drag.', 'Grabbing a leg and dragging a body: a grip, a scrape and a heavy throw.'),
  ('overwhelm_fist', 0.8, 'sfx', 'Overwhelming Luck: the rushing strike.', 'A rushing punch tossing someone: a whoosh and a heavy smack.'),
  ('overwhelm_swing', 0.6, 'sfx', 'Overwhelming Luck: the string of hits.', 'A fast heavy punch in a sequence: a whoosh into a thud.'),
  ('surge_dash', 0.6, 'sfx', 'Energy Surge dash punch.', 'A dash punch with an energy burst: a rushing whoosh into a crackling hit.'),
  ('surge_hit', 0.8, 'sfx', 'Energy Surge launching skyward.', 'An uppercut launching a body skyward: a powerful smack and an upward rush.'),
  ('surge_launch', 1.0, 'sfx', 'Energy Surge kick back down.', 'A kick from above driving a body down: a heavy smack and a falling whoosh.'),
  ('surge_vanish', 0.5, 'sfx', 'Energy Surge blink up.', 'A blink-teleport upward: a quick pop of air.'),
  ('surge_appear', 0.5, 'sfx', 'Energy Surge appearing above.', 'Appearing in the air: a quick snap of air.'),
  ('rhythm_beat', 0.3, 'sfx', 'Rhythm: each beat of the dance.', 'A single upbeat dance beat: a punchy kick drum with a clap.'),
  ('rhythm_tick', 0.2, 'sfx', 'Rhythm: the timing tick.', 'A tiny bright metronome tick.'),
  ('idg_ambient', 15, 'loop', 'Inside Idle Death Gamble.', 'A glowing white pachinko-parlour void: a soft electronic hum, faint distant slot machine chimes, seamless loop.'),
  ('idg_sealed', 2.0, 'sfx', 'Idle Death Gamble sealing.', 'A domain sealing: a bright whiteout whoosh and a heavy resonant door-like boom.'),
  ('idg_music', 80, 'music', 'Idle Death Gamble theme (the domain).', 'Upbeat instrumental pachinko-parlour music, 128 BPM, flashy synth arpeggios, funky bass, casino excitement, loopable.'),
  ('jackpot_music', 100, 'music', 'Jackpot theme (100 seconds of Jackpot).', 'High-energy celebratory instrumental dance music, 128 BPM, four-on-the-floor kick, bright synth leads, a feeling of unstoppable luck, loopable.'),
)

g('Yuji — Vessel',
  ('cursed_strikes_start', 0.8, 'sfx', 'Cursed Strikes: eyes glow, he slides in.', 'A burst of red energy and a sliding rush across the ground.'),
  ('cursed_strikes_slide', 1.0, 'sfx', 'Cursed Strikes slide.', 'A fast slide on stone: a gritty scrape and rushing air.'),
  ('cursed_strikes_hit', 0.3, 'sfx', 'Cursed Strikes flurry punch.', 'One punch in a fast flurry: a tight smack.'),
  ('cursed_strikes_spin', 0.6, 'sfx', 'Cursed Strikes spin kick.', 'A spinning kick: a circular whoosh.'),
  ('cursed_strikes_impact', 0.8, 'sfx', 'Cursed Strikes calf kick / finish.', 'A low kick stunning someone: a hard smack and a crunch.'),
  ('crushing_charge', 1.5, 'sfx', 'Crushing Blow charging.', 'Cursed energy charging in a fist: a rising rumble with crackling.'),
  ('crushing_fist', 0.8, 'sfx', 'Crushing Blow grab and slam.', 'Grabbing and slamming a body: a grip, a whoosh and a heavy slam.'),
  ('crushing_impact', 1.5, 'sfx', 'Crushing Blow hitting the floor.', 'A fist striking the ground: a heavy boom, cracking stone and a shockwave.'),
  ('crushing_hit', 0.8, 'sfx', 'Crushing Blow flinging skyward.', 'A body flung skyward: a powerful smack and a whoosh up.'),
  ('divergent_charge', 0.8, 'sfx', 'Divergent Fist wind-up.', 'A punch gathering energy: a short rising hum.'),
  ('divergent', 0.6, 'sfx', 'Divergent Fist blow.', 'A punch landing: a smack.'),
  ('divergent_hit', 1.0, 'sfx', 'Divergent Fist: the delayed energy hit a beat later.', 'A delayed second impact: a dull thud followed by a booming echo of energy.'),
  ('manji_startup', 0.6, 'sfx', 'Manji Kick counter stance.', 'Settling into a counter stance: a quick tense swish.'),
  ('manji_dodge', 0.5, 'sfx', 'Manji Kick dodging a projectile.', 'A quick dodge: a sharp swish.'),
  ('manji_swing', 0.6, 'sfx', 'Manji Kick: the roundhouse.', 'An upward roundhouse kick: a whipping whoosh.'),
  ('manji_slam', 1.0, 'sfx', 'Manji Kick finisher slam.', 'A leg lock, spin and slam: a whoosh and a heavy slam.'),
  ('manji_crush', 1.0, 'sfx', 'Manji Kick finisher crush.', 'A crushing slam: a deep crunch and a thud.'),
  ('rush_start', 0.8, 'sfx', 'Rush: dashing at incredible speed.', 'A sonic dash: a sharp boom and a rushing wind.'),
  ('rush_hit', 0.6, 'sfx', 'Rush hitting.', 'A high-speed body hit: a heavy smack.'),
  ('rush_break', 0.8, 'sfx', 'Rush: knee skyward.', 'A knee to the face launching upward: a crunch and a whoosh up.'),
  ('rush_slam', 1.2, 'sfx', 'Rush: slammed back down.', 'A body slammed into the ground from above: a deep crash.'),
  ('entrusted_music', 60, 'music', 'Yuji\'s finishing-moment theme.', 'Emotional instrumental anime battle music: determined piano and strings over driving drums, rising and heroic.'),
)

g('Sukuna — King of Curses',
  ('sukuna_awaken', 3.0, 'sfx', 'Sukuna taking over.', 'A malevolent takeover: a deep distorted rumble, a heartbeat thump and a sinister rising hiss.'),
  ('dismantle_slash', 0.5, 'sfx', 'Dismantle: an invisible slash.', 'An invisible blade slash: a razor-thin high whistle and a clean cut.'),
  ('dismantle_spin', 0.8, 'sfx', 'Dismantle in the air (flip and slash).', 'A spinning flip into a long slash: a whoosh and a sharp slicing whistle.'),
  ('dismantle_finish', 1.0, 'sfx', 'Dismantle finishing a target.', 'A final cutting slash: a sharp slice and a wet cut.'),
  ('open_hands', 1.5, 'sfx', 'Open: fire in his hands.', 'Fire igniting in open palms: a soft whoosh of flame with crackling.'),
  ('open_clap', 0.6, 'sfx', 'Open: the clap.', 'A sharp hand clap with a burst of fire.'),
  ('open_arrow', 1.5, 'sfx', 'Open: a bow of fire drawn.', 'A flaming bow drawn back: a creaking tension and a roaring flame.'),
  ('open_idle', 4, 'loop', 'Open: fire held.', 'A steady roaring flame, seamless loop.'),
  ('open_fire', 1.0, 'sfx', 'Open: the arrow loosed.', 'A fiery arrow loosed: a twang and a roaring rush of fire.'),
  ('open_explode', 4.0, 'sfx', 'Open: the pillar of flame and firestorm.', 'A massive pillar of fire erupting: a huge whoomp, roaring flames and a spreading firestorm rumble.'),
  ('shrine_voice', 3.0, 'voice', 'Sukuna names his domain.', 'A deep, cold, menacing original male voice, slow and calm, says: "Domain Expansion. Malevolent Shrine."'),
  ('shrine_expand', 3.0, 'sfx', 'Malevolent Shrine expanding.', 'A sinister domain expanding: a deep groaning boom, distant temple bells and a dark rush.'),
  ('shrine_ring', 2.0, 'sfx', 'The shrine\'s colour flooding in.', 'A low temple bell ring with a dark resonant hum.'),
  ('shrine_ready', 1.0, 'sfx', 'The shrine\'s slashes starting.', 'A blade being readied: a sharp metallic ring.'),
  ('shrine_splash', 0.6, 'sfx', 'Slashes landing in the shrine.', 'Many fast cuts at once: a flurry of sharp slicing whistles.'),
  ('shrine_music', 60, 'music', 'Malevolent Shrine theme.', 'Dark instrumental music: ominous taiko drums, low brass drones, eerie traditional Japanese flutes, menace and dread.'),
  ('wcs_line', 1.5, 'voice', 'World Cutting Slash chant (generic).', 'A deep, cold original male voice says calmly: "Dismantle."'),
  ('wcs_line_1', 1.5, 'voice', 'World Cutting Slash chant 1.', 'A deep, cold original male voice says slowly: "Scale of the dragon."'),
  ('wcs_line_2', 1.0, 'voice', 'World Cutting Slash chant 2.', 'A deep, cold original male voice says: "Recoil."'),
  ('wcs_line_3', 1.5, 'voice', 'World Cutting Slash chant 3.', 'A deep, cold original male voice says: "Twin meteors."'),
)

g('Yuta — Cursed Partners',
  ('yuta_swing_1', 0.4, 'sfx', 'Katana M1 swing 1.', 'A fast katana slash through the air: a sharp thin whoosh.'),
  ('yuta_swing_2', 0.4, 'sfx', 'Katana M1 swing 2.', 'A fast katana slash: a sharp whoosh, slightly lower.'),
  ('yuta_swing_3', 0.4, 'sfx', 'Katana M1 swing 3.', 'A katana slash: a crisp whoosh.'),
  ('yuta_swing_4', 0.6, 'sfx', 'Katana M1 swing 4 (finisher).', 'A big katana swing: a long heavy whoosh.'),
  ('yuta_hit_1', 0.4, 'sfx', 'Katana hit 1.', 'A katana cutting a body: a sharp slice and a thud.'),
  ('yuta_hit_2', 0.4, 'sfx', 'Katana hit 2.', 'A katana cut: a slice.'),
  ('yuta_hit_3', 0.4, 'sfx', 'Katana hit 3.', 'A katana cut: a quick slice and a smack.'),
  ('yuta_hit_down', 0.8, 'sfx', 'Katana downslam.', 'A downward katana strike slamming someone into the ground: a slice and a heavy thud.'),
  ('yuta_hit_up', 0.8, 'sfx', 'Katana uppercut.', 'An upward katana slash launching: a rising slice.'),
  ('yuta_metal_hit_1', 0.5, 'sfx', 'Steel arm punch 1 (True Love).', 'A punch from a steel-cased arm: a metallic clank and a thud.'),
  ('yuta_metal_hit_2', 0.5, 'sfx', 'Steel arm punch 2.', 'A steel-cased punch: a heavy metallic clank.'),
  ('yuta_metal_hit_3', 0.5, 'sfx', 'Steel arm punch 3.', 'A steel-cased punch: a clanging thud.'),
  ('yuta_heavy_hit', 0.8, 'sfx', 'Heavy katana / steel blow.', 'A heavy blow: a metallic slam and a deep thud.'),
  ('yuta_slam', 1.0, 'sfx', 'A slam into the ground.', 'A body slammed down: a crash and debris.'),
  ('yuta_crush', 1.0, 'sfx', 'A crushing blow.', 'A crushing hit: a crunch and a thump.'),
  ('severing_start', 0.8, 'sfx', 'Severing Path: the slide.', 'A sliding katana sweep along the floor: a scraping slide and a low blade whoosh.'),
  ('severing_swing_1', 0.4, 'sfx', 'Severing Path swing 1.', 'A quick katana swing: a sharp whoosh.'),
  ('severing_swing_2', 0.4, 'sfx', 'Severing Path swing 2.', 'A quick katana swing: a sharp whoosh.'),
  ('severing_swing_3', 0.5, 'sfx', 'Severing Path swing 3 (launch).', 'A big rising katana swing: a heavy whoosh.'),
  ('severing_hit_1', 0.4, 'sfx', 'Severing Path hit 1.', 'A katana cut: a slice.'),
  ('severing_hit_2', 0.4, 'sfx', 'Severing Path hit 2.', 'A katana cut: a slice.'),
  ('severing_hit_3', 0.4, 'sfx', 'Severing Path hit 3.', 'A katana cut: a slice and a thud.'),
  ('severing_hit_4', 0.8, 'sfx', 'Severing Path launch / beheading finisher.', 'A final katana cut launching: a sharp slice and a heavy whoosh.'),
  ('veilstep', 0.6, 'sfx', 'Veilstep back roll.', 'A quick backward roll: a cloth swish and a light thud.'),
  ('resolute_grab', 0.5, 'sfx', 'Resolute Slash: vanishing mid-swing.', 'Vanishing mid-swing: a blade whoosh cut off by a pop of air.'),
  ('resolute_leap', 0.5, 'sfx', 'Resolute Slash: reappearing.', 'Reappearing behind someone: a sharp snap of air.'),
  ('resolute_swing', 0.5, 'sfx', 'Resolute Slash swing.', 'A katana slash at the neck: a fast sharp whoosh.'),
  ('resolute_slash', 0.6, 'sfx', 'Resolute Slash landing.', 'A clean katana cut: a sharp slice with a metallic ring.'),
  ('resolute_bf_windup', 0.8, 'sfx', 'Resolute Black Flash wind-up.', 'A black flash charging: a flicker of black lightning.'),
  ('resolute_bf_land', 1.5, 'sfx', 'Resolute Black Flash landing.', 'A reality-cracking blow: a punch, black lightning crackle and a bass boom.'),
  ('resolute_bf_finish', 2.0, 'sfx', 'Resolute Black Flash finisher.', 'A huge distorted impact with a long ringing tail.'),
  ('outburst_start', 0.6, 'sfx', 'Outburst: hand on the sheathed katana.', 'A hand gripping a sheathed katana: a soft click and a tense hum.'),
  ('outburst_charge', 3.0, 'loop', 'Outburst: energy pouring in (held).', 'Cursed energy building around a sheathed blade: a rising pulsing hum with crackling, seamless loop.'),
  ('outburst_swing', 0.6, 'sfx', 'Outburst: the draw.', 'A lightning-fast katana draw: a sharp ring of steel and a whoosh.'),
  ('outburst_explosion', 2.0, 'sfx', 'Outburst: the burst.', 'A burst of cursed energy around a swordsman: a punchy explosion throwing everyone up.'),
  ('outburst_hit', 0.6, 'sfx', 'Outburst hitting someone.', 'A blast hitting a body: a heavy thud.'),
  ('outburst_parry', 0.8, 'sfx', 'Outburst counter parry.', 'A sword parry: a bright clang and a repelling whoosh.'),
  ('second_wind_dash', 0.6, 'sfx', 'Second Wind rush.', 'A fast rush forward: a burst of air.'),
  ('second_wind_grab', 1.0, 'sfx', 'Second Wind face grab and slam.', 'Grabbing a face and slamming it into the floor: a grip and a heavy crash.'),
  ('rika_summon', 2.0, 'sfx', 'Rika manifesting.', 'A huge curse manifesting: a deep distorted rumble, a heavy breath and a dark swelling whoosh.'),
  ('rika_voice', 1.5, 'voice', 'Rika\'s cry.', 'A huge, distorted, monstrous yet childlike creature lets out a short eerie cry (no words), original creature voice.'),
  ('rika_move', 1.0, 'sfx', 'Rika flying about.', 'A huge creature moving through the air: a heavy whoosh of wind.'),
  ('rika_launch', 0.8, 'sfx', 'Rika Launch boost.', 'A sudden boost forward: a powerful whoosh.'),
  ('rika_haymaker', 1.2, 'sfx', 'Rika Haymaker.', 'A slow, massive punch from a giant creature: a deep whoosh and a booming impact.'),
  ('rika_throw_start', 1.0, 'sfx', 'Rika Throw: picking Yuta up.', 'A giant hand lifting someone: a heavy grab and a rush of air.'),
  ('rika_throw_finish', 1.0, 'sfx', 'Rika Throw: the hurl.', 'Hurling a body: a huge whoosh.'),
  ('true_love_start', 3.0, 'sfx', 'True Love: the ring put on, Rika fully manifests.', 'A dark, emotional transformation: a necklace snapping, a ring sliding on, then a deep swelling roar of power.'),
  ('true_love_ring', 1.5, 'sfx', 'The ring glowing.', 'A ring glowing with power: a soft bright chime and a warm hum.'),
  ('true_love_arm', 1.2, 'sfx', 'Rika wrapping a steel casing around his arm.', 'Metal plates locking around an arm: interlocking clanks and a heavy clamp.'),
  ('elbow_dash', 0.6, 'sfx', 'Elbow Rush dash.', 'A fast dash into an elbow: a rushing whoosh.'),
  ('elbow_hit', 0.6, 'sfx', 'Elbow Rush elbow.', 'An elbow strike landing: a sharp heavy smack.'),
  ('elbow_teleport', 0.5, 'sfx', 'Elbow Rush: appearing behind.', 'Appearing behind someone: a snap of air.'),
  ('elbow_barrage', 2.0, 'sfx', 'Elbow Rush barrage with Rika.', 'A barrage of heavy punches from two attackers: rapid deep impacts.'),
  ('elbow_final', 1.0, 'sfx', 'Elbow Rush final blow.', 'A final launching blow: a huge smack and a whoosh.'),
  ('speech_start', 0.8, 'sfx', 'Cursed Speech starting.', 'A voice about to be unleashed: a sharp intake and a low ominous hum.'),
  ('speech_dont_move', 1.5, 'voice', 'Cursed Speech: "Don\'t move!"', 'A young original male voice, layered with a deep distorted echo, commands: "Don\'t move!"'),
  ('speech_plummet', 1.5, 'voice', 'Cursed Speech: "Plummet!"', 'A young original male voice with a deep distorted echo commands: "Plummet!"'),
  ('speech_die', 1.5, 'voice', 'Cursed Speech: "Die."', 'A young original male voice with a deep distorted echo, cold, says: "Die."'),
  ('ripple_start', 1.0, 'sfx', 'Energy Ripple: the katana driven into the floor.', 'A sword stabbed into stone: a sharp metallic stab and a building hum.'),
  ('ripple_bomb', 2.0, 'sfx', 'Energy Ripple: the dome of energy.', 'A dome of energy blasting outward: a deep pulse boom pushing everything away.'),
  ('fakeout_swing', 0.5, 'sfx', 'Fakeout swing.', 'A sudden katana swing: a sharp whoosh.'),
  ('fakeout_hit', 0.5, 'sfx', 'Fakeout hit.', 'A katana cut: a slice.'),
  ('fakeout_burst', 1.2, 'sfx', 'Fakeout: energy bursting inside them.', 'Energy bursting from inside a body: a muffled thump into an explosive crack.'),
  ('tlb_charge', 3.0, 'sfx', 'True Love Beam charging (a pink orb, Rika\'s jaw opening).', 'A massive beam charging: a deep rising whine, crackling energy and a monstrous inhale.'),
  ('tlb_power', 5.0, 'sfx', 'True Love Beam firing (5 seconds).', 'An enormous energy beam firing: a roaring torrent of energy with surging pulses and crackling lightning.'),
  ('tlb_small', 1.5, 'sfx', 'The quick beam from his hands.', 'A quick energy beam fired from the hands: a sharp blast and a short roaring burst.'),
  ('aml_voice', 3.0, 'voice', 'Yuta names his domain.', 'A calm, determined young original male voice says: "Domain Expansion. Authentic Mutual Love."'),
  ('aml_start', 3.0, 'sfx', 'Authentic Mutual Love expanding.', 'A solemn domain opening: a deep rumble, stone rising, distant wind and blades ringing.'),
  ('aml_music', 45, 'music', 'Authentic Mutual Love theme.', 'Melancholic yet powerful instrumental: haunting choir, strings and slow heavy drums, love and grief.'),
  ('aml_sword_ground', 1.0, 'sfx', 'A blade landing in the stone.', 'A sword falling from the sky and stabbing into stone: a whistle and a ringing clang.'),
  ('aml_pickup', 0.6, 'sfx', 'Taking up a blade.', 'Pulling a sword from stone: a scrape and a bright ring.'),
  ('aml_run_slash', 1.0, 'sfx', 'Running at the nearest enemy and swinging.', 'A charging run into a katana slash: fast footsteps and a sharp whoosh.'),
  ('aml_cleave', 0.8, 'sfx', 'Shrine technique: Cleave.', 'A heavy cleaving cut: a deep slice.'),
  ('aml_dismantle', 0.6, 'sfx', 'Shrine technique: Dismantle.', 'An invisible slash: a thin whistle and a cut.'),
  ('aml_glass', 2.0, 'sfx', 'Thin Ice Breaker: the sky breaks like ice.', 'The sky shattering like ice: a huge cracking and tinkling cascade of breaking glass.'),
  ('aml_clairvoyance', 1.5, 'sfx', 'Clairvoyance: a manga panel marks them.', 'A mysterious foresight cue: a soft shimmering chime and a page turning.'),
  ('aml_mini_rika', 1.2, 'sfx', 'Shikigami: flying Rika heads appear.', 'Small creatures appearing: three quick eerie pops and giggly chirps (no words).'),
  ('aml_mini_fly', 2.0, 'loop', 'Shikigami heads swarming.', 'Small flying creatures swarming: fluttering buzzing whooshes, seamless loop.'),
  ('jacobs_ladder', 4.0, 'sfx', 'Jacob\'s Ladder: a ray from the sky lifts them.', 'A divine ray descending: a rising angelic shimmer, a heavenly choir-like tone and a powerful final impact.'),
)

g('Ryu — True Cannon',
  ('ryu_granite_charge', 1.2, 'sfx', 'Granite Blast charging (held).', 'Energy charging in a pompadour cannon: a rising heavy hum with crackling.'),
  ('ryu_granite_fire', 0.8, 'sfx', 'Granite Blast tap.', 'A cannon-like energy blast: a punchy boom.'),
  ('ryu_granite_fire_hard', 1.2, 'sfx', 'Granite Blast fully charged.', 'A huge piercing energy cannon blast: a deep boom and a roaring travel.'),
  ('ryu_granite_hit', 0.8, 'sfx', 'Granite Blast hitting.', 'An energy blast hitting a body: a heavy explosive thud.'),
  ('ryu_weave', 0.5, 'sfx', 'Unsatisfied: weaving.', 'A quick dodge weave: a swish.'),
  ('ryu_unsat_dash', 0.6, 'sfx', 'Unsatisfied: dashing in.', 'A heavy dash forward: a rushing whoosh.'),
  ('ryu_hit_1', 0.5, 'sfx', 'Ryu M1 hit 1.', 'A heavy punch: a deep smack.'),
  ('ryu_hit_2', 0.5, 'sfx', 'Ryu M1 hit 2.', 'A heavy punch: a thick smack.'),
  ('ryu_hit_3', 0.6, 'sfx', 'Ryu M1 hit 3.', 'A heavy punch: a booming smack.'),
  ('ryu_final_hit_1', 1.0, 'sfx', 'Unsatisfied: the toss.', 'A final heavy blow tossing someone: a big smack and a whoosh.'),
  ('ryu_final_hit_2', 1.0, 'sfx', 'Unsatisfied: back clash.', 'A heavy back-to-back clash: a deep thud.'),
  ('ryu_helping_start', 0.6, 'sfx', 'Second Helping rushing in.', 'A heavy rush forward: rushing wind and stomping.'),
  ('ryu_helping_slam', 1.5, 'sfx', 'Second Helping slam into the floor.', 'Slamming a body into the floor: a huge crash, cracking ground and a bounce.'),
  ('ryu_helping_hit', 0.8, 'sfx', 'Second Helping hit.', 'A heavy hit: a deep smack.'),
  ('ryu_helping_air', 0.8, 'sfx', 'Second Helping in the air: the punch.', 'An aerial punch: a whoosh into a smack.'),
  ('ryu_helping_air_2', 1.0, 'sfx', 'Second Helping in the air: the delayed impact.', 'A delayed second impact: a thud then a booming echo.'),
  ('ryu_comb', 2.8, 'sfx', 'Restyle from 100%: combing his pompadour.', 'A comb drawn slowly through thick styled hair, several strokes, calm.'),
  ('ryu_hair', 1.0, 'sfx', 'Restyle: hair smoking/cooling.', 'Steam hissing off hot hair: a soft cooling hiss.'),
  ('ryu_sweet_comb', 1.5, 'sfx', 'Restyle: a quick comb stroke.', 'A quick confident comb stroke through hair.'),
  ('ryu_sweet', 0.8, 'sfx', 'Restyle done.', 'A satisfied little click and a short smooth whoosh.'),
  ('ryu_recovery', 1.5, 'sfx', 'Cooling down from overheat.', 'Steam venting and cooling: a long hiss easing off.'),
  ('ryu_ult_start', 2.5, 'sfx', 'Every Last Drop charging (fingertip).', 'An enormous charge at a fingertip: a deep rising roar and crackling energy.'),
  ('ryu_ult_fire', 5.0, 'sfx', 'Every Last Drop firing.', 'A colossal energy beam firing: a roaring torrent with surging pulses.'),
  ('ryu_ult_hit', 2.0, 'sfx', 'Every Last Drop hitting.', 'A colossal beam impact: a massive explosion and a long rumble.'),
  ('ryu_jingle', 2.0, 'sfx', 'Decadence starting.', 'A cool swaggering jingle sting: a short funky brass and bass hit.'),
  ('ryu_music', 90, 'music', 'Decadence theme.', 'Swaggering instrumental rock: driving drums, crunchy guitar riffs, a cocky groove, loopable.'),
  ('ryu_after_swing', 0.6, 'sfx', '"What are you after?": the swing.', 'A heavy swing: a deep whoosh.'),
  ('ryu_after_slam', 1.5, 'sfx', '"What are you after?": floor slam.', 'A body slammed into the floor: a massive crash.'),
  ('ryu_after_dash', 0.6, 'sfx', '"What are you after?": dash.', 'A heavy dash: rushing air.'),
  ('ryu_after_hit', 0.8, 'sfx', '"What are you after?": punch.', 'A devastating punch: a huge smack.'),
  ('ryu_after_first_hit', 0.6, 'sfx', '"What are you after?": first hit.', 'A heavy hit: a smack.'),
  ('ryu_after_dismember', 1.0, 'sfx', '"What are you after?": the launch.', 'A brutal launching blow: a crunch and a whoosh.'),
  ('ryu_noidea_start', 0.8, 'sfx', '"I had no idea...": armoured wind-up.', 'An armoured wind-up: a tense hum and cracking knuckles.'),
  ('ryu_noidea_hit', 0.6, 'sfx', '"I had no idea...": grab.', 'A grab: a grip and a thud.'),
  ('ryu_noidea_second', 0.5, 'sfx', '"I had no idea...": exchange punch.', 'A punch in a brutal exchange: a heavy smack.'),
  ('ryu_noidea_hit_1', 0.5, 'sfx', '"I had no idea...": exchange punch 2.', 'Another heavy punch: a smack.'),
  ('ryu_dessert_start', 0.8, 'sfx', '"This is what dessert is like!": start.', 'A confident start: a whoosh and a crack of knuckles.'),
  ('ryu_dessert_dash', 0.6, 'sfx', 'Dessert: dash.', 'A heavy dash: rushing air.'),
  ('ryu_dessert_hit', 0.5, 'sfx', 'Dessert: a blow.', 'A heavy blow: a smack.'),
  ('ryu_dessert_slide', 0.8, 'sfx', 'Dessert: slide.', 'A body sliding on stone: a scrape.'),
  ('ryu_dessert_long_hit', 1.2, 'sfx', 'Dessert: long blow.', 'A drawn-out heavy blow: a whoosh into a booming smack.'),
  ('ryu_dodge', 0.5, 'sfx', 'Dessert: dodge.', 'A quick dodge: a swish.'),
  ('ryu_dessert_impact', 1.0, 'sfx', 'Dessert: impact.', 'A heavy impact: a deep thud.'),
  ('ryu_dessert_final', 1.2, 'sfx', 'Dessert: the final push.', 'A final push sending someone flying: a huge smack and a whoosh.'),
  ('ryu_invited_windup', 1.0, 'sfx', '"You weren\'t invited.": wind-up.', 'A huge punch winding up: a deep rising hum.'),
  ('ryu_invited_swing', 0.8, 'sfx', '"You weren\'t invited.": the punch.', 'A massive punch: a deep heavy whoosh.'),
  ('ryu_invited_charge', 1.9, 'sfx', '"You weren\'t invited.": holding the charge.', 'A held charge building: a rising pulsing hum.'),
  ('ryu_invited_power_dash', 0.8, 'sfx', '"You weren\'t invited.": power dash.', 'A powerful dash: a booming rush.'),
  ('ryu_invited_full_charge', 1.2, 'sfx', '"You weren\'t invited.": full charge.', 'A charge maxing out: a sharp rising whine into a hit.'),
  ('ryu_invited_dash', 0.6, 'sfx', '"You weren\'t invited.": dash.', 'A dash: rushing air.'),
  ('ryu_invited_hit', 2.0, 'sfx', '"You weren\'t invited.": the wall flying as debris.', 'A punch sending a whole wall flying: a huge crash, crumbling stone and debris flying.'),
)

g('Miwa — New Shadow Style (already original; optional upgrades)',
  ('miwa_draw', 1.2, 'sfx', 'The stance released: one draw cuts everyone in the circle.', 'A katana drawn from a wooden scabbard at lightning speed: a sharp metallic shing ringing out.'),
  ('miwa_cut', 0.7, 'sfx', 'A cut landing (the snap after the draw, heavy hits).', 'A katana cutting cleanly through: a swift slice and a soft body impact.'),
  ('miwa_sheath', 0.9, 'sfx', 'The sword going home.', 'A katana slid into its scabbard: a short steel slide and a crisp click of the guard.'),
  ('miwa_stance', 0.6, 'sfx', 'Taking the stance (hand on the hilt).', 'The thumb easing a katana guard off its scabbard: a single small crisp click.'),
  ('miwa_perfect', 2.2, 'sfx', 'The Perfect Draw.', 'A hushed beat, then a perfect katana draw: a brilliant ringing shing, a heavy cut and a long steel ring.'),
  ('miwa_parry', 1.0, 'sfx', 'A parry.', 'Two katanas clashing: a bright sharp clang with a ringing tail.'),
  ('miwa_thrust', 0.35, 'sfx', 'The lunging thrust.', 'A fast blade thrust: a short piercing whoosh.'),
  ('miwa_kick', 0.5, 'sfx', 'The kick off the blade.', 'A powerful kick to the chest: a heavy thud.'),
  ('miwa_scabbard_throw', 0.6, 'sfx', 'Scabbard Toss.', 'A wooden scabbard spinning through the air: a whirring whoosh.'),
  ('miwa_scabbard_hit', 0.5, 'sfx', 'The scabbard hitting.', 'A lacquered wooden scabbard striking: a hollow wooden knock.'),
  ('miwa_step', 0.3, 'sfx', 'Iai Step.', 'A light quick sidestep: a soft foot scuff and cloth swish.'),
  ('miwa_swing', 0.5, 'sfx', 'An M1 swing.', 'A blindingly fast katana slash: a razor-sharp swish.'),
  ('miwa_hit', 0.5, 'sfx', 'An M1 landing.', 'A katana cut landing: a crisp slice and a soft thud.'),
  ('miwa_line', 0.4, 'sfx', 'The cut line hanging in the air.', 'A soft, short, high metallic ring fading quickly.'),
  ('miwa_cross', 0.3, 'sfx', 'Someone crossing her circle.', 'A crisp small metal tick.'),
  ('miwa_bite', 0.45, 'sfx', 'The blade biting into resistance.', 'A blade biting into a body and binding: a dull meaty chock with a strained steel shudder.'),
  ('miwa_through', 0.55, 'sfx', 'The blade driving through.', 'A blade tearing free through a body: a wet rip into a bright swish.'),
  ('miwa_yank', 0.9, 'sfx', 'The blade ripped out by the kick.', 'A sword ripped back out of a body: a wet tearing drag, steel scraping free, a bright ring.'),
  ('miwa_m1_draw', 0.35, 'sfx', 'The first M1 drawing the sword.', 'A quick katana draw: a short sharp rasp of steel.'),
  ('miwa_abs_start', 1.2, 'sfx', 'Absolute Batto Circle set.', 'A sword guard slammed onto its scabbard: one hard bright click with a clean glassy ring opening outward.'),
  ('miwa_abs_store', 0.25, 'sfx', 'A cut stored in the circle.', 'A tiny crisp glass or metal tick.'),
  ('miwa_abs_release', 1.2, 'sfx', 'Every stored cut let go at once.', 'A huge katana slash: a sharp steel sweep tearing through the air with a heavy cut.'),
  ('miwa_deflect', 1.0, 'sfx', 'A beam meeting the blade.', 'A heavy blow caught on a steel blade: a loud metallic clang.'),
  ('miwa_deflect_loop', 0.6, 'sfx', 'The beam grinding on the blade (repeated).', 'A burst of energy pounding against steel.'),
  ('miwa_abs_shatter', 1.2, 'sfx', 'The circle breaking.', 'Thick glass shattering at once into many bright pieces.'),
  ('miwa_abs_open', 1.8, 'sfx', 'The ground taking the weight of the ultimate circle.', 'One huge deep impact rolling out over the ground.'),
  ('miwa_abs_land', 1.8, 'sfx', 'The ultimate\'s one big blow landing.', 'A devastating heavy cut landing: a cannon-like slam with a deep body.'),
  ('miwa_abs_boom', 2.5, 'sfx', 'The blast under that blow.', 'A deep explosion breaking the ground, with a long low tail.'),
  ('miwa_abs_pulse', 0.4, 'sfx', 'Her eyes shut: a heartbeat.', 'A single deep heartbeat.'),
  ('miwa_m1_sheath', 0.6, 'sfx', 'Sheathing when a chain ends.', 'A fast katana sheathe: a quick slide and a click.'),
)

# Clips the client also plays (voice lines in the domains), listed so nothing is missed.
g('Hakari — voice line',
  ('idg_voice', 3.0, 'voice', 'Hakari names his domain.', 'An energetic, cocky young original male voice says: "Domain Expansion. Idle Death Gamble."'),
)


def names_in_mod():
    src = open(os.path.join(ROOT, 'src/main/java/dev/rick/jjk/registry/ModSounds.java')).read()
    block = src[src.index('NAMES = {'):src.index('};', src.index('NAMES = {'))]
    return re.findall(r'"([a-z0-9_]+)"', block)


def main():
    mod = names_in_mod()
    have = [r[1] for r in S]
    missing = [n for n in mod if n not in have]
    extra = [n for n in have if n not in mod]
    dup = sorted({n for n in have if have.count(n) > 1})
    if missing or extra or dup:
        print('missing prompts:', missing, '\nnot in the mod:', extra, '\nduplicates:', dup)
        sys.exit(1)
    kinds = {k: sum(1 for r in S if r[3] == k) for k in ('sfx', 'loop', 'music', 'voice')}
    md = ['# ElevenLabs prompts for every sound in the mod', '',
          '_Generated by `tools/elevenlabs_audio_prompts.py`; edit the script, not this file._', '',
          '%d sounds: %d sound effects, %d loops, %d music tracks, %d voice lines. The same list as a spreadsheet: '
          '`docs/elevenlabs_audio_prompts.csv`.' % (len(S), kinds['sfx'], kinds['loop'], kinds['music'], kinds['voice']), '',
          '## How to make them', '',
          '- **Sound effects (`sfx`)**: ElevenLabs → Sound Effects. Paste the prompt, set the duration to the seconds given, '
          'prompt influence fairly high (about 0.6–0.7) so it follows the description. Generate a few takes and keep the '
          'punchiest. Every effect prompt already ends with the shared style line below.',
          '- **Loops (`loop`)**: Sound Effects with **Loop** turned on (a bed that plays under something for a while).',
          '- **Music (`music`)**: Eleven Music, **instrumental**, the length given. These replace the borrowed themes.',
          '- **Voice lines (`voice`)**: design an **original** voice with Voice Design from the description (never ask it to '
          'imitate a real voice actor or an anime character), save it, then generate the line with text to speech. Keep '
          'one voice per character so every line of theirs matches.',
          '- **Variants**: a sound played often (hits, swings) can have 2–3 takes: save them as `name.ogg`, `name_2.ogg`, '
          '`name_3.ogg`; the mod picks one at random.',
          '- **Files**: export, convert to **OGG Vorbis, mono, 44.1 kHz** (e.g. `ffmpeg -i in.mp3 -ac 1 -ar 44100 -c:a libvorbis '
          '-q:a 6 name.ogg`) and name each file exactly as the sound name. They go in `src/main/resources/assets/jjk/sounds/`.',
          '', '**Shared style line** (appended to every effect and loop prompt):', '', '> ' + STYLE, '']
    group = None
    for grp, name, secs, kind, ctx, prompt in S:
        if grp != group:
            md += ['', '## ' + grp, '', '| Sound | Kind | Length | What happens in game | Prompt |', '|---|---|---|---|---|']
            group = grp
        length = ('%g s' % secs)
        md.append('| `%s` | %s | %s | %s | %s |' % (name, kind, length, ctx.replace('|', '/'), prompt.replace('|', '/')))
    with open(os.path.join(ROOT, 'docs/ELEVENLABS_AUDIO_PROMPTS.md'), 'w') as f:
        f.write('\n'.join(md) + '\n')
    with open(os.path.join(ROOT, 'docs/elevenlabs_audio_prompts.csv'), 'w', newline='') as f:
        w = csv.writer(f)
        w.writerow(['group', 'sound', 'kind', 'seconds', 'loop', 'in_game', 'prompt'])
        for grp, name, secs, kind, ctx, prompt in S:
            full = prompt + (' ' + STYLE if kind in ('sfx', 'loop') else '')
            w.writerow([grp, name, kind, secs, 'yes' if kind == 'loop' else 'no', ctx, full])
    print('wrote docs/ELEVENLABS_AUDIO_PROMPTS.md and docs/elevenlabs_audio_prompts.csv:', len(S), 'sounds', kinds)


if __name__ == '__main__':
    main()
