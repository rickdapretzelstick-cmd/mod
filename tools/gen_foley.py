#!/usr/bin/env python3
"""The ordinary things one hears in the scenes, the Hush and off the curses: steps, cloth, doors, glass, a heartbeat, thunder; and the
instruments of the little tunes. They were Minecraft's own sounds once; these are
recordings their authors gave away (CC0, OpenGameArt).

    python3 -B tools/gen_foley.py DIR [NAME ...]

Each is made to be played where Minecraft's was, at the pitch asked for there: so neither deep nor high to begin with. The instruments are
in tune: at pitch 1 each sounds the F sharp a note block's does (the chime an octave under that)."""
import sys

import gen_disaster_sounds as gd
from gen_disaster_sounds import at, cut, out

FROM = {k: gd.FROM[k] for k in ('creature', 'creature2', 'wood', 'breaking', 'water', 'hundred', 'loops', 'chunky', 'muffled', 'blast', 'flame', 'fire', 'crackle', 'firespell', 'flare', 'splash1', 'splash2', 'roar', 'troll', 'moans', 'swish', 'moved', 'morning')}
FROM |= {
    'sfx': ('100-cc0-sfx', '100 CC0 SFX', 'rubberduck', '100-CC0-SFX_0.zip'),
    'rpg': ('80-cc0-rpg-sfx', '80 CC0 RPG SFX', 'rubberduck', '80-CC0-RPG-SFX_0.zip'),
    'kenney': ('50-rpg-sound-effects', '50 RPG sound effects', 'kenney', 'RPGsounds_Kenney.zip'),
    'pack': ('rpg-sound-pack', 'RPG Sound Pack', 'artisticdude', 'rpg_sound_pack.zip'),
    'walk': ('footsteps-leather-cloth-armor', 'Footsteps Leather, Cloth, Armor', 'haeldb', 'footsteps.zip'),
    'heart': ('heartbeat-sounds', 'Heartbeat sounds', 'bart', 'heartbeat_slow_0.wav'),
    'glass': ('glass-break', 'Glass Break', 'Till Behrend (greenfox)', 'glass_breaking.wav'),
    'flips': ('10-book-page-flips', '10 Book Page Flips', 'starninjas', 'book_flips_-_starninjas.zip'),
    'rain': ('rain-loopable', 'Rain (loopable)', 'ylmir', 'Rain%20OGG.zip'),
    'steam': ('steam-release-sounds', 'Steam release sounds', 'bart', 'steam_hisses.zip'),
    'creak': ('tree-creaking', 'Tree Creaking', 'antumdeluge', 'tree_creak_0.ogg'),
    'insect': ('insect-sounds', 'Insect Sounds', 'fvcalderan', 'insect.zip'),
    'bong': ('metal-impact-sounds', 'Metal Impact Sounds', 'bmaczero', 'bong1.wav'),
    'bing': ('metal-impact-sounds', 'Metal Impact Sounds', 'bmaczero', 'bing1.wav'),
    'clink': ('metal-impact-sounds', 'Metal Impact Sounds', 'bmaczero', 'clink1_0.wav'),
    'clink2': ('metal-impact-sounds', 'Metal Impact Sounds', 'bmaczero', 'clink2.wav'),
    'clink3': ('metal-impact-sounds', 'Metal Impact Sounds', 'bmaczero', 'clink3.wav'),
    'ding': ('bell-dingschimes', 'Bell dings/chimes', 'pwl', 'bell_ding1.wav'),
    'ding3': ('bell-dingschimes', 'Bell dings/chimes', 'pwl', 'bell_ding3.wav'),
    'stonedoor': ('stone-door', 'Stone Door', 'bonebrah', 'stone_door.ogg'),
    'heal': ('magic-words-healing-sound-effect', 'Magic Words + Healing Sound Effect', 'spring-spring', 'health_restore.wav'),
    'rumble': ('underwater-or-space-engine-rumble', 'underwater or space engine rumble', 'gmason', 'deep_rumble.ogg'),
    'splat': ('8-wet-squish-slurp-impacts', '8 wet squish, slurp impacts', 'qubodup', 'independent_nu_ljudbank-wet_squish_slurp_impacts.7z'),
    'steps': ('fantozzis-footsteps-grasssand-stone', "Fantozzi's Footsteps (Grass/Sand & Stone)", 'qubodup', 'Fantozzi-footsteps.7z'),
    'powerup': ('electricity-game-sound-pack', 'Electricity Game Sound Pack', 'faxcorp', 'powerup.wav'),
    'powerdown': ('electricity-game-sound-pack', 'Electricity Game Sound Pack', 'faxcorp', 'powerdown.wav'),
    'tine': ('kalimba-two-notes', 'Kalimba Two-Notes', 'railkill', 'kalimba.wav'),
}
S = {}


def takes(name, loud, most, *each):
    S[name] = (list(each), loud, most)


def one(src, take=None, graph='anull', late=0, db=0):
    return (src, take, graph, late, db)


def many(name, loud, most, src, fmt, ids, graph='anull'):
    takes(name, loud, most, *[[one(src, fmt % i, graph)] for i in ids])


# ---- on foot
many('real_step_stone', -22, 0.5, 'steps', 'Fantozzi-Stone%s.ogg', ('L1', 'L2', 'L3', 'R1', 'R2', 'R3'))
many('real_step_earth', -22, 0.5, 'steps', 'Fantozzi-Sand%s.ogg', ('L1', 'L2', 'L3', 'R1', 'R2', 'R3'))
many('real_step_wood', -21, 0.5, 'kenney', 'footstep0%d.ogg', (0, 1, 2, 3, 7, 8))
many('real_step_soft', -23, 0.4, 'walk', 'step_cloth%d.ogg', (1, 2, 3, 4))
many('real_step_metal', -22, 0.4, 'walk', 'step_metal%s.ogg', ('', ' (2)', ' (3)', ' (4)'))
takes('real_step_huge', -16, 1, *[[one('sfx', f'slam_0{i}.ogg', at(0.8)), one('breaking', f'bfh1_rock_falling_0{r}.ogg', at(0.8), 60, -8)] for i, r in ((2, 2), (3, 4))])
# ---- cloth, leather, paper
takes('real_cloth', -24, 0.8, *[[one('kenney', f'cloth{i}.ogg')] for i in (1, 2, 3, 4)], [one('pack', 'cloth.wav')])
takes('real_leather', -23, 0.8, [one('kenney', 'handleSmallLeather.ogg')], [one('kenney', 'dropLeather.ogg')], [one('kenney', 'handleSmallLeather2.ogg')])
many('real_page', -23, 1.1, 'flips', 'book_flip.%d.ogg', (1, 2, 4, 5, 8))
# ---- the air
takes('real_whoosh', -19, 0.7, *[[one('swish', f'swish-{i}.wav')] for i in (1, 4, 6, 9, 12)])
takes('real_flap', -19, 0.9, *[[one('kenney', f'cloth{i}.ogg', at(0.8)), one('swish', f'swish-{j}.wav', at(0.5), 0, -3)] for i, j in ((1, 3), (3, 7))])
takes('real_wind', -21, 3.5, [one('hundred', 'sfx100v2_air_01.ogg', at(0.5) + ',lowpass=f=2500,afade=t=in:d=0.6')])
# ---- stone, earth, wood
takes('real_stone_break', -17, 1, *[[one('breaking', f'bfh1_rock_falling_0{i}.ogg'), one('breaking', f'bfh1_rock_breaking_0{j}.ogg', at(0.8), 0, -4)] for i, j in ((1, 1), (3, 3), (9, 1))])
takes('real_gravel', -20, 1, *[[one('rpg', f'stones_0{i}.ogg')] for i in (1, 2, 4)])
takes('real_thud', -18, 0.7, [one('sfx', 'slam_02.ogg')], [one('sfx', 'hit_04.ogg', at(0.8))], [one('wood', 'wood_slam_04.ogg', at(0.8))])
takes('real_wood_knock', -19, 0.6, *[[one('wood', f'wood_misc_0{i}.ogg')] for i in (3, 4, 8)], [one('breaking', 'bfh1_wood_hit_03.ogg')])
takes('real_wood_break', -17, 0.9, [one('wood', 'wood_breaking_01.ogg')], [one('breaking', 'bfh1_wood_breaking_03.ogg', at(0.9)), one('wood', 'wood_slam_02.ogg', 'anull', 0, -5)], [one('wood', 'wood_falling_05.ogg')])
takes('real_wood_fall', -18, 0.9, [one('wood', 'wood_falling_01.ogg')], [one('wood', 'wood_falling_03.ogg')], [one('breaking', 'bfh1_wood_falling_01.ogg')])
takes('real_creak', -21, 1.3, [one('kenney', 'creak1.ogg')], [one('kenney', 'creak2.ogg')], [one('creak', None, cut(0.3, 1.5))], [one('creak', None, cut(3, 4.2))])
takes('real_joint', -19, 0.6, *[[one('wood', f'wood_squeak_0{i}.ogg', at(0.7)), one('wood', f'wood_misc_0{j}.ogg', at(1.2), 60, -4)] for i, j in ((1, 4), (2, 8))], [one('wood', 'wood_cracking_03.ogg', at(0.6)), one('wood', 'wood_misc_03.ogg', at(1.2), 40, -3)])
# ---- metal, glass
takes('real_metal_heavy', -17, 1.6, [one('bong', None, at(1.0)), one('sfx', 'metal_08.ogg', 'anull', 0, -3)], [one('sfx', 'metal_04.ogg'), one('sfx', 'slam_02.ogg', 'anull', 0, -5)])
takes('real_metal', -20, 0.8, [one('sfx', 'metal_06.ogg')], [one('bing')], [one('sfx', 'metal_01.ogg')])
takes('real_clink', -22, 0.4, [one('clink')], [one('clink2')], [one('clink3')])
many('real_chain', -21, 0.9, 'rpg', 'chain_0%d.ogg', (1, 2, 3))
takes('real_latch', -21, 0.5, [one('kenney', 'metalLatch.ogg')], [one('rpg', 'lock_02.ogg')], [one('sfx', 'switch_02.ogg')])
takes('real_shield', -17, 0.9, [one('sfx', 'metal_03.ogg'), one('wood', 'wood_slam_03.ogg', 'anull', 0, -4)], [one('sfx', 'metal_07.ogg'), one('wood', 'wood_slam_01.ogg', 'anull', 0, -4)])
takes('real_glass', -16, 1.4, [one('glass')], [one('sfx', 'glass_04.ogg')], [one('sfx', 'glass_05.ogg')])
takes('real_glass_tap', -22, 0.5, [one('sfx', 'glass_02.ogg')], [one('sfx', 'glass_01.ogg')])
# ---- doors, machines
takes('real_door_open', -19, 1.3, [one('kenney', 'doorOpen_1.ogg')], [one('kenney', 'doorOpen_2.ogg')])
takes('real_door_close', -18, 0.9, [one('kenney', 'doorClose_4.ogg')], [one('sfx', 'door_close_04.ogg')], [one('kenney', 'doorClose_1.ogg')])
takes('real_iron_door', -18, 1.2, [one('sfx', 'metal_12.ogg'), one('sfx', 'door_close_03.ogg', 'anull', 80, -2)])
takes('real_piston', -20, 1.2, [one('steam', 'steam hisses - Marker #1.wav', at(0.8) + ',' + cut(0, 0.7)), one('sfx', 'machine_03.ogg', 'anull', 60, 0)])
takes('real_slide_stone', -19, 1.6, [one('stonedoor')])
takes('real_click', -22, 0.3, [one('sfx', 'switch_01.ogg')], [one('rpg', 'misc_01.ogg')])
# ---- water, slime, a body
takes('real_splash', -18, 1.2, *[[one('water', f'splash_{i}.ogg')] for i in ('01', '03', '05', '11')])
takes('real_splash_big', -15, 2, [one('splash1', None, cut(0.5, 2.4))], [one('splash2', None, cut(0.5, 1.7)), one('water', 'splash_07.ogg', at(0.8), 0, -3)])
takes('real_squish', -19, 0.8, *[[one('splat', f'impactsplat0{i}.mp3.flac')] for i in (3, 4, 7, 8)])
takes('real_squish_small', -21, 0.5, *[[one('pack', f'slime{i}.wav')] for i in (1, 2, 4, 6)])
takes('real_bite', -19, 0.5, *[[one('pack', f'bite-small{i}.wav')] for i in ('', '2', '3')])
takes('real_bone', -19, 0.6, [one('wood', 'wood_cracking_04.ogg', at(0.8))], [one('breaking', 'bfh1_wood_breaking_02.ogg', at(0.75))])
takes('real_breath', -23, 0.9, [one('creature', 'breath.ogg', 'lowpass=f=4000')], [one('creature', 'breath.ogg', at(0.9) + ',lowpass=f=3500')])
takes('real_heart', -15, 0.95, [one('heart', None, cut(0, 0.95) + ',lowpass=f=900')])
takes('real_bubble', -21, 0.8, [one('water', 'bubble_01.ogg')], [one('water', 'bubble_02.ogg')])
# ---- fire, steam, a bang
takes('real_ignite', -19, 1.1, [one('flare', None, 'anull')], [one('flame', None, 'anull'), one('rpg', 'spell_fire_06.ogg', 'anull', 0, -3)])
takes('real_hiss', -22, 1.6, [one('steam', 'steam hisses - Marker #2.wav', at(0.7) + ',lowpass=f=7000')], [one('steam', 'steam hisses - Marker #3.wav', at(0.62) + ',lowpass=f=6000')])
takes('real_fire', -21, 3, [one('fire', None, cut(6, 9))], [one('crackle', None, cut(0.2, 3.2))])
takes('real_boom', -12, 3.5, [one('chunky', None, cut(0, 3.5)), one('blast', None, at(0.9), 0, -4)], [one('chunky', None, at(0.92) + ',' + cut(0, 3.5)), one('breaking', 'bfh1_rock_falling_01.ogg', at(0.8), 350, -8)])
takes('real_bang', -15, 1, [one('sfx', 'shot_01.ogg', at(0.8))], [one('blast', None, at(1.4) + ',' + cut(0, 1))])
takes('real_thunder', -15, 5, [one('hundred', 'sfx100v2_thunder_01.ogg', cut(0.6, 5.2))])
takes('real_bolt', -13, 2.6, [one('sfx', 'shot_01.ogg'), one('hundred', 'sfx100v2_thunder_01.ogg', cut(0.9, 3.4), 30, 0), one('rpg', 'spell_02.ogg', 'anull', 0, -4)])
# ---- voices that are nobody's
takes('real_roar', -14, 2.6, [one('roar', None, cut(0.3, 2.8) + ',' + at(1.5)), one('creature2', 'roar_05.ogg', at(1.1), 100, -3)], [one('troll', None, cut(1.7, 3.9) + ',' + at(1.2)), one('creature2', 'roar_04.ogg', 'anull', 0, -3)])
takes('real_growl', -18, 2.4, [one('roar', None, cut(3.2, 6) + ',' + at(1.2))], [one('moans', 'qubodup-GhostMoan05.wav', at(1.7))])
takes('real_scream_small', -19, 0.8, [one('creature', 'scream_01.ogg')], [one('creature2', 'die_04.ogg')], [one('creature', 'monster_01.ogg')])
takes('real_buzz', -22, 2.4, [one('insect', 'insect0.ogg', 'aloop=-1:size=30000,atrim=0:2.4')])
takes('real_birds', -25, 3.5, [one('morning', None, cut(4, 7.5) + ',afade=t=in:d=0.5')], [one('morning', None, cut(14, 17.5) + ',afade=t=in:d=0.5')])
# ---- what there is no word for
takes('real_bell', -17, 2.1, [one('ding3', None, 'aecho=0.8:0.6:120|260:0.35|0.2')])
takes('real_bell_rings', -20, 2.6, [one('ding3', None, 'areverse,' + at(0.9) + ',afade=t=in:d=0.5'), one('ding3', None, at(1.0), 900, -6)])
takes('real_shimmer', -22, 1.6, [one('ding', None, at(1.2) + ',aecho=0.8:0.6:90|170:0.4|0.25')], [one('ding', None, at(1.35) + ',aecho=0.8:0.6:80|190:0.4|0.25')])
takes('real_rise', -20, 2, [one('powerup', None, 'lowpass=f=4000'), one('heal', None, cut(0, 2), 0, -6)])
takes('real_fall', -20, 2, [one('powerdown', None, 'lowpass=f=3500')])
takes('real_level', -20, 2.4, [one('heal', None, cut(0, 2.4))])
takes('real_drone', -22, 7, [one('rumble', None, cut(10, 17) + ',afade=t=in:d=1')])
takes('real_rain', -25, 6, [one('rain', '2.ogg', cut(3, 9) + ',afade=t=in:d=0.7')])
# ---- the instruments
RING = 'aecho=0.9:0.75:85|170|290|430:0.45|0.3|0.18|0.1'
F4 = 369.99 / 395.2
takes('real_note_keys', -20, 1.6, [one('tine', None, cut(0.1, 0.5) + ',' + at(F4) + ',' + RING)])
takes('real_note_chime', -22, 1.3, [one('tine', None, cut(0.1, 0.5) + ',' + at(F4 * 2) + ',' + RING), one('tine', None, cut(0.1, 0.5) + ',' + at(F4 * 4), 0, -9)])
takes('real_note_bass', -17, 2, [one('tine', None, cut(0.1, 0.5) + ',' + at(F4 / 4) + ',aecho=0.9:0.6:140|300:0.35|0.2'), one('tine', None, cut(0.1, 0.5) + ',' + at(F4 / 2), 0, -9)])
takes('real_note_string', -20, 1.7, [one('tine', None, cut(0.1, 0.5) + ',' + at(F4 / 2) + ',' + RING), one('tine', None, cut(0.1, 0.5) + ',' + at(F4), 0, -12)])
takes('real_note_drum', -18, 0.5, [one('sfx', 'hit_04.ogg', at(0.6) + ',lowpass=f=300')])

if __name__ == '__main__':
    gd.main(sys.argv[1], sys.argv[2:], S, {}, FROM, 'tools/gen_foley.py')
