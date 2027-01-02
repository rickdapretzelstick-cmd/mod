#!/usr/bin/env python3
"""What Jogo, Hanami and Dagon sound like: fire and rock, wood, water; and what their fights are set to. All of them are recordings their authors gave away
(CC0, OpenGameArt), laid over one another.

    python3 -B tools/gen_disaster_sounds.py DIR [NAME ...]      # downloads into DIR what isn't there, and writes the .ogg files
"""
import datetime
import hashlib
import json
import os
import subprocess
import sys
import urllib.parse

import gen_ko_guy_sounds as kg

HERE, ROOT, OUT = kg.HERE, kg.ROOT, kg.OUT
ONE = ['-ar', '44100', '-ac', '1', '-c:a', 'libvorbis', '-q:a', '3']
TWO = ['-ar', '44100', '-ac', '2', '-c:a', 'libvorbis', '-q:a', '1']
# page, title, author, file
FROM = {
    'creature': ('80-cc0-creature-sfx', '80 CC0 creature SFX', 'rubberduck', '80-CC0-creature-SFX_0.zip'),
    'creature2': ('80-cc0-creture-sfx-2', '80 CC0 creture SFX #2', 'rubberduck', '80-CC0-creature-sfx-2.zip'),
    'wood': ('100-cc0-metal-and-wood-sfx', '100 CC0 metal and wood SFX', 'rubberduck', '100-CC0-wood-metal-SFX.zip'),
    'breaking': ('75-cc0-breaking-falling-hit-sfx', '75 CC0 breaking / falling / hit sfx', 'rubberduck', 'sfx_breaking_and_falling.zip'),
    'water': ('40-cc0-water-splash-slime-sfx', '40 CC0 water / splash / slime SFX', 'rubberduck', 'water-splash-slime-sfx.zip'),
    'hundred': ('100-cc0-sfx-2', '100 CC0 SFX #2', 'rubberduck', 'sfx_100_v2.zip'),
    'loops': ('30-cc0-sfx-loops', '30 CC0 SFX loops', 'rubberduck', 'sfx_loops.zip'),
    'chunky': ('chunky-explosion', 'Chunky Explosion', 'joth', 'Chunky%20Explosion.mp3'),
    'muffled': ('muffled-distant-explosion', 'Muffled Distant Explosion', 'nenadsimic', 'NenadSimic%20-%20Muffled%20Distant%20Explosion.wav'),
    'blast': ('explosions-4', 'Explosions', 'ezduzziteh', 'explosion1_0.ogg'),
    'blast3': ('explosions-4', 'Explosions', 'ezduzziteh', 'explosion3.ogg'),
    'faraway': ('explosion-somewhere-far', 'Explosion somewhere far', 'pauliuw', 'explosion_somewhere_far.mp3'),
    'earth': ('earth-element-magic-spell', 'Earth Element Magic Spell', 'qubodup', 'Earth%20Element%20Magic%20Spell_3.ogg'),
    'flame': ('catching-fire', 'Catching fire', 'themightyglider', 'flame_0.ogg'),
    'fire': ('fireplace-sound-loop', 'Fireplace Sound loop', 'pagdev', 'fire.wav'),
    'crackle': ('fire-crackling', 'Fire Crackling', 'antumdeluge', 'fire-1_0.ogg'),
    'firespell': ('synthesized-fire-sound-effect', 'Synthesized Fire Sound Effect', 'spring-spring', 'fire_sound_effect_0.mp3'),
    'flare': ('flare-ignition', 'Flare ignition', 'qubodup', 'ignition.flac'),
    'boil': ('boiling-water-loops', 'boiling water loops', 'tinyworlds', 'cooking_without_cover_01_0.ogg'),
    'tree': ('tree-chop-fall-thud', 'tree chop fall thud', 'kheetor', 'chop-tree-fall.ogg'),
    'moved': ('stone-rock-or-wood-moved-sound', 'Stone, rock or wood moved sound', 'pauliuw', 'stone_rock_or_wood_moved.mp3'),
    'bubbles': ('bubble-sound-effects', 'Bubble Sound Effects', 'bmaczero', 'bubbles-loop1-amp.wav'),
    'splash1': ('water-splash-and-sand-footsteps', 'Water Splash and sand footsteps', 'peludo', 'splash1_0.wav'),
    'splash2': ('water-splash-and-sand-footsteps', 'Water Splash and sand footsteps', 'peludo', 'splash2_0.wav'),
    'surf1': ('beach-ocean-waves', 'Beach Ocean Waves', 'qubodup', 'wave_01_cc0-18363__jasinski__alkaibeach.flac'),
    'surf2': ('beach-ocean-waves', 'Beach Ocean Waves', 'qubodup', 'wave_02_cc0-18363__jasinski__alkaibeach.flac'),
    'surf4': ('beach-ocean-waves', 'Beach Ocean Waves', 'qubodup', 'wave_04_cc0-18363__jasinski__alkaibeach.flac'),
    'roar': ('cc0-deep-monster-roar', 'CC0 Deep Monster Roar', 'trazzz123', 'monster_roar.wav'),
    'troll': ('big-scary-troll-sounds', 'Big scary troll sounds', 'darsycho', 'troll-roars_0.ogg'),
    'idle': ('big-scary-troll-sounds', 'Big scary troll sounds', 'darsycho', 'troll-idle-noises_0.ogg'),
    'laugh': ('evil-laugh', 'Evil Laugh', 'antumdeluge', 'laugh-evil-1_0.ogg'),
    'laugh2': ('evil-laugh-2', 'Evil Laugh 2', 'antumdeluge', 'evil_laugh_02_0.ogg'),
    'moans': ('ghost-monster-voice-moaning-growling', 'Ghost Monster Voice Moaning & Growling', 'qubodup', 'qubodup-GhostMoans.zip'),
    'morning': ('amb-morning-sounds-perfect-loop', 'AMB Morning Sounds (Perfect Loop)', 'kresiek-the-furry', 'amb_morning_0.ogg'),
    'swish': ('swishes-sound-pack', 'Swishes Sound Pack', 'artisticdude', 'swishes.zip'),
    'heat': ('heat-boss-battle', 'Heat Boss Battle', 'mintodog', 'heat_boss_battle_bpm165_0.ogg'),
    'metal': ('boss-battle-6-metal', 'Boss Battle #6 Metal', 'nene', 'Boss%20Battle%206%20Metal%20V1.wav'),
    'carnage': ('carnage-boss-battle-centurion-of-war-vs-nene', 'Carnage & Boss battle (Centurion of war vs nene)', 'glitchart', 'carnageboss_battle_6_mix_0.ogg'),
}


def at(k):
    """That much higher (or lower), and quicker with it."""
    return f'asetrate=44100*{k},aresample=44100'


def cut(a, b):
    return f'atrim={a}:{b},asetpts=PTS-STARTPTS'


def out(at_s, d):
    return f'afade=t=out:st={at_s}:d={d}'


ROOM = 'aecho=0.8:0.5:60|110:0.25|0.14'


def rocks(i):
    return ('breaking', f'bfh1_rock_falling_0{i}.ogg')


# A name; its takes, each of them so many recordings one over the other (whose, which, what is done to it, how many ms in, dB); how loud; for how long at most
S = {
    # ---- Jogo
    'jogo_laugh': ([[('laugh', None, at(1.10), 0, 0), ('laugh2', None, at(0.95) + ',lowpass=f=2200', 30, -7)], [('laugh2', None, at(1.12), 0, 0), ('creature', 'troll_02.ogg', at(0.9), 40, -6)]], -15, 3),
    'jogo_rage': ([[('creature', 'scream_02.ogg', at(0.74) + ',' + ROOM, 0, 0), ('troll', None, cut(1.6, 4.4) + ',' + at(1.15), 0, -2), ('firespell', None, cut(0.2, 2.8), 150, -4)]], -13, 3),
    'jogo_hurt': ([[('creature', f'hurt_0{i}.ogg', at(0.86), 0, 0)] for i in (1, 3, 5)], -16, 1),
    'lava_rumble': ([[('boil', None, cut(a, a + 1.3) + ',' + at(0.55) + ',lowpass=f=1400,afade=t=in:d=0.25', 0, 0), ('faraway', None, at(0.8) + ',' + cut(0, 1.6), 100, -4), (*rocks(r), at(0.7), 300, -9)] for a, r in ((1, 1), (4, 3))], -18, 1.8),
    'lava_burst': ([[('blast', None, cut(0, 1.8) + ',' + at(0.82), 0, 0), ('firespell', None, cut(0.3, 2), 40, -2), (*rocks(r), at(0.8), 200, -5)] for r in (1, 3)] + [[('blast3', None, at(0.75), 0, 0), ('fire', None, cut(3, 4.6), 30, 2), (*rocks(9), at(0.8), 260, -5)]], -15, 2.2),
    'fire_run': ([[('firespell', None, cut(0.2, 2) + ',' + at(1.1) + ',afade=t=in:d=0.08', 0, 0), ('flare', None, at(0.7), 60, -5)], [('firespell', None, cut(2.5, 4.4) + ',' + at(0.95) + ',afade=t=in:d=0.08', 0, 0), ('flame', None, at(0.8), 0, 0)]], -17, 2),
    'ember_buzz': ([[('creature', f'bug_0{i}.ogg', at(1.3), 0, 0), ('flame', None, at(1.3), 20, -3)] for i in (1, 2, 4)] + [[('creature2', 'bug_07.ogg', at(1.0), 0, 0), ('flame', None, at(1.2), 20, -3)]], -20, 0.9),
    'ember_burst': ([[('blast3', None, at(1.25), 0, 0), ('flame', None, at(0.9), 10, 0)], [('blast', None, cut(0, 0.9) + ',' + at(1.4), 0, 0), ('crackle', None, cut(0.2, 1.1), 50, -3)]], -18, 1.1),
    'fire_palm': ([[('chunky', None, cut(0, 1.8) + ',' + at(1.05), 0, 0), ('firespell', None, cut(0.3, 1.8) + ',' + at(1.15), 0, 0)]], -14, 1.8),
    'fire_stream': ([[('firespell', None, cut(0.2, 2.9) + ',' + at(0.8), 0, 0), ('fire', None, cut(5, 8.2) + ',' + at(0.9), 0, 2), ('muffled', None, cut(0, 2), 0, -4)]], -14, 3.1),
    'meteor_fall': ([[('firespell', None, cut(0.2, 4.2) + ',' + at(0.55) + ',afade=t=in:d=1.2:curve=qua', 0, 0), ('hundred', 'sfx100v2_thunder_01.ogg', at(0.8) + ',afade=t=in:d=1.5', 0, -2)]], -15, 3.5),
    'meteor_land': ([[('chunky', None, at(0.72), 0, 0), ('blast', None, at(0.6), 0, -2), ('hundred', 'sfx100v2_thunder_01.ogg', cut(0.7, 5) + ',' + at(0.7), 60, -3), (*rocks(1), at(0.6), 500, -5), (*rocks(3), at(0.55), 1000, -7), (*rocks(9), at(0.6), 1500, -10)]], -11, 5),
    # ---- Hanami: nobody can say what it is saying, but one understands it.
    'hanami_voice': ([[('moans', f'qubodup-GhostMoan0{i}.wav', at(1.75) + ',' + cut(0, 2.2), 0, 0), ('moans', f'qubodup-GhostMoan0{j}.wav', 'areverse,' + at(2.3) + ',' + cut(0, 2.0), 60, -6)] for i, j in ((1, 5), (4, 1))], -16, 2.3),
    'hanami_cry': ([[('moans', 'qubodup-GhostMoan05.wav', at(2.5), 0, 0), ('roar', None, cut(0.3, 2.6) + ',' + at(1.3), 0, -3), ('wood', 'wood_squeak_01.ogg', at(0.4), 50, -6)]], -14, 2.6),
    'hanami_hurt': ([[('creature2', f'grunt_0{i}.ogg', at(0.95), 0, 0), ('wood', f'wood_cracking_0{j}.ogg', at(0.7), 20, -6)] for i, j in ((6, 1), (8, 3))], -16, 1.1),
    'root_creak': ([[('wood', 'wood_squeak_02.ogg', at(0.33), 0, 0), ('moved', None, at(0.8), 200, 2), ('breaking', 'bfh1_wood_falling_01.ogg', at(0.5), 300, -8)], [('wood', 'wood_squeak_01.ogg', at(0.36), 0, 0), ('moved', None, at(0.7), 260, 2), ('wood', 'wood_falling_06.ogg', at(0.5), 200, -8)]], -19, 1.6),
    'root_burst': ([[('wood', f'wood_breaking_0{i}.ogg', at(0.62), 0, 0), ('breaking', f'bfh1_rock_falling_0{r}.ogg', at(0.8), 30, -3), ('breaking', 'bfh1_wood_hit_02.ogg', at(0.7), 0, 3)] for i, r in ((1, 3), (2, 1))] + [[('tree', None, cut(0, 0.9) + ',' + at(0.6), 0, 0), ('earth', None, cut(0.6, 1.8), 0, -4)]], -15, 1.5),
    'root_run': ([[('earth', None, 'anull', 0, 0), ('breaking', 'bfh1_wood_breaking_03.ogg', at(0.6), 200, -3), ('breaking', 'bfh1_wood_breaking_01.ogg', at(0.55), 560, -4), ('wood', 'wood_breaking_02.ogg', at(0.6), 900, -4)]], -16, 2),
    'bud_shot': ([[('swish', f'swish-{i}.wav', at(1.1), 0, 0), ('wood', 'wood_misc_08.ogg', at(1.5), 0, -4)] for i in (2, 5, 9)], -20, 0.6),
    'wood_ball': ([[('swish', f'swish-{i}.wav', at(0.55), 0, 0), ('wood', 'wood_slam_04.ogg', at(0.8), 0, -2)] for i in (3, 7)], -17, 1),
    'wood_hit': ([[('wood', f'wood_slam_0{i}.ogg', at(0.72), 0, 0), ('breaking', f'bfh1_wood_breaking_0{j}.ogg', at(0.8), 10, -3)] for i, j in ((1, 1), (3, 4), (4, 3))], -16, 1),
    'bough_snap': ([[('tree', None, cut(0.9, 2.7) + ',' + at(0.8), 0, 0), ('wood', 'wood_breaking_01.ogg', at(0.7), 0, 2), ('breaking', 'bfh1_wood_breaking_02.ogg', at(0.6), 60, 0)]], -13, 2.2),
    'bloom': ([[('morning', None, cut(30, 33) + ',highpass=f=900,afade=t=in:d=0.5,' + out(2, 1), 0, 0), ('swish', 'swish-11.wav', 'areverse,' + at(0.4), 0, -6)]], -19, 3),
    'bloom_beam': ([[('roar', None, cut(0.3, 3.6) + ',' + at(1.25), 0, -2), ('earth', None, at(0.7), 0, 0), ('hundred', 'sfx100v2_air_01.ogg', at(0.6) + ',lowpass=f=5000', 0, -4), ('muffled', None, cut(0, 2), 0, -3)]], -14, 3.1),
    # ---- Dagon
    'dagon_laugh': ([[('idle', None, cut(20.8, 23.4) + ',' + at(0.95), 0, 0), ('bubbles', None, cut(0, 2.4) + ',' + at(0.9), 0, -5)], [('laugh', None, at(0.6), 0, 0), ('creature', 'burble_01.ogg', at(0.5), 100, -5)]], -15, 3),
    'dagon_roar': ([[('roar', None, cut(0.2, 3.4) + ',' + at(0.95), 0, 0), ('creature', 'burble_02.ogg', at(0.45), 200, -4), ('water', 'splash_07.ogg', at(0.7), 300, -8)]], -13, 3.2),
    'dagon_hurt': ([[('creature2', f'grunt_0{i}.ogg', at(0.72), 0, 0), ('creature', 'burble_02.ogg', at(0.8), 40, -7)] for i in (7, 9)], -16, 1.3),
    'water_swell': ([[('water', 'loop_bubbles_1.ogg', cut(a, a + 1.2) + ',' + at(0.7) + ',afade=t=in:d=0.3', 0, 0), ('surf2', None, cut(0.2, 1.6) + ',lowpass=f=1500,' + at(0.8), 0, -3)] for a in (0.5, 2.4)], -19, 1.6),
    'water_spout': ([[('splash1', None, cut(0.5, 2.3) + ',' + at(0.85), 0, 0), ('water', f'splash_0{i}.ogg', at(0.7), 0, 0), ('breaking', 'bfh1_wood_hit_02.ogg', at(0.5), 0, 0)] for i in (1, 5)], -15, 2),
    'water_wave': ([[('surf4', None, at(0.82), 0, 0), ('splash2', None, at(0.7), 200, -2), ('hundred', 'sfx100v2_loop_ambient_04.ogg', cut(0, 2.5), 0, -5)], [('surf1', None, cut(0.9, 4) + ',' + at(0.85), 0, 0), ('splash1', None, at(0.75), 150, -3)]], -15, 3.2),
    'water_splash': ([[('splash1', None, cut(0.55, 2.6) + ',' + at(0.62), 0, 0), ('splash2', None, cut(0.6, 1.7) + ',' + at(0.7), 30, 0), ('chunky', None, cut(0, 2.4) + ',' + at(0.7) + ',lowpass=f=900', 0, -1), ('surf4', None, cut(0.7, 3.4) + ',' + at(0.8), 200, -6)]], -12, 3.2),
    'water_torrent': ([[('water', 'loop_water_01.ogg', at(0.8), 0, 0), ('surf1', None, cut(1, 4) + ',' + at(0.7), 0, 0), ('muffled', None, cut(0, 2), 0, -4)]], -14, 3.1),
    'fish_throw': ([[('swish', f'swish-{i}.wav', at(0.8), 0, 0), ('water', f'splash_{j}.ogg', at(1.0), 0, -4)] for i, j in ((4, '09'), (8, '10'), (12, '15'))], -20, 0.8),
    'fish_bite': ([[('creature', f'eat_0{i}.ogg', at(0.95), 0, 0), ('water', f'splash_{j}.ogg', at(1.05), 20, -3), ('wood', 'wood_misc_02.ogg', at(1.1), 0, -8)] for i, j in ((1, '06'), (2, '14'), (4, '10'))], -18, 0.8),
    # ---- what each of them has that the others haven't
    'finger_snap': ([[('wood', 'wood_misc_08.ogg', at(1.9), 0, 0), ('flare', None, at(1.3) + ',' + cut(0, 0.6), 25, -3)], [('wood', 'wood_misc_04.ogg', at(2.0), 0, 0), ('flame', None, at(1.5) + ',' + cut(0, 0.6), 25, -2)]], -16, 0.7),
    'brand_hiss': ([[('flare', None, at(1.05), 0, 0), ('crackle', None, cut(0.1, 1.4), 40, 0), ('chunky', None, cut(0, 0.5) + ',' + at(1.5), 0, -6)]], -16, 1.5),
    'fire_jet': ([[('blast3', None, at(0.95), 0, -2), ('firespell', None, cut(0.3, 1.9) + ',' + at(1.25), 0, 0), ('fire', None, cut(9, 10.5), 0, 0)], [('blast', None, cut(0, 0.9) + ',' + at(1.15), 0, -2), ('firespell', None, cut(2.6, 4.2) + ',' + at(1.3), 0, 0)]], -15, 1.5),
    'wood_shut': ([[('wood', 'wood_squeak_01.ogg', at(0.5), 0, -2), ('wood', 'wood_slam_01.ogg', at(0.6), 260, 0), ('wood', 'wood_slam_03.ogg', at(0.55), 430, 1), ('breaking', 'bfh1_wood_hit_02.ogg', at(0.6), 640, 3), ('earth', None, cut(0, 1.1), 0, -4)]], -15, 1.8),
    'cloth_rip': ([[('swish', 'swish-7.wav', at(1.3), 0, 0), ('tree', None, cut(0.9, 1.7) + ',' + at(1.9) + ',highpass=f=1400', 20, 3), ('swish', 'swish-11.wav', at(0.9), 180, -3)]], -16, 1.1),
    'flower_cannon': ([[('chunky', None, at(0.85), 0, 0), ('muffled', None, cut(0, 3), 0, 0), ('roar', None, cut(0.3, 2.6) + ',' + at(1.35), 20, -4), ('tree', None, cut(0.9, 2.7) + ',' + at(0.7), 90, -2), ('morning', None, cut(30, 33) + ',highpass=f=900,' + out(2, 1), 900, -2)]], -11, 4),
    'serpent_cry': ([[('roar', None, cut(0.2, 3.0) + ',' + at(0.72), 0, 0), ('creature', 'scream_02.ogg', at(0.5), 60, -7), ('surf4', None, cut(0.6, 2.8), 200, -5)]], -13, 3),
    'dagon_born': ([[('roar', None, cut(0.2, 3.4) + ',' + at(0.82) + ',' + ROOM, 0, 0), ('troll', None, cut(1.6, 4.4) + ',' + at(0.9), 60, -3), ('chunky', None, cut(0, 2.4) + ',' + at(0.7), 0, -2), ('splash1', None, cut(0.5, 2.3) + ',' + at(0.7), 120, -2)]], -11, 4),
    # ---- what there is to be heard in their domains (they go round)
    'coffin_ambient': ([[('boil', None, at(0.5) + ',lowpass=f=1100,' + cut(2, 12), 0, 0), ('fire', None, cut(8, 18), 0, -3), ('loops', 'ambient_01.ogg', 'aloop=-1:size=300000,' + cut(0, 10), 0, -4)]], -22, 10),
    'grove_ambient': ([[('morning', None, cut(8, 28), 0, 0)]], -24, 20),
    'shore_ambient': ([[('surf1', None, 'apad=pad_dur=1', 0, 0), ('surf2', None, 'anull', 3600, 0), ('surf4', None, 'anull', 5900, 0), ('surf1', None, at(0.92), 9000, 0), ('hundred', 'sfx100v2_loop_water_02.ogg', 'aloop=-1:size=380000,' + cut(0, 13), 0, -9)]], -22, 13),
}
# What it is set to, from the recording as it is.
MUSIC = {'disaster_music_fire': ('heat', 'anull'), 'disaster_music_wood': ('metal', 'anull'), 'disaster_music_water': ('carnage', 'anull')}


def source(d, src, take, FROM=FROM):
    """(Kept under its own name, whatever the address makes of it.)"""
    page, title, author, file = FROM[src]
    plain = urllib.parse.unquote(file)
    p = os.path.join(d, plain)
    if not os.path.exists(p):
        os.rename(kg.fetch(d, file), p) if plain != file else kg.fetch(d, file)
    return kg.member(d, plain, take)


def level(cmd, graph, label):
    r = subprocess.run(cmd + ['-filter_complex', graph + f';[{label}]apad=whole_dur=3,ebur128', '-f', 'null', '-'], capture_output=True, text=True).stderr
    return float([ln for ln in r.splitlines() if ln.strip().startswith('I:')][-1].split()[1])


def main(d, only=(), S=S, MUSIC=MUSIC, FROM=FROM, by='tools/gen_disaster_sounds.py'):
    led_p, sj_p = os.path.join(HERE, 'audio_sources.json'), os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds.json')
    led, sj = json.load(open(led_p)), json.load(open(sj_p))

    def credit(name, out_name, layers, how):
        used = []
        for src, take in layers:
            page, title, author, file = FROM[src]
            plain = urllib.parse.unquote(file)
            rec = page + '/' + (take or plain)
            led['recordings'][rec] = {'entry': kg.SITE + 'content/' + page, 'title': title, 'author': author, 'licence': 'CC0 1.0', 'licence_url': 'https://creativecommons.org/publicdomain/zero/1.0/',
                                      'listed_licences': ['CC0'], 'download': plain, 'download_sha256': hashlib.sha256(open(os.path.join(d, plain), 'rb').read()).hexdigest(),
                                      'downloaded': led['recordings'].get(rec, {}).get('downloaded') or datetime.date.today().isoformat(), 'member': rec}
            used.append({'recording': rec, 'start_s': 0.0})
        led['files'][out_name + '.ogg'] = {'event': name, 'built_by': by, 'from': used, 'processing': how}

    for name, (takes, loud, most) in S.items():
        if only and name not in only:
            continue
        made = []
        for i, layers in enumerate(takes):
            cmd, g = ['ffmpeg', '-hide_banner'], []
            for n, (src, take, graph, late, db) in enumerate(layers):
                cmd += ['-i', source(d, src, take, FROM)]
                # (Each brought to one level first: then the dB say how much of it there is.)
                g.append(f'[{n}:a]aresample=44100,aformat=channel_layouts=mono,{graph},dynaudnorm=f=250:g=31:p=0.5:m=8,volume={db}dB,adelay={late}[l{n}]')
            ends = '' if 'ambient' in name else f',{out(most * 0.7, most * 0.3)}'
            g.append(''.join(f'[l{n}]' for n in range(len(layers))) + f'amix=inputs={len(layers)}:normalize=0:duration=longest,atrim=0:{most},asetpts=PTS-STARTPTS{ends}[m]')
            graph = ';'.join(g)
            gain = min(40, loud - level(cmd, graph, 'm'))
            o = name + ('' if len(takes) == 1 else f'_{i + 1}')
            subprocess.run([cmd[0], '-v', 'error', '-y', *cmd[2:], '-filter_complex', graph + f';[m]volume={gain:.2f}dB,alimiter=limit=0.94:level=0[o]', '-map', '[o]', '-map_metadata', '-1', *ONE, os.path.join(OUT, o + '.ogg')], check=True)
            credit(name, o, [(a, b) for a, b, *_ in layers], 'pitched, cut, layered, levelled')
            made.append('jjk:' + o)
        print(name, len(takes), f'{gain:+.1f} dB')
        sj[name] = {'sounds': made}
    for name, (src, graph) in MUSIC.items():
        if only and name not in only:
            continue
        p = source(d, src, None, FROM)
        cmd = ['ffmpeg', '-hide_banner', '-i', p]
        gain = -19 - level(cmd, f'[0:a]{graph}[m]', 'm')
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', p, '-filter_complex', f'[0:a]{graph},volume={gain:.2f}dB,alimiter=limit=0.94:level=0', '-map_metadata', '-1', *TWO, os.path.join(OUT, name + '.ogg')], check=True)
        credit(name, name, [(src, None)], 'levelled')
        sj[name] = {'sounds': [{'name': 'jjk:' + name, 'stream': True}]}
        print(name, os.path.getsize(os.path.join(OUT, name + '.ogg')) // 1024, 'KiB')
    import build_sounds
    build_sounds.write_credits(led)
    for path, data in ((led_p, led), (sj_p, sj)):
        end = '\n' if open(path).read().endswith('\n') else ''
        open(path, 'w').write(json.dumps(data, indent=1 if path == led_p else 2) + end)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2:])
