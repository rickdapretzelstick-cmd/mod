#!/usr/bin/env python3
"""Gojo's Blue, Red and Purple sounds, cut together from CC0 recordings in the library (tools/cc0_library.py) to match the
voxel look: stone grinding and sucked inward for Blue, blasts and rubble for Red, rumble and sparks tearing loose for
Purple. Nothing synthesised, nothing from a game. Writes the files, their sounds.json entries and the ledger.

Each file is mastered at the loudness it should play at and used at sounds.json volume 1: Minecraft clamps
code volume x sounds.json volume at 1, and these are played at up to 4, so a lower volume there would not turn them down.

    python3 tools/gen_gojo_sounds.py [name ...]"""
import datetime
import functools
import hashlib
import json
import os
import subprocess
import sys

import numpy as np
from scipy.signal import butter, sosfilt

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import audio_levels  # noqa: E402  (K-weighted loudness, target per event)

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
RAW = os.path.expanduser('~/.cache/jjk-sfx/cc0/raw')
SND = os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds')
SR = 44100

B75 = '75-cc0-breaking-falling-hit-sfx/sfx_breaking_and_falling.zip.d/bfh1_rock_%s.ogg'
STONES = [B75 % ('falling_0%d' % i) for i in (1, 2, 3, 4, 5, 7, 8)] + [B75 % ('breaking_0%d' % i) for i in (1, 2, 3)]
BREAK = 'various-sound-effects-0/break_stone.wav'
QUAKE = 'earthquake-and-open-sesame/shake.flac'
CANNON = 'battle-at-sea/cannon_fire_1.ogg'
WALL = 'battle-at-sea/cannon_hit_wall_no_splash.ogg'
HIT = 'battle-at-sea/cannon_hit_1.ogg'
WRECK = 'battle-at-sea/ship_destroyed_1.ogg'
RAM = 'battle-at-sea/ship_ram_ship_1.ogg'
STORM = 'storm-arwen-2022/storm_arwen_2022.flac'
WHOOSH = 'air-whoosh/whoosh2_0.wav'
OCEAN = 'underwater-or-space-engine-rumble/deep_rumble.ogg'
SPARKS = 'electricity-game-sound-pack/snaploop.wav'
CRACKERS = '25-cc0-bang-firework-sfx/25-CC0-bang-sfx.zip.d/fw_loop.ogg'
BANG = '25-cc0-bang-firework-sfx/25-CC0-bang-sfx.zip.d/bang_03.ogg'
CRACK = '25-cc0-bang-firework-sfx/25-CC0-bang-sfx.zip.d/cannon_01.ogg'
FAR = 'muffled-distant-explosion/NenadSimic - Muffled Distant Explosion.wav'

SCRIPT = 'tools/gen_gojo_sounds.py'
cache = {}


@functools.lru_cache(None)
def find(path):
    """The archives keep their own folder names: fall back to the file's name inside its entry."""
    if os.path.exists(os.path.join(RAW, path)):
        return path
    entry, base = path.split('/')[0], os.path.basename(path)
    for r, _, fs in sorted(os.walk(os.path.join(RAW, entry))):
        if base in fs and '__MACOSX' not in r:
            return os.path.relpath(os.path.join(r, base), RAW)
    raise SystemExit('not in the library: ' + path)


def raw(path):
    if path not in cache:
        b = subprocess.run(['ffmpeg', '-v', 'error', '-nostdin', '-i', os.path.join(RAW, find(path)), '-ac', '1', '-ar', str(SR), '-f', 'f32le', '-'],
                           capture_output=True, check=True).stdout
        x = np.frombuffer(b, np.float32).astype(float)
        x = x - x.mean()
        on = np.nonzero(np.abs(x) > 0.03 * np.abs(x).max())[0][0]
        cache[path] = x[max(0, on - 60):]
    return cache[path]


def band(x, lo=None, hi=None):
    if lo:
        x = sosfilt(butter(2, lo, 'high', fs=SR, output='sos'), x)
    if hi:
        x = sosfilt(butter(2, hi, 'low', fs=SR, output='sos'), x)
    return x


class Mix:
    def __init__(self, seconds):
        self.x, self.used = np.zeros(int(seconds * SR)), {}

    def add(self, at, gain, path, pitch=0.0, start=0.0, length=None, rev=False, lo=None, hi=None, env=None, bend=0.0, fade=0.03, rise=0.0):
        """One recording at `at` seconds. pitch: semitones; bend: extra semitones reached by its end; length: seconds as
        played; env: loudness points spread evenly over it; rev: backwards (a crash becomes a suck-in)."""
        x = raw(path)[int(start * SR):]
        n = int(length * SR) if length else int(len(x) / 2 ** (pitch / 12))
        pos = np.cumsum(2 ** ((pitch + bend * np.linspace(0, 1, n)) / 12))
        n = int(np.searchsorted(pos, len(x) - 1))
        x = np.interp(pos[:n], np.arange(len(x)), x)
        x = band(x, lo, hi)
        x = x / (np.abs(x).max() + 1e-9)
        f = min(n, int(fade * SR))
        if f:
            x[-f:] *= np.linspace(1, 0, f) ** 2
        if rev:
            x = x[::-1]
        if rise:
            x[:int(rise * SR)] *= np.linspace(0, 1, len(x[:int(rise * SR)])) ** 2
        if env:
            x = x * np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(env)), env)
        k = int(at * SR)
        n = min(n, len(self.x) - k)
        self.x[k:k + n] += gain * x[:n]
        self.used.setdefault(find(path), round(start, 2))
        return self

    def rubble(self, t0, t1, n, g0, g1, seed, pitch=(-7, 0), power=1.0, rev=False, hi=None):
        """n stones tumbling between t0 and t1. power < 1 crowds them towards the end, > 1 towards the start."""
        r = np.random.default_rng(seed)
        for i in range(n):
            u = ((i + r.uniform(0.1, 0.9)) / n) ** power
            self.add(t0 + (t1 - t0) * u, 1.5 * (g0 + (g1 - g0) * u) * r.uniform(0.6, 1), STONES[r.integers(len(STONES))], r.uniform(*pitch), rev=rev, hi=hi)
        return self


def blue_cast(v):
    # A short breath in, dust and pebbles dragged with it.
    return Mix(0.85).add(0, 1, WHOOSH, 3, 3.6, 0.7, lo=120, env=[0.05, 0.3, 1, 0.1], bend=5).rubble(0.05, 0.5, 5, 0.1, 0.4, 11 + v, (0, 5), 0.6, rev=True) \
        .add(0.1, 0.5, OCEAN, 7, 6, 0.6, env=[0, 1, 0])


def blue_spawn(v):
    # The hole opens: a slab torn backwards into it, then a dull shut.
    return Mix(1.15).add(0, 0.9, WALL, -3 - v, 0, 0.62, rev=True, hi=3500).add(0, 0.6, WHOOSH, -3, 3.4, 0.7, env=[0.1, 0.5, 1, 0], bend=7) \
        .rubble(0.05, 0.55, 8, 0.15, 0.6, 21 + v, (-5, 1), 0.6, rev=True).add(0.6, 1, FAR, 5, 0, 0.5, fade=0.3).add(0.6, 0.4, BREAK, -4 + v, 0, 0.4, fade=0.25)


def loop(m, period):
    """For a hum the client starts again every `period` seconds: the overlap is faded so that the copies add up evenly."""
    n = len(m.x) - int(period * SR)
    w = np.sin(np.linspace(0, np.pi / 2, n))
    m.x[:n] *= w
    m.x[-n:] *= w[::-1]
    return m


def blue_hum(v):
    m = Mix(2.3).add(0, 1, OCEAN, 9, 3 + 7 * v, 2.3, fade=0).add(0, 0.35, QUAKE, 2, 0.6 + v, 2.3, lo=150, hi=1500, fade=0)
    return loop(m.rubble(0.2, 1.9, 5, 0.12, 0.12, 31 + v, (-6, 0), hi=3000), 1.5)


def blue_collapse(v):
    return Mix(1.5).add(0, 0.7, WHOOSH, 0, 3.4, 0.5, env=[0.1, 0.4, 1], bend=9).rubble(0, 0.42, 8, 0.2, 0.6, 41, (-4, 3), 0.55, rev=True) \
        .add(0.5, 1, WALL, -4, 0, 0.9, fade=0.5).add(0.5, 0.8, FAR, 4, 0, 0.9, fade=0.5).rubble(0.6, 1.1, 5, 0.35, 0.1, 42, (-6, 0))


def red_charge(v):
    return Mix(1.25).add(0, 1.1, SPARKS, -5, 1.6, 1.2, env=[0.1, 0.3, 0.6, 1, 0.3], bend=5).add(0, 0.8, QUAKE, 2, 0.4, 1.2, env=[0.1, 0.5, 1, 0.2], bend=6) \
        .rubble(0.3, 1.05, 7, 0.1, 0.45, 51, (-2, 4), 0.6)


def red_compress(v):
    # Rock being crushed smaller and smaller.
    return Mix(1.25).add(0, 0.8, RAM, -2, 2.6, 1.2, lo=120, env=[0.2, 0.6, 1, 0.5], bend=8).rubble(0, 1.05, 14, 0.25, 0.7, 61, (-7, -1), 0.55) \
        .add(0, 0.35, SPARKS, 0, 2.4, 1.2, env=[0, 0.3, 1, 0.1], bend=4)


def red_fire(v):
    return Mix(1.1).add(0, 1, CRACK, -1 - v, 0, 0.6, fade=0.3).add(0, 0.9, CANNON, 3 - v, 0, 0.8, fade=0.5).add(0.02, 0.5, WHOOSH, 6, 4.35, 0.7, lo=300, env=[1, 0.7, 0.2, 0], bend=-9) \
        .rubble(0.08, 0.7, 6, 0.35, 0.08, 71 + v, (-3, 3), 1.4)


def red_amplified(v):
    return Mix(2.0).add(0, 1, CRACK, -5, 0, 0.9, fade=0.4).add(0, 1, CANNON, -2, 0, 1.6, fade=0.9).add(0.01, 0.8, WALL, -5, 0, 1.4, fade=0.6).add(0, 0.5, BREAK, -5, 0, 1.4, fade=0.5) \
        .rubble(0.12, 1.5, 14, 0.5, 0.06, 81, (-7, 0), 1.4)


def max_blue_wind(v):
    # A real gale (Storm Arwen, 2022) with rubble being carried round in it.
    return Mix(3.2).add(0, 1, STORM, 4, 14, 3.1, lo=70, env=[0.1, 0.8, 1, 1, 0.7, 0], bend=3).add(0, 0.6, WHOOSH, -5, 0.4, 3, env=[0.1, 0.8, 1, 0.6, 0]) \
        .rubble(0.3, 2.7, 16, 0.12, 0.4, 91, (-7, 0), 0.8)


def max_blue_absorb(v):
    return Mix(1.8).add(0, 1, HIT, 0, 0, 1.05, rev=True, hi=5000).add(0, 0.7, WHOOSH, -4, 3.2, 1.1, env=[0.1, 0.4, 1, 0.1], bend=10).rubble(0, 0.95, 16, 0.2, 0.8, 101, (-7, 0), 0.5, rev=True) \
        .add(1.05, 1, WALL, -6, 0, 0.7, fade=0.4).add(1.05, 0.7, BREAK, -3, 0, 0.7, fade=0.4)


def max_blue_hum(v):
    m = Mix(2.8).add(0, 1, OCEAN, 5, 4 + 8 * v, 2.8, fade=0).add(0, 0.7, QUAKE, -3, 0.5 + 0.6 * v, 2.8, hi=1800, fade=0).add(0, 0.35, STORM, 0, 12 + 4 * v, 2.8, lo=150, fade=0)
    return loop(m.rubble(0.2, 2.4, 9, 0.2, 0.2, 111 + v, (-9, -2), hi=3500), 1.8)


def max_blue_collapse(v):
    return Mix(2.9).add(0, 0.8, HIT, 2, 0, 0.5, rev=True).add(0, 0.5, WHOOSH, 0, 3.4, 0.5, env=[0.2, 0.5, 1], bend=10).add(0.5, 1, HIT, -4, 0, 2.2, fade=1.2) \
        .add(0.5, 0.9, WALL, -7, 0, 1.6, fade=0.8).add(0.5, 0.7, CANNON, -5, 0, 2, fade=1).rubble(0.6, 2.3, 20, 0.55, 0.06, 121, (-9, -1), 1.4)


def max_red_charge(v):
    return Mix(1.65).add(0, 1, QUAKE, -1, 0.4, 1.6, env=[0.1, 0.4, 0.8, 1, 0.2], bend=7).add(0, 1, SPARKS, -7, 1.4, 1.6, env=[0.1, 0.4, 1, 0.3], bend=8) \
        .add(0, 0.6, STORM, 3, 15, 1.6, env=[0, 0.3, 1, 0], bend=8).rubble(0.2, 1.4, 14, 0.1, 0.6, 131, (-6, 1), 0.55)


def max_red_fire(v):
    return Mix(1.9).add(0, 1, CANNON, 0, 0, 1.7, fade=1).add(0, 0.9, CRACK, -3, 0, 0.9, fade=0.4).add(0, 0.7, BANG, -4, 0, 1.2, fade=0.6) \
        .add(0.02, 0.7, WHOOSH, 5, 4.2, 1.1, lo=250, env=[1, 0.8, 0.4, 0], bend=-12).rubble(0.1, 1.4, 12, 0.45, 0.06, 141, (-6, 1), 1.4)


def red_max_blackflash(v):
    return Mix(2.4).add(0, 1, CRACK, 2, 0, 0.6, fade=0.3).add(0.05, 1, CANNON, -4, 0, 2.2, fade=1.2).add(0.05, 0.8, HIT, -2, 0, 2, fade=1).add(0, 0.55, SPARKS, 0, 2.4, 1.6, env=[1, 0.6, 0.4, 0.1, 0]) \
        .rubble(0.2, 1.9, 14, 0.5, 0.06, 151, (-8, 0), 1.4)


def purple_form(v):
    # Played low for the blue half and high for the red one.
    return Mix(2.55).add(0, 1, QUAKE, 0, 0.4, 2.5, env=[0.05, 0.4, 0.8, 1, 0], bend=5).add(0, 0.6, OCEAN, 8, 5, 2.5, env=[0, 0.6, 1, 0]).add(0, 0.8, SPARKS, -4, 0.8, 2.5, env=[0, 0.2, 0.6, 1, 0], bend=5) \
        .rubble(0.2, 2.2, 14, 0.1, 0.45, 161, (-6, 0), 0.65, rev=True)


def purple_fusion(v):
    # The two halves slam together and grind against each other.
    return Mix(2.35).add(0, 1, WALL, -4, 0, 1.4, fade=0.6).add(0, 0.8, CANNON, -3, 0, 1.5, fade=0.9).add(0.05, 0.7, SPARKS, -3, 1.8, 2.2, env=[1, 0.7, 0.9, 1, 0], bend=4) \
        .add(0.1, 0.5, CRACKERS, -5, 6.5, 2.1, env=[0.4, 0.7, 1, 0]).add(0.1, 0.7, QUAKE, 3, 0.4, 2.1, env=[0.6, 0.7, 1, 0], bend=6).rubble(0.1, 2.0, 14, 0.4, 0.4, 171, (-7, 0))


def unlimited_purple_start(v):
    # Coming apart: a rumble that will not hold still, cracks closer and closer together, sparks, the ground going.
    m = Mix(3.3).add(0, 1, QUAKE, -4, 0.3, 3.2, env=[0.1, 0.6, 0.2, 0.75, 0.3, 0.9, 0.45, 1, 0.8, 0.1], bend=11).add(0, 0.5, OCEAN, 4, 5, 3.2, env=[0.2, 0.5, 0.8, 1, 0], bend=6) \
        .add(0, 1.1, SPARKS, -6, 0.2, 3.2, env=[0, 0.6, 0.1, 0.7, 0.3, 1, 0.8, 0.1], bend=9).add(0.3, 0.6, WRECK, -3, 3, 2.9, env=[0.1, 0.4, 0.8, 1, 0], bend=5) \
        .rubble(0.1, 3.0, 26, 0.15, 0.6, 181, (-9, 1), 0.55)
    for i, t in enumerate((0.35, 1.15, 1.75, 2.2, 2.5, 2.72, 2.9)):
        m.add(t, 0.9 + 0.1 * i, (CRACK, BREAK)[i % 2], -6 + i, 0, 0.5, fade=0.3)
    return m


def max_charge(v):
    # Shared by every character's maximum technique: power gathering, then a hit as it locks in.
    return Mix(1.6).add(0, 0.7, QUAKE, 1, 0.4, 0.75, env=[0.1, 0.5, 1], bend=6).add(0, 0.7, WHOOSH, 0, 3.4, 0.75, env=[0.1, 0.4, 1], bend=8).add(0.75, 1, CANNON, 2, 0, 0.8, fade=0.6) \
        .add(0.75, 0.5, BREAK, -2, 0, 0.7, fade=0.4)


VARIANTS = {'blue_cast': 2, 'blue_spawn': 2, 'blue_hum': 2, 'red_fire': 2, 'max_blue_hum': 2}
EVENTS = [blue_cast, blue_spawn, blue_hum, blue_collapse, red_charge, red_compress, red_fire, red_amplified, max_blue_wind, max_blue_absorb, max_blue_hum, max_blue_collapse,
          max_red_charge, max_red_fire, red_max_blackflash, purple_form, purple_fusion, unlimited_purple_start, max_charge]


def master(x, name):
    """To the event's target loudness, transients rounded off (never clipped), peak at most -1.5 dB."""
    x = band(x, 32)
    x = 0.7 * x + 0.9 * band(x, 450)  # the stones and sparks in front of the rumble: small speakers play little else
    x[-int(0.02 * SR):] *= np.linspace(1, 0, int(0.02 * SR))
    want = audio_levels.target_db(name) - 20 * np.log10(audio_levels.code_volumes().get(name, 1.0))
    x = x / np.abs(x).max()
    drive = 1.0
    for _ in range(40):
        y = np.tanh(x * drive) * 0.84
        y /= max(1.0, np.abs(y).max() / 0.84)
        d = want - audio_levels.level(y, SR)
        if abs(d) < 0.1 or drive > 6:
            break
        drive *= 10 ** (d / 20)
    return y


def recording(led, idx, path):
    if path in led['recordings']:
        return
    entry, arch = path.split('/')[:2]
    e = idx[entry]
    assert e['licenses'] and all('CC0' in x for x in e['licenses']) or 'CC0' in e['licenses'], (entry, e['licenses'])
    arch = arch[:-2] if arch.endswith('.d') else arch
    f = os.path.join(RAW, entry, arch)
    led['recordings'][path] = {
        'entry': 'https://opengameart.org/content/' + entry, 'title': e['title'], 'author': e['author'], 'licence': 'CC0 1.0',
        'licence_url': 'https://creativecommons.org/publicdomain/zero/1.0/', 'listed_licences': e['licenses'], 'download': arch,
        'download_sha256': hashlib.sha256(open(f, 'rb').read()).hexdigest(),
        'downloaded': datetime.date.fromtimestamp(os.path.getmtime(f)).isoformat(), 'member': path}


def main(only):
    led_p, sj_p = os.path.join(HERE, 'audio_sources.json'), os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds.json')
    led_t, sj_t = open(led_p).read(), open(sj_p).read()
    led, sj = json.loads(led_t), json.loads(sj_t)
    idx = json.load(open(os.path.expanduser('~/.cache/jjk-sfx/cc0/oga_index.json')))
    for fn in EVENTS:
        name = fn.__name__
        if only and name not in only:
            continue
        # Recorded variants another script made stay as they are; this one fills up the rest.
        names = [x for x in sj[name]['sounds'] if (x if isinstance(x, str) else x['name']).startswith('jjk:')
                 and led['files'].get((x if isinstance(x, str) else x['name'])[4:] + '.ogg', {}).get('built_by') != SCRIPT]
        taken = {(x if isinstance(x, str) else x['name'])[4:] for x in names}
        free = [f for f in ([name] if VARIANTS.get(name, 1) == 1 else [f'{name}_{i + 1}' for i in range(9)]) if f not in taken]
        for v in range(max(1, VARIANTS.get(name, 1) - len(names))):
            m = fn(v)
            y = master(m.x, name)
            f = free[v]
            subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', '-map_metadata', '-1', '-c:a', 'libvorbis', '-q:a', '6',
                            os.path.join(SND, f + '.ogg')], input=y.astype(np.float32).tobytes(), check=True)
            for p in m.used:
                recording(led, idx, p)
            if name not in taken:
                led['files'].pop(name + '.ogg', None)
            led['files'][f + '.ogg'] = {'event': name, 'built_by': SCRIPT, 'from': [{'recording': p, 'start_s': s} for p, s in m.used.items()],
                                        'processing': 'layered, pitched, some reversed, filtered, faded, levelled'}
            names.append('jjk:' + f)
            print(f'{f:26s} {len(y) / SR:.2f} s  level {audio_levels.level(y, SR):.1f} dB  peak {20 * np.log10(np.abs(y).max()):.1f} dB')
        sj[name]['sounds'] = names
    for p, t, d in ((led_p, led_t, led), (sj_p, sj_t, sj)):
        ind = len(t.split('\n')[1]) - len(t.split('\n')[1].lstrip())
        with open(p, 'w') as f:
            json.dump(d, f, indent=ind, ensure_ascii='\\u' in t)
            if t.endswith('\n'):
                f.write('\n')


if __name__ == '__main__':
    main(sys.argv[1:])
