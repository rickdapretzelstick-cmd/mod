#!/usr/bin/env python3
"""The fight's other sounds (shared combat, clashes, Hakari, Yuji, Yuta, Rika, Ryu), cut together from CC0 recordings in
the library like tools/gen_gojo_sounds.py: punches, blades, sheet metal, stone, cannon fire, real wind, breath, cloth and
footsteps. Nothing synthesised here, nothing from a game. An event's own recorded variants stay; only what was missing is made. Writes the files,
their sounds.json entries and the ledger.

    python3 tools/gen_combat_sounds.py [name ...]"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_gojo_sounds as g  # noqa: E402
from gen_gojo_sounds import BREAK, CANNON, CRACK, CRACKERS, FAR, HIT, OCEAN, QUAKE, RAM, SPARKS, STORM, WALL, WHOOSH, B75  # noqa: E402

K, OWL, METAL, SFX = '150-combat-sound-effects/', 'sound-effects-pack/', '100-cc0-metal-and-wood-sfx/', '100-cc0-sfx/'


def punch(n):
    return '37-hitspunches/hit%02d.mp3.flac' % n


def swosh(n):
    return 'swish-bamboo-stick-weapon-swhoshes/swosh-%02d.flac' % n


def metal(n):
    return METAL + n + '.ogg'


def owl(n):
    return OWL + n + '.wav'


THUMP = [K + n for n in ('impact_punch_heavy_000_48kHz_16bit_0.65s_8fb58ba7_s02.wav', 'impact_punch_heavy_001_48kHz_16bit_0.54s_fb104b0a_s02.wav',
                         'impact_punch_heavy_003_48kHz_16bit_0.47s_2546df80_s02.wav')]
SMACK = [punch(11), punch(12), punch(18)]
BODY = [punch(8), punch(20), punch(34)]
DEEP = [punch(2), punch(7), punch(21)]
SLICE = [K + 'knife_slice_48kHz_16bit_0.51s_9438a1db_s03.wav', K + 'knife_slice2_48kHz_16bit_0.56s_d1b73212_s03.wav']
ARMS = 'fantasy-weapons-and-apparel-sfx-library/'
DRAW = ARMS + 'knife-unsheathe-03.wav'
STEEL = [ARMS + 'sword-knife-clash-%d.wav' % i for i in (35, 36, 39)]
FIRE = 'fireball-1/105016__julien-matthey__jm-fx-fireball-01.wav'
PAPER = owl('crumples1')
CLOTH = [owl('320138__owlstorm__blanket-movement-2'), owl('320144__owlstorm__blanket-movement-6'), owl('320142__owlstorm__blanket-movement-4')]
STEP = [owl('hard-footstep%d' % i) for i in (1, 2, 3, 4)]
SCRAPE = [owl('scrape1'), owl('scrape2'), owl('scrape3')]
SHEET = [metal('metal_sheet_0%d' % i) for i in (3, 5, 6)]
CLANG = [metal('metal_hit_0%d' % i) for i in (1, 3, 4)]
BELL = owl('UI_021')  # a struck bar with one clear note (F5): the semitones below are a real scale
BOWL = 'metal-impact-sounds/bong1.wav'
BING = 'metal-impact-sounds/bing1.wav'
CLICK = SFX + 'switch_01.ogg'
CLUNK = METAL + 'lock_open_01.ogg'
KEYS = [metal('keys_0%d' % i) for i in (1, 4, 5, 6, 7)]
GLASS = [B75.replace('rock_%s', 'glass_%s') % n for n in ('breaking_01', 'breaking_03', 'breaking_04', 'breaking_06', 'falling_02', 'falling_04')]
CLAP = owl('solo-clap')
DRUM = owl('djembe1')
HISS = 'steam-release-sounds/steam hisses - Marker #2.wav'
HOLE = owl('blackhole1')
ZAP = SPARKS
BANG = '25-cc0-bang-firework-sfx/bang_08.ogg'


def L(at, gain, path, pitch=0.0, **kw):
    """One layer. A list of recordings: each variant takes its own."""
    return at, gain, path, pitch, kw


def air(at, gain, pitch=0.0, dur=0.35, n=(24, 29, 33), bright=0.5):
    """Something swung hard through the air: a real stick swish, and its hiss."""
    return [L(at, gain, [swosh(i) for i in n], pitch, length=dur, lo=90), L(at, gain * bright, [swosh(i) for i in n], pitch + 9, length=dur, lo=700)]


def rush(at, gain, pitch=0.0, dur=0.6, bend=0.0, env=(0.1, 0.6, 1, 0)):
    """A gust of the storm: a body or something bigger tearing past."""
    return [L(at, gain, STORM, pitch, start=14, length=dur, env=list(env), bend=bend, lo=110)]


def thud(at, gain, pitch=0.0, hard=1.0):
    return [L(at, gain, THUMP, pitch), L(at, gain * 0.8 * hard, SMACK, pitch, length=0.4, fade=0.2)]


def stones(t0, t1, n, a, b, seed, pitch=(-6, 1), power=1.4):
    return [('rubble', (t0, t1, n, a, b, seed, pitch, power))]


def crackle(at, gain, dur, pitch=0.0, start=1.6, env=(1, 0.7, 0.4, 0), bend=0.0):
    return [L(at, gain, ZAP, pitch, start=start, length=dur, env=list(env), bend=bend)]


def rattle(t0, step, n, gain, paths, pitch=0.0, ramp=0.0, **kw):
    """The same kind of hit over and over: a flurry, running feet, a reel's clicks."""
    return [L(t0 + i * step, gain * (0.8 + 0.2 * (i % 3) / 2), paths[i % len(paths)] if isinstance(paths, list) else paths, pitch + ramp * i / max(1, n - 1) + (i * 7 % 3 - 1) * 0.6, **kw) for i in range(n)]


def notes(t0, step, semis, gain, path=BELL, dur=1.0):
    return [L(t0 + i * step, gain, path, s, length=dur, fade=dur * 0.7) for i, s in enumerate(semis)]


# event: (variants, seconds, layers)
S = {
    # --- Everyone's ---
    'hit_light': (3, 0.5, thud(0, 1, 2)),
    'block': (3, 0.5, [L(0, 1, BODY, -2, length=0.4, hi=2500), L(0, 0.6, [punch(26), punch(30), punch(37)], 0, length=0.35, fade=0.2)] + air(0, 0.25, -2, 0.3)),
    'parry': (1, 0.8, [L(0, 1, CLANG[0], 2), L(0, 1, STEEL[0], -3, length=0.75, fade=0.5), L(0, 0.6, SMACK[0], 3, length=0.3)] + air(0.04, 0.4, 6, 0.5)),
    'guard_break': (1, 1.1, [L(0, 1, B75.replace('rock_%s', 'wood_%s') % 'breaking_03', -4), L(0, 0.9, GLASS[2], -5), L(0, 0.9, THUMP[0], -2), L(0, 0.7, CRACK, 1, length=0.5, fade=0.3)] + air(0.18, 0.5, -4, 0.7, (31,))),
    'dash': (2, 0.45, air(0, 1, 3, 0.35, (24, 33)) + [L(0.02, 0.35, [STEP[1], STEP[3]], 2, length=0.25, fade=0.15)]),
    'ground_impact': (3, 1.0, [L(0, 1, THUMP, -5), L(0, 0.8, [BREAK, WALL, BREAK], -2, length=0.6, fade=0.4), L(0, 0.6, DEEP, -4, length=0.7, fade=0.4)] + stones(0.05, 0.75, 6, 0.4, 0.08, 201)),
    'heavy_charge': (1, 0.9, rush(0, 0.9, 2, 0.85, 7, (0.05, 0.4, 1, 0.2)) + [L(0, 0.7, QUAKE, 4, start=0.4, length=0.85, env=[0.1, 0.5, 1, 0], bend=6), L(0.1, 0.4, CLOTH[0], 3, length=0.6)]),
    'no_energy': (1, 0.5, crackle(0, 1, 0.35, -5, 2.4, (1, 0.2, 0.6, 0), -8) + [L(0.05, 0.5, owl('plugpull'), -3)]),
    'finisher': (1, 2.2, [L(0, 1, CANNON, -4, length=2.1, fade=1.2), L(0, 1, THUMP[0], -5), L(0, 0.9, CRACK, -2, length=0.8, fade=0.4), L(0.02, 0.6, HIT, -3, length=2, fade=1), L(0.01, 0.35, BOWL, -9, length=2, fade=1.4)] + stones(0.15, 1.6, 9, 0.4, 0.05, 202)),
    'teleport_in': (1, 0.45, [L(0, 1, swosh(24), 7, length=0.2, rev=True, lo=200), L(0.14, 0.8, SFX + 'plop_01.ogg', -5), L(0.14, 0.4, GLASS[4], 5, length=0.3, fade=0.2)]),
    # --- Clashes ---
    'clash_start': (1, 2.2, [L(0, 1, CANNON, -2, length=2, fade=1), L(0, 0.9, WALL, -4, length=1.4, fade=0.6), L(0.05, 0.7, RAM, 0, start=2.6, length=2.0, env=[0.8, 1, 0.7, 0]), L(0.05, 0.5, CRACKERS, -4, start=6.5, length=2, env=[0.6, 1, 0.5, 0])] + crackle(0, 0.7, 2.1, -2, 1.6, (1, 0.6, 0.8, 0))),
    'clash_perfect': (1, 0.9, thud(0, 0.9, 1) + [L(0, 0.7, BELL, 5, length=0.8, fade=0.6), L(0, 0.5, BELL, 12, length=0.7, fade=0.5), L(0, 0.4, GLASS[5], 4)]),
    'clash_hit': (3, 0.5, thud(0, 1, 3) + [L(0, 0.35, BELL, 8, length=0.4, fade=0.3)]),
    'clash_miss': (1, 0.6, [L(0, 1, DEEP[1], -5, length=0.5, fade=0.3, hi=1800), L(0, 0.5, metal('metal_slam_01'), -6, bend=-5), L(0.05, 0.4, ZAP, -9, start=2.4, length=0.4, bend=-10, env=[1, 0])]),
    'clash_win': (1, 2.6, [L(0, 0.7, HIT, 3, length=0.35, rev=True), L(0.35, 1, CANNON, -1, length=2.1, fade=1.3), L(0.35, 0.8, CRACK, 0, length=0.7, fade=0.3), L(0.4, 0.5, CRACKERS, -2, start=6.5, length=2, env=[1, 0.6, 0.3, 0])] + notes(0.35, 0.0, (0, 7, 12), 0.35, BELL, 1.7) + rush(0.35, 0.6, 3, 2, 3, (1, 0.6, 0.2, 0))),
    'clash_beat': (1, 0.3, [L(0, 1, DRUM, -7), L(0, 0.35, CLICK, 2)]),
    'clash_countdown': (1, 0.5, [L(0, 1, DRUM, -10), L(0, 0.8, THUMP[1], -4), L(0, 0.4, CLANG[1], -2, length=0.4, fade=0.3)]),
    # --- Hakari ---
    'ball_throw': (1, 0.45, [L(0, 0.8, BING, 9, length=0.35, fade=0.3), L(0, 0.5, owl('click-finger-snap'), 3)] + air(0.01, 0.9, 6, 0.35, (12,))),
    'ball_hit': (1, 0.5, thud(0, 0.9, 1) + [L(0, 1, 'metal-impact-sounds/thud3.wav', 2), L(0, 0.5, 'metal-impact-sounds/clink1_0.wav', 0)]),
    'ball_ricochet': (3, 0.5, [L(0, 1, ['metal-impact-sounds/clink%s.wav' % n for n in ('1_0', '2', '3')], 3), L(0, 0.5, BING, 11, length=0.45, bend=3, fade=0.35), L(0, 0.6, B75 % 'hit_01', 0)]),
    'shutter_rise': (1, 0.8, rattle(0, 0.055, 10, 0.6, SHEET, -2, 7, length=0.2, fade=0.1) + [L(0.56, 1, metal('metal_slam_01'), 2), L(0.56, 0.6, CLANG[1], 0)]),
    'shutter_slam': (1, 1.0, [L(0, 1, metal('metal_slam_01'), -2), L(0, 0.9, SHEET[2], -4), L(0, 0.8, THUMP[0], -3), L(0, 0.6, owl('clamour6'), -1, length=0.9, fade=0.5)] + rattle(0.1, 0.06, 7, 0.25, SHEET, 0, 0, length=0.15, fade=0.1)),
    'rough_charge': (1, 1.5, crackle(0, 1, 1.45, -6, 1.4, (0.1, 0.4, 0.8, 1, 0), 8) + [L(0, 0.6, SCRAPE[2], -4, length=1.45, env=[0.1, 0.5, 1, 0], bend=7), L(0, 0.6, QUAKE, 2, start=0.4, length=1.45, env=[0.1, 0.6, 1, 0], bend=7)]),
    'rough_impact': (1, 1.3, thud(0, 1, -3) + [L(0, 0.9, CRACK, -2, length=0.7, fade=0.3), L(0, 0.8, CANNON, 1, length=1.1, fade=0.7), L(0.03, 0.5, SCRAPE[1], -5, length=0.6)] + crackle(0, 0.8, 0.9, -3) + stones(0.1, 0.9, 6, 0.35, 0.05, 203)),
    'fever_kick': (1, 0.65, thud(0, 1, 0) + air(0, 0.7, 0, 0.5, (33,))),
    'fever_rush': (1, 1.0, rush(0, 1, 5, 0.95, 3, (0.4, 1, 0.6, 0)) + rattle(0.04, 0.14, 6, 0.6, STEP, 0, 0, length=0.2, fade=0.1)),
    'door_open': (1, 0.7, rattle(0, 0.045, 9, 0.6, SHEET, 0, 6, length=0.16, fade=0.1) + [L(0.44, 1, CLUNK, -4), L(0.44, 0.8, metal('metal_slam_01'), 3)]),
    'door_block': (1, 0.7, [L(0, 1, SHEET[0], -3), L(0, 0.8, metal('metal_slam_01'), 1), L(0, 0.7, THUMP[1], 0), L(0, 0.4, BOWL, -5, length=0.6, fade=0.4)]),
    'door_slam': (1, 0.95, thud(0, 1, -2) + [L(0, 0.9, SHEET[2], -5), L(0, 0.9, metal('metal_slam_01'), -3), L(0.05, 0.6, metal('metal_falling_01'), -2, length=0.85, fade=0.4)]),
    'gamble_spin': (1, 3.0, rattle(0, 0.07, 41, 0.8, [CLICK, metal('tools_04'), CLICK], 0, 0, length=0.08, fade=0.05) + [L(0, 0.5, owl('record_player_loop'), 7, length=2.95, env=[0.3, 1, 1, 0.8, 0]), L(0, 0.3, KEYS[1], 0)]),
    'gamble_riichi': (1, 2.1, notes(0, 0.12, (0, 4, 7, 12, 0, 4, 7, 12, 2, 6, 9, 14), 0.7, BELL, 0.5) + notes(1.44, 0, (4, 7, 12, 16), 0.6, BELL, 0.65) + rattle(0, 0.06, 24, 0.6, DRUM, -2, 5, length=0.12, fade=0.06)),
    'gamble_signal': (1, 1.0, notes(0, 0.09, (5, 9, 12, 17), 0.8, BELL, 0.7) + [L(0.05, 0.4, KEYS[3], 5), L(0.3, 0.3, KEYS[4], 6)]),
    'gamble_stop': (1, 0.35, [L(0, 1, CLUNK, -3, length=0.3, fade=0.15), L(0, 0.8, DRUM, -3, length=0.2), L(0, 0.6, CLICK, -2)]),
    'gamble_miss': (1, 1.2, [L(0, 0.9, BOWL, -2, length=0.4, bend=-2, fade=0.2), L(0.28, 0.9, BOWL, -5, length=0.4, bend=-2, fade=0.2), L(0.56, 1, BOWL, -9, length=0.6, bend=-6, fade=0.4), L(0.56, 0.5, owl('clamour4'), -5, length=0.6, fade=0.3)]),
    'jackpot': (1, 3.0, thud(0, 0.7, -2) + notes(0, 0.1, (0, 4, 7, 12, 16, 19, 24), 0.6, BELL, 1.2) + notes(0.75, 0, (0, 7, 12, 16), 0.6, BELL, 1.3) + notes(0.75, 0, (-12, -5), 0.5, BOWL, 2) + rattle(0.7, 0.065, 32, 0.45, KEYS, 3, 0, length=0.3, fade=0.15)
                + [L(0.75, 0.6, CRACKERS, 2, start=6.5, length=2, env=[1, 0.6, 0.3, 0])]),
    'jackpot_heal': (1, 0.8, rush(0, 0.8, 7, 0.75, 4, (0.3, 1, 0.4, 0)) + notes(0.04, 0.06, (12, 16, 19), 0.6, BELL, 0.6) + [L(0, 0.35, GLASS[4], 6, rev=True)]),
    'jackpot_end': (1, 2.1, [L(i, 0.8, CLICK, -i * 2, length=0.1) for i in (0, 0.09, 0.19, 0.31, 0.45, 0.62, 0.83, 1.1)] + [L(0, 0.5, owl('record_player_loop'), 6, length=1.2, bend=-12, env=[1, 0.6, 0]), L(1.1, 0.9, BELL, 0, length=1.0, fade=0.8), L(1.1, 0.5, BELL, 7, length=0.9, fade=0.7)]),
    'lucky_hit': (4, 0.35, [L(0, 1, SMACK + [punch(23)], 3, length=0.3, fade=0.15), L(0, 0.7, THUMP + [THUMP[0]], 4, length=0.25, fade=0.1)]),
    'lucky_final': (1, 1.0, thud(0, 1, -3) + [L(0, 0.8, DEEP[0], -2, length=0.8, fade=0.5)] + rush(0, 0.7, 4, 0.9, 4, (1, 0.7, 0.2, 0))),
    'surge_vanish': (1, 0.45, air(0, 1, 5, 0.3, (24,)) + [L(0.05, 0.7, SFX + 'plop_01.ogg', -2)]),
    'surge_appear': (1, 0.4, [L(0, 0.8, swosh(33), 7, length=0.18, rev=True, lo=200), L(0.12, 0.8, owl('click-finger-snap'), -7), L(0.12, 0.5, SFX + 'plop_01.ogg', -4)]),
    'rhythm_beat': (1, 0.4, [L(0, 1, DRUM, -8), L(0, 0.8, THUMP[1], 0, length=0.2), L(0, 0.6, CLAP, 0, length=0.25, fade=0.15)]),
    'rhythm_tick': (1, 0.2, [L(0, 1, 'metal-impact-sounds/clink3.wav', 6, length=0.15, fade=0.1), L(0, 0.5, CLICK, 6)]),
    'side_dash': (2, 0.45, air(0, 1, 5, 0.3, (12, 22)) + [L(0.05, 0.4, SCRAPE[0], 2, length=0.3, fade=0.2)]),
    'awaken_grab': (1, 1.6, rush(0, 0.9, 5, 0.4, 9, (0.1, 0.5, 1)) + thud(0.38, 1, -4) + [L(0.38, 1, CANNON, -2, length=1.2, fade=0.8), L(0.38, 0.8, DEEP[2], -4, length=1, fade=0.6), L(0.38, 0.35, BOWL, -9, length=1.2, fade=0.9)]),
    'face_grater_throw': (1, 0.9, rush(0, 0.9, 2, 0.6, 5, (0.4, 1, 0.5, 0)) + air(0, 0.6, -4, 0.5, (31,)) + thud(0.48, 1, -4)),
    'zero_two_hit': (3, 0.4, air(0, 0.4, 7, 0.12, (12, 22, 33)) + thud(0.03, 1, 3)),
    'zero_two_barrage': (1, 2.5, rattle(0, 0.052, 46, 0.8, SMACK + THUMP + BODY[:1], 3, 2, length=0.18, fade=0.1) + rush(0, 0.5, 6, 2.45, 3, (0.4, 1, 1, 0))),
    'zero_two_boost': (2, 1.0, rush(0, 0.9, 1, 0.55, 14, (0.1, 0.5, 1)) + [L(0.52, 1, [CRACK, B75.split('/')[0] + '/bfh1_hit_01.ogg'], 5, length=0.35, fade=0.2)] + rush(0.52, 0.6, 9, 0.45, -5, (1, 0.4, 0))),
    'zero_two_slowdown': (1, 1.6, [L(0, 1, HOLE, 6, start=1, length=1.55, bend=-20, env=[0.6, 1, 0.7, 0]), L(0, 0.7, WHOOSH, 4, start=2.5, length=1.5, bend=-16, env=[0.5, 1, 0.5, 0])]),
    'zero_two_breathe': (1, 1.9, [L(0, 1, owl('breath-male'), -1, start=0, length=1.8, fade=0.5, lo=150), L(0.4, 0.25, CLOTH[1], 0, length=1.1, fade=0.4)]),
    'shutter_divide': (1, 1.0, [L(0, 0.8, SCRAPE[2], 2, length=0.5, env=[0.4, 1, 1], bend=6)] + rattle(0, 0.05, 9, 0.35, SHEET, 0, 4, length=0.12, fade=0.08) + [L(0.48, 1, metal('metal_slam_01'), -2), L(0.48, 0.8, SHEET[2], -3), L(0.48, 0.6, THUMP[0], -2)]),
    'rough_air': (1, 1.2, [L(0, 1, THUMP[0], -5), L(0, 0.9, BREAK, -4, length=0.8, fade=0.4)] + rush(0, 0.7, 2, 1, -5, (1, 0.7, 0.3, 0)) + crackle(0, 0.6, 0.8, -4) + stones(0.08, 0.9, 6, 0.4, 0.06, 204)),
    'fever_hit': (1, 0.8, thud(0, 0.9, -1) + thud(0.07, 1, -4) + air(0.05, 0.5, -4, 0.6, (31,))),
    'rushdown_rush': (1, 1.5, rattle(0, 0.13, 11, 0.9, STEP, 1, 1, length=0.2, fade=0.1) + rush(0, 0.8, 4, 1.45, 4, (0.3, 0.8, 1, 0))),
    'rushdown_grab': (1, 1.05, [L(0, 1, CLOTH[1], 4, length=0.25, fade=0.1), L(0, 0.8, BODY[0], 2, length=0.25, fade=0.1), L(0.15, 0.8, SCRAPE[1], -3, length=0.6, env=[0.6, 1, 0.8, 0])] + air(0.55, 0.9, -5, 0.45, (31,)) + stones(0.2, 0.7, 5, 0.2, 0.3, 205)),
    'overwhelm_swing': (1, 0.7, air(0, 1, -5, 0.6, (31,)) + rush(0, 0.7, 2, 0.6, 5, (0.4, 1, 0.5, 0))),
    'surge_dash': (1, 0.65, rush(0, 1, 6, 0.6, 5, (0.6, 1, 0.5, 0)) + air(0, 0.6, 1, 0.45, (32,)) + crackle(0, 0.6, 0.55, 0, 1.6, (0.5, 1, 0))),
    'surge_hit': (3, 0.8, thud(0, 1, 0) + [L(0, 0.6, DEEP, 0, length=0.6, fade=0.4)] + rush(0.02, 0.6, 3, 0.75, 11, (0.8, 0.8, 0.4, 0))),
    # --- Yuji and Sukuna ---
    'cursed_strikes_slide': (1, 0.95, [L(0, 1, SCRAPE[2], -1, start=0.2, length=0.9, env=[0.5, 1, 0.7, 0])] + rush(0, 0.6, 4, 0.9) + stones(0.05, 0.7, 7, 0.3, 0.12, 206, (0, 5))),
    'cursed_strikes_spin': (1, 0.6, air(0, 0.8, 0, 0.3, (32,)) + air(0.17, 1, 3, 0.4, (31,))),
    'crushing_charge': (1, 1.5, [L(0, 1, QUAKE, -1, start=0.4, length=1.45, env=[0.1, 0.5, 1, 0], bend=7)] + crackle(0, 0.9, 1.45, -4, 1.4, (0.1, 0.4, 1, 0), 7) + stones(0.3, 1.3, 8, 0.1, 0.4, 207, (-4, 2), 0.6)),
    'divergent_charge': (1, 0.8, rush(0, 0.7, 4, 0.75, 8, (0.1, 0.6, 1, 0)) + [L(0, 0.9, OCEAN, 12, start=5, length=0.75, env=[0.1, 0.7, 1, 0], bend=6)] + crackle(0.2, 0.45, 0.55, 0, 1.6, (0.2, 1, 0), 5)),
    'black_flash': (2, 1.8, thud(0, 1, -3) + [L(0, 1, CRACK, 3, length=0.5, fade=0.2), L(0, 0.8, CANNON, -5, length=1.75, fade=1)] + crackle(0, 1.2, 1.5, 1, 2.4, (1, 0.5, 0.8, 0.4, 0), -5) + [L(0.03, 0.5, GLASS[0], -7, length=0.7, fade=0.4), L(0.05, 0.6, HIT, -4, length=1.7, fade=0.9)]),
    'black_flash_chain': (1, 1.5, thud(0, 1, -1) + [L(0, 1, CRACK, 5, length=0.45, fade=0.2), L(0, 0.7, CANNON, 0, length=1.3, fade=0.8), L(0.02, 0.4, GLASS[2], -5, length=0.6, fade=0.3)] + crackle(0, 1.1, 1.1, 4, 2.4, (1, 0.4, 0.7, 0), -5)),
    'black_flash_windup': (1, 0.8, crackle(0, 1, 0.75, 3, 2.7, (0.6, 1, 0.3, 0.9, 0), 4) + [L(0, 0.6, swosh(33), 4, length=0.6, rev=True, lo=200)]),
    'black_flash_heavy': (1, 2.6, thud(0, 1, -5) + [L(0, 1, CRACK, 0, length=0.8, fade=0.3), L(0, 1, CANNON, -5, length=2.3, fade=1.3), L(0, 0.8, HIT, -5, length=2.2, fade=1.2), L(0.18, 0.5, GLASS[0], -9, length=1, fade=0.5)] + crackle(0, 1.1, 1.8, -2, 1.6, (1, 0.5, 0.9, 0.3, 0), -4) + stones(0.35, 2, 13, 0.5, 0.05, 208)),
    'kokusen': (1, 2.2, thud(0, 1, -4) + [L(0, 1, CRACK, 4, length=0.6, fade=0.3), L(0, 0.8, B75 % 'breaking_01', -5), L(0, 1, CANNON, -6, length=2, fade=1.2), L(0.12, 0.6, GLASS[3], -7, length=1.1, fade=0.5)] + crackle(0, 1.3, 1.9, 2, 1.4, (1, 0.7, 1, 0.5, 0), -7)),
    'manji_startup': (1, 0.55, [L(0, 1, CLOTH[0], 6, length=0.4, fade=0.2)] + air(0.04, 0.6, 3, 0.35, (12,)) + [L(0.25, 0.4, STEP[0], 2, length=0.25, fade=0.1)]),
    'manji_dodge': (1, 0.4, air(0, 1, 6, 0.3, (22,)) + [L(0, 0.4, CLOTH[1], 8, length=0.3, fade=0.2)]),
    'manji_swing': (1, 0.55, air(0, 1, 1, 0.5, (32,), 0.7)),
    'manji_slam': (1, 1.0, thud(0, 1, -5) + [L(0, 0.9, BREAK, -3, length=0.85, fade=0.4)] + air(0, 0.4, -3, 0.4, (31,)) + stones(0.08, 0.8, 5, 0.35, 0.06, 209)),
    'dismantle_finish': (1, 0.9, [L(0, 1, SLICE[0], -1), L(0, 0.8, DRAW, 5, length=0.4), L(0.05, 0.7, 'fleshy-bone-breaksnap-sfx/Wet Break 4.wav', -1, length=0.5, fade=0.2)] + air(0, 0.6, 5, 0.4, (31,))),
    'dismantle_spin': (1, 0.85, air(0, 0.8, 0, 0.35, (32,)) + [L(0.3, 1, SLICE[1], -2, length=0.5), L(0.3, 0.6, DRAW, 2)] + air(0.28, 0.7, 4, 0.5, (31,))),
    'open_hands': (1, 1.6, [L(0, 1, FIRE, -2, start=0.1, length=1.5, env=[0.8, 1, 0.7, 0]), L(0.1, 0.5, PAPER, 5, length=1.3, env=[0.4, 1, 0.8, 0]), L(0.1, 0.4, CRACKERS, 7, start=6, length=1.4, env=[0.3, 1, 0])]),
    'open_clap': (1, 0.8, [L(0, 1, CLAP, -2, length=0.4, fade=0.2), L(0, 0.7, THUMP[1], 0), L(0.02, 0.8, FIRE, 3, length=0.7, fade=0.4)]),
    'open_arrow': (1, 1.6, [L(0, 0.8, 'tree-creaking/tree_creak.flac', 2, start=0.6, length=1.3, env=[0.3, 1, 0.9, 0], bend=5), L(0, 1, FIRE, -5, length=1.55, env=[0.2, 0.6, 1, 0]), L(0, 0.4, PAPER, 2, length=1.5, env=[0.2, 0.7, 1, 0])] + rush(0, 0.5, 1, 1.5, 6, (0.1, 0.5, 1, 0))),
    'open_idle': (1, 4.0, [L(0, 0.9, STORM, -6, start=16, length=3.9, lo=80, hi=1800, env=[0, 1, 1, 0.9, 1, 0]), L(0, 0.7, FIRE, -9, length=3.3, env=[0.2, 1, 0.8, 0]), L(0, 0.35, PAPER, 0, length=1.7, fade=0.4), L(1.5, 0.35, PAPER, -3, length=2.1, fade=0.5), L(0, 0.4, CRACKERS, 6, start=5, length=3.8, env=[0, 1, 1, 0])]),
    'rush_start': (1, 0.9, [L(0, 1, CRACK, 3, length=0.4, fade=0.2), L(0, 0.7, CANNON, 5, length=0.6, fade=0.4)] + rush(0.02, 0.9, 8, 0.85, -7, (1, 0.8, 0.3, 0))),
    'rush_slam': (1, 1.3, thud(0, 1, -5) + [L(0, 1, WALL, -5, length=1.2, fade=0.6), L(0, 0.7, BREAK, -5, length=1, fade=0.5)] + stones(0.08, 1.05, 9, 0.45, 0.06, 210)),
    # --- Yuta and Rika ---
    'yuta_swing_1': (1, 0.4, [L(0, 0.6, DRAW, 6, length=0.25, fade=0.15)] + air(0, 1, 6, 0.35, (12,), 0.9)),
    'yuta_swing_4': (1, 0.6, [L(0.05, 0.6, DRAW, 1, length=0.45, fade=0.25)] + air(0, 1, 1, 0.55, (31,), 0.9)),
    'yuta_hit_2': (1, 0.45, [L(0, 1, SLICE[1], 2, length=0.4, fade=0.2), L(0, 0.6, BODY[1], 1, length=0.3, fade=0.15)]),
    'yuta_hit_up': (1, 0.8, [L(0, 1, SLICE[0], -2), L(0, 0.7, THUMP[1], 0), L(0.02, 0.5, DRAW, -1, bend=9)] + rush(0, 0.5, 5, 0.7, 8, (0.8, 0.8, 0.3, 0))),
    'yuta_metal_hit_1': (1, 0.5, thud(0, 0.8, 0) + [L(0, 1, CLANG[0], -3), L(0, 0.5, SHEET[0], 0)]),
    'yuta_metal_hit_2': (1, 0.6, thud(0, 0.8, -3) + [L(0, 1, metal('metal_slam_01'), 0), L(0, 0.7, CLANG[1], -5)]),
    'yuta_metal_hit_3': (1, 0.55, thud(0, 0.7, -1) + [L(0, 1, CLANG[2], -4), L(0, 0.7, SHEET[2], -2), L(0, 0.3, BOWL, 0, length=0.5, fade=0.4)]),
    'severing_swing_1': (1, 0.35, [L(0, 0.6, DRAW, 7, length=0.25, fade=0.15)] + air(0, 1, 7, 0.3, (22,), 0.9)),
    'severing_swing_2': (1, 0.35, [L(0, 0.6, DRAW, 5, length=0.25, fade=0.15)] + air(0, 1, 5, 0.3, (40,), 0.9)),
    'severing_swing_3': (1, 0.55, [L(0.03, 0.6, DRAW, 1, length=0.45, bend=6, fade=0.25)] + air(0, 1, 0, 0.5, (32,), 0.9)),
    'veilstep': (1, 0.55, [L(0, 1, CLOTH[2], 6, length=0.4, fade=0.2)] + air(0, 0.7, 3, 0.35, (33,)) + [L(0.32, 0.5, STEP[2], 0, length=0.2, fade=0.1)]),
    'resolute_grab': (1, 0.45, [L(0, 0.6, DRAW, 6, length=0.2, fade=0.05)] + air(0, 1, 5, 0.2, (12,), 0.9) + [L(0.2, 0.9, SFX + 'plop_01.ogg', -5)]),
    'resolute_swing': (1, 0.5, [L(0, 0.7, DRAW, 3, length=0.4, fade=0.2)] + air(0, 1, 4, 0.45, (31,), 1)),
    'resolute_slash': (1, 0.7, [L(0, 1, SLICE[0], 1), L(0, 0.8, SLICE[1], -3), L(0, 0.45, STEEL[2], 0, length=0.65, fade=0.5), L(0, 0.5, BODY[2], 0, length=0.3, fade=0.15)]),
    'resolute_bf_finish': (1, 2.2, thud(0, 1, -4) + [L(0, 1, CRACK, 2, length=0.7, fade=0.3), L(0, 1, CANNON, -4, length=2, fade=1.2), L(0, 0.7, SLICE[1], -5), L(0, 0.35, BOWL, -7, length=2, fade=1.5)] + crackle(0, 1.1, 1.6, 0, 1.6, (1, 0.5, 0.8, 0.2, 0), -5)),
    'outburst_parry': (1, 0.85, [L(0, 1, STEEL[1], -2, length=0.8, fade=0.5), L(0, 0.7, STEEL[2], -6, length=0.8, fade=0.5), L(0, 0.6, THUMP[1], 1)] + rush(0.02, 0.6, 5, 0.7, -5, (1, 0.6, 0.2, 0))),
    'second_wind_grab': (1, 0.8, [L(0, 0.8, CLOTH[1], 4, length=0.25, fade=0.1), L(0, 0.6, BODY[0], 0, length=0.4, fade=0.2)] + thud(0, 1, -3) + rush(0.05, 0.5, 0, 0.7, 4, (1, 0.7, 0))),
    'rika_summon': (1, 2.3, [L(0, 1, HOLE, -5, start=2, length=2.2, env=[0.2, 0.8, 1, 0], bend=4), L(0, 0.9, QUAKE, -6, start=0.3, length=2.2, env=[0.2, 0.8, 1, 0], bend=4), L(0.5, 0.8, owl('breath-male'), -11, length=1.7, fade=0.7, lo=60)] + rush(0, 0.8, -4, 2.2, 7, (0.1, 0.5, 1, 0))),
    'rika_move': (1, 1.0, rush(0, 1, -4, 0.95, 4, (0.2, 1, 0.6, 0)) + air(0.05, 0.6, -9, 0.8, (31,)) + [L(0.1, 0.4, CLOTH[0], -5, length=0.8, fade=0.4)]),
    'rika_launch': (1, 0.9, [L(0, 1, CANNON, 3, length=0.7, fade=0.5), L(0, 0.6, THUMP[0], -4)] + rush(0, 1, 4, 0.85, 7, (1, 1, 0.5, 0)) + stones(0.05, 0.6, 4, 0.3, 0.06, 212)),
    'rika_haymaker': (1, 0.9, rush(0, 1, -4, 0.85, 9, (0.2, 0.6, 1, 0.2)) + air(0.15, 0.7, -9, 0.7, (31,)) + [L(0, 0.6, OCEAN, 6, start=4, length=0.85, env=[0.2, 1, 0], bend=6), L(0, 0.4, CLOTH[0], -5, length=0.6, fade=0.3)]),
    'rika_throw_start': (1, 0.95, [L(0, 1, CLOTH[0], -3, length=0.4, fade=0.2), L(0, 1, BODY[1], -6, length=0.5, fade=0.2)] + rush(0.12, 0.9, -1, 0.8, 8, (0.2, 0.7, 1, 0))),
    'rika_throw_finish': (1, 1.1, air(0, 0.8, -7, 0.7, (31,)) + rush(0, 1, 1, 1.05, 8, (0.6, 1, 0.5, 0)) + [L(0, 0.7, CANNON, 1, length=0.8, fade=0.6), L(0, 0.5, THUMP[0], -4)]),
    'true_love_arm': (1, 1.2, [L(t, 0.7 + 0.05 * i, (SHEET + CLANG)[i % 6], -4 + i * 0.6, length=0.25, fade=0.12) for i, t in enumerate((0, 0.1, 0.19, 0.28, 0.36, 0.44, 0.51, 0.58, 0.65))] + [L(0.8, 1, metal('metal_slam_01'), -4), L(0.8, 0.8, CLUNK, -7), L(0.8, 0.6, THUMP[1], -3), L(0, 0.4, SCRAPE[1], -2, length=0.8)]),
    'elbow_barrage': (1, 2.0, rattle(0, 0.09, 20, 0.9, THUMP + DEEP[:2] + SMACK, -3, 0, length=0.3, fade=0.15) + rush(0, 0.45, -2, 1.95, 4, (0.4, 1, 1, 0))),
    'fakeout_swing': (1, 0.4, [L(0, 0.6, DRAW, 6, length=0.25, fade=0.12)] + air(0, 1, 6, 0.35, (24,), 1)),
    'fakeout_hit': (1, 0.45, [L(0, 1, SLICE[0], 1, length=0.4, fade=0.2), L(0, 0.6, BODY[2], 2, length=0.3, fade=0.15)]),
    'fakeout_burst': (1, 1.3, [L(0, 0.9, DEEP[1], -6, length=0.3, hi=700), L(0.2, 1, CRACK, 0, length=0.6, fade=0.3), L(0.2, 0.9, CANNON, 0, length=1, fade=0.7), L(0.2, 0.5, GLASS[2], -5)] + crackle(0.2, 0.7, 0.9, 0)),
    'aml_sword_ground': (3, 0.9, [L(0, 1, STEEL, -5, length=0.85, fade=0.5), L(0, 0.4, CLANG, -2), L(0, 0.8, [B75 % 'breaking_03', B75 % 'falling_02', B75 % 'falling_08'], -3), L(0, 0.6, THUMP, -1)]),
    'aml_pickup': (1, 0.7, [L(0, 0.9, SCRAPE[0], 4, length=0.3, fade=0.1), L(0.12, 1, DRAW, 0), L(0.2, 0.5, STEEL[2], 2, length=0.48, fade=0.4)]),
    'aml_run_slash': (1, 1.0, rattle(0, 0.12, 5, 0.7, STEP, 1, 0, length=0.18, fade=0.1) + rush(0, 0.4, 5, 0.6, 4, (0.2, 1)) + [L(0.56, 0.7, DRAW, 3, length=0.4, fade=0.2)] + air(0.52, 1, 3, 0.45, (31,), 1)),
    'aml_glass': (1, 2.3, [L(0, 1, B75 % 'breaking_01', -6), L(0, 0.9, CRACK, -3, length=0.8, fade=0.4), L(0, 0.6, CANNON, -2, length=1.4, fade=0.9)] + [L(0.03 + i * 0.11 + (i % 3) * 0.03, 1.0 - i * 0.045, GLASS[i % 6], -7 + (i * 5 % 9)) for i in range(18)]),
    'jacobs_ladder': (1, 4.0, [L(0, 0.35, BELL, s, length=1.5, rev=True) for s in (0, 7, 12)] + notes(1.4, 0.16, (0, 4, 7, 12, 16, 19, 24), 0.35, BELL, 1.4) + [L(0, 0.6, BOWL, s, length=2.6, rev=True) for s in (-5, 2)] + rush(0, 0.7, 2, 3, 8, (0.05, 0.4, 1, 0.8)) + [L(2.95, 1, CANNON, -4, length=1.05, fade=0.7), L(2.95, 0.8, HIT, -3, length=1.05, fade=0.7), L(2.95, 0.5, BOWL, -5, length=1.05, fade=0.7)]),
    # --- Ryu ---
    'ryu_granite_charge': (1, 1.25, [L(0, 1, QUAKE, 3, start=0.4, length=1.2, env=[0.2, 0.6, 1, 0], bend=8), L(0, 0.8, OCEAN, 10, start=8, length=1.2, env=[0.2, 0.7, 1, 0], bend=7)] + crackle(0, 0.9, 1.2, -2, 1.6, (0.2, 0.5, 1, 0), 6) + stones(0.2, 1.05, 6, 0.1, 0.35, 214, (-3, 3), 0.6)),
    'ryu_weave': (2, 0.35, air(0, 1, 4, 0.3, (24, 40)) + [L(0, 0.4, [CLOTH[0], CLOTH[1]], 7, length=0.3, fade=0.2)]),
    'ryu_unsat_dash': (1, 0.6, rush(0, 1, 3, 0.55, 4, (0.6, 1, 0.4, 0)) + air(0, 0.7, -2, 0.45, (31,)) + [L(0, 0.5, STEP[3], -2, length=0.2, fade=0.1)]),
    'ryu_final_hit_1': (1, 1.0, thud(0, 1, -4) + [L(0, 0.8, DEEP[0], -4, length=0.8, fade=0.4), L(0, 0.6, BANG, -4, length=0.7, fade=0.4)] + rush(0.05, 0.6, 2, 0.85, 7, (0.8, 0.8, 0.3, 0))),
    'ryu_helping_air': (1, 0.7, thud(0, 1, -2) + air(0, 0.8, -2, 0.5, (31,))),
    'ryu_comb': (1, 2.8, [L(t, 1, owl('pencil-scratch-1'), 3 + i, start=1 + 2.1 * i, length=0.6, env=[0.2, 1, 0.8, 0], lo=700) for i, t in enumerate((0, 0.95, 1.9))] + [L(t + 0.05, 0.4, CLOTH[1], 6, length=0.4, fade=0.2) for t in (0, 0.95, 1.9)]),
    'ryu_sweet_comb': (1, 0.8, [L(0, 1, owl('pencil-scratch-1'), 5, start=1, length=0.55, env=[0.2, 1, 0.8, 0], lo=700), L(0.5, 0.35, CLOTH[0], 7, length=0.25, fade=0.1)]),
    'ryu_sweet': (1, 0.6, [L(0, 0.9, owl('click-finger-snap'), 0)] + air(0.08, 0.7, 5, 0.4, (31,))),
    'ryu_recovery': (1, 1.6, [L(0, 1, HISS, -7, length=1.55, env=[1, 0.8, 0.5, 0]), L(0, 0.6, HISS, -13, length=1.55, env=[1, 0.6, 0.2, 0])]),
    'ryu_ult_fire': (1, 5.0, [L(0, 1, CANNON, -4, length=2.4, fade=1.4), L(0, 0.9, CRACK, -4, length=0.9, fade=0.4), L(0, 1, STORM, -1, start=12, length=4.9, env=[0.7, 1, 0.8, 1, 0.8, 0.9, 0.5, 0], bend=3), L(0, 1, QUAKE, 0, start=0.3, length=4.9, env=[0.6, 1, 0.7, 1, 0.8, 0.5, 0], bend=2), L(0, 0.7, WALL, -8, length=2.2, fade=1),
                              L(0, 0.7, RAM, -3, start=2.4, length=4.8, env=[0.4, 1, 0.8, 0.9, 0.3, 0])] + crackle(0, 0.9, 4.8, -5, 0.1, (0.6, 1, 0.8, 1, 0.5, 0), 3) + stones(0.4, 4.3, 26, 0.45, 0.2, 215, (-9, -1), 1)),
    'ryu_after_swing': (1, 0.6, air(0, 1, -5, 0.55, (31,), 0.6) + rush(0, 0.4, 0, 0.5)),
    'ryu_after_dash': (1, 0.6, rush(0, 1, 4, 0.55, 5, (0.5, 1, 0.4, 0)) + air(0, 0.6, 0, 0.4, (32,))),
    'ryu_noidea_start': (1, 0.85, [L(t, 0.9, B75.replace('rock_%s', 'wood_%s') % 'breaking_02', -2 + i * 2, length=0.15, fade=0.08) for i, t in enumerate((0.05, 0.16, 0.24, 0.35))] + [L(0, 0.8, QUAKE, 1, start=0.4, length=0.8, env=[0.2, 0.8, 1, 0], bend=5), L(0, 0.4, CLOTH[0], 2, length=0.5, fade=0.2)]),
    'ryu_dessert_start': (1, 0.75, [L(t, 0.9, B75.replace('rock_%s', 'wood_%s') % 'breaking_02', i * 2, length=0.13, fade=0.07) for i, t in enumerate((0.02, 0.1, 0.19))] + air(0.25, 0.9, 1, 0.45, (31,))),
    'ryu_dessert_slide': (1, 0.8, [L(0, 1, SCRAPE[2], -3, start=0.2, length=0.75, env=[0.6, 1, 0.6, 0]), L(0, 0.6, BODY[0], 0, length=0.3, fade=0.15)] + stones(0.05, 0.6, 6, 0.3, 0.1, 216, (0, 5))),
    'ryu_dessert_long_hit': (1, 1.2, thud(0, 1, -5) + [L(0, 0.9, CANNON, 0, length=1.1, fade=0.7), L(0, 0.7, DEEP[2], -4, length=0.9, fade=0.5)] + rush(0, 0.5, 0, 0.8, 5, (1, 0.6, 0))),
    'ryu_dodge': (2, 0.35, air(0, 1, 5, 0.3, (12, 33)) + [L(0.02, 0.4, [STEP[0], STEP[1]], 3, length=0.2, fade=0.1)]),
    'ryu_invited_full_charge': (1, 1.25, rush(0, 0.8, 4, 0.8, 14, (0.1, 0.5, 1)) + crackle(0, 0.9, 0.8, -2, 1.6, (0.2, 0.6, 1), 10) + thud(0.78, 1, -2) + [L(0.78, 0.9, CANNON, 2, length=0.45, fade=0.35), L(0.78, 0.4, BING, 2, length=0.45, fade=0.4)]),
    'ryu_noidea_hit': (1, 0.55, [L(0, 0.8, CLOTH[1], 4, length=0.25, fade=0.1)] + thud(0.05, 1, -2) + [L(0.05, 0.5, BODY[0], -2, length=0.35, fade=0.2)]),
}


def build(name):
    n, seconds, layers = S[name]

    def make(v):
        m = g.Mix(seconds)
        drift = (0, 0.8, -0.8, 1.4)[v]
        for lay in layers:
            if lay[0] == 'rubble':
                t0, t1, k, a, b, seed, pitch, power = lay[1]
                m.rubble(t0, t1, k, a, b, seed + 50 * v, pitch, power)
                continue
            at, gain, path, pitch, kw = lay
            pitch = pitch[v % len(pitch)] if isinstance(pitch, list) else pitch
            m.add(at, gain, path[v % len(path)] if isinstance(path, list) else path, pitch + drift, **kw)
        return m
    make.__name__ = name
    return make


if __name__ == '__main__':
    g.SCRIPT = 'tools/gen_combat_sounds.py'
    g.EVENTS = [build(k) for k in S]
    g.VARIANTS = {k: v[0] for k, v in S.items() if v[0] > 1}
    g.main(sys.argv[1:])
