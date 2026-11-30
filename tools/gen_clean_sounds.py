#!/usr/bin/env python3
"""
The clean build's sounds: an original, synthesised replacement (no samples) for every sound event that
tools/roblox_sounds.py builds from Jujutsu Shenanigans' audio. Each replacement keeps its file's name, length and
loudness, so moves stay in time and the mix stays balanced; the mod's code is untouched.

Each sound is sorted into a kind by its name (a swing, a light hit, a heavy impact, an explosion, a charge, a beam, a
blade, glass, a gambling chime, a door, a pachinko ball, a domain, a voice line, music...) and built from that kind's
recipe, varied by a seed from its name. Voice lines become wordless stingers; music becomes original loops.

    python3 tools/gen_clean_sounds.py      # writes src/clean/resources/assets/jjk/sounds/*.ogg (the clean jar's overlay)

Then ./gradlew cleanJar builds build/libs/jujutsu-<version>-clean.jar.
"""
import hashlib
import importlib.util
import json
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
import soundfile as sf
from scipy.signal import butter, fftconvolve, sosfilt

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds')
OUT = os.path.join(ROOT, 'src/clean/resources/assets/jjk/sounds')
SR = 48000


# ---------------------------------------------------------------- building blocks

def t_axis(sec):
    return np.arange(max(1, int(SR * sec))) / SR


def sos(kind, f, order=4):
    return butter(order, f, btype=kind, fs=SR, output='sos')


def lp(x, f):
    return sosfilt(sos('low', min(f, SR / 2 - 100)), x)


def hp(x, f):
    return sosfilt(sos('high', max(20, f)), x)


def bp(x, lo, hi):
    return sosfilt(sos('band', [max(20, lo), min(hi, SR / 2 - 100)]), x)


def norm(x):
    return x / (np.max(np.abs(x)) + 1e-9)


def fit(x, n):
    out = np.zeros(n)
    m = min(n, len(x))
    out[:m] = x[:m]
    return out


def env_exp(t, decay, attack=0.001):
    return np.minimum(1, t / max(attack, 1e-4)) * np.exp(-t / decay)


def sweep_tone(t, f0, f1, curve=1.0, harm=(1.0,)):
    k = (t / max(t[-1], 1e-6)) ** curve
    f = f0 + (f1 - f0) * k
    ph = 2 * np.pi * np.cumsum(f) / SR
    return sum(a * np.sin((i + 1) * ph) for i, a in enumerate(harm))


def room(x, rng, length=0.4, dark=3000, wet=0.3):
    n = int(SR * length)
    ir = lp(rng.standard_normal(n) * np.exp(-np.arange(n) / (SR * length / 5)), dark)
    w = fftconvolve(x, norm(ir))[: len(x)]
    return x + wet * norm(w) * (np.max(np.abs(x)) + 1e-9)


def transient(rng, t, cutoff, decay):
    return hp(rng.standard_normal(len(t)), cutoff) * env_exp(t, decay, 0.0002)


# ---------------------------------------------------------------- recipes (each returns a mono signal of length t)

def whoosh(rng, t, bright=1.0):
    n = rng.standard_normal(len(t))
    dur = t[-1] + 1e-6
    peak = min(0.35, dur * 0.4)
    e = np.where(t < peak, (t / peak) ** 1.5, np.exp(-(t - peak) / max(0.05, dur * 0.35)))
    lo = bp(n, 300 * bright, 1800 * bright)
    hi = bp(n, 1200 * bright, 7000 * bright)
    k = np.clip(t / dur, 0, 1)
    return (hi * (1 - k) + lo * k) * e


def hit_light(rng, t):
    return room(transient(rng, t, 2200, 0.007) + 0.8 * norm(lp(rng.standard_normal(len(t)), 1600)) * env_exp(t, 0.05)
                + 0.6 * sweep_tone(t, 200, 110, 0.3) * env_exp(t, 0.06), rng, 0.2, 2500, 0.25)


def hit_heavy(rng, t):
    return room(transient(rng, t, 1600, 0.014) + norm(lp(rng.standard_normal(len(t)), 900)) * env_exp(t, 0.12)
                + 1.1 * sweep_tone(t, 90, 38, 0.3) * env_exp(t, 0.25), rng, 0.4, 2200, 0.4)


def slam(rng, t):
    debris = np.zeros(len(t))
    for _ in range(10):
        at = int(SR * min(t[-1] * 0.8, 0.05 + rng.random() * 0.6))
        k = transient(rng, t_axis(0.05), 3000, 0.006) * (0.15 + 0.25 * rng.random())
        debris[at:at + len(k)] += k[: len(debris) - at]
    rumble = norm(lp(rng.standard_normal(len(t)), 200)) * env_exp(t, 0.5, 0.01)
    return room(hit_heavy(rng, t) + 0.5 * rumble + debris, rng, 0.5, 2000, 0.3)


def explosion(rng, t):
    crackle = np.zeros(len(t))
    for _ in range(30):
        at = int(SR * min(t[-1] * 0.9, rng.random() * min(1.2, t[-1])))
        k = transient(rng, t_axis(0.03), 3500, 0.004) * (0.1 + 0.25 * rng.random())
        crackle[at:at + len(k)] += k[: len(crackle) - at]
    body = norm(lp(rng.standard_normal(len(t)), 600)) * env_exp(t, max(0.3, t[-1] * 0.35), 0.004)
    sub = sweep_tone(t, 70, 25, 0.25) * env_exp(t, max(0.4, t[-1] * 0.4))
    return room(transient(rng, t, 1200, 0.03) + body + 1.2 * sub + crackle, rng, 0.8, 1800, 0.45)


def charge(rng, t):
    dur = t[-1] + 1e-6
    k = t / dur
    f0 = 110 * (1 + rng.random())
    tone = sweep_tone(t, f0, f0 * (2.5 + rng.random()), 1.6, (1.0, 0.4, 0.2, 0.1))
    shimmer = bp(rng.standard_normal(len(t)), 2500, 9000) * k ** 2
    e = np.minimum(1, k * 3) * np.minimum(1, (1 - k) * 12 + 0.05)
    return (0.6 * norm(tone) * k ** 1.2 + 0.35 * norm(shimmer)) * e


def hum(rng, t):
    f = 55 * (1 + rng.integers(0, 4) * 0.25)
    wob = 1 + 0.2 * np.sin(2 * np.pi * (0.5 + rng.random()) * t)
    tone = (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 2.01 * t) + 0.25 * np.sin(2 * np.pi * f * 3.02 * t)) * wob
    air = bp(rng.standard_normal(len(t)), 400, 2500) * 0.25
    e = np.minimum(1, t / 0.2) * np.minimum(1, (t[-1] - t) / 0.2 + 1e-3)
    return (norm(tone) + air) * e


def beam(rng, t):
    f = 70 + rng.random() * 60
    saw = 2 * ((f * t + 0.3 * np.sin(2 * np.pi * 6 * t)) % 1) - 1
    roar = lp(rng.standard_normal(len(t)), 2500)
    e = np.minimum(1, t / 0.05) * np.exp(-t / max(0.5, t[-1] * 0.6))
    return room((0.5 * norm(lp(saw, 1800)) + 0.6 * norm(roar) + transient(rng, t, 1500, 0.02)) * e, rng, 0.5, 2500, 0.3)


def blade(rng, t):
    ring = np.zeros(len(t))
    for _ in range(5):
        fr = rng.uniform(2200, 6500)
        ring += np.sin(2 * np.pi * fr * t + rng.uniform(0, 6)) * np.exp(-t / rng.uniform(0.08, 0.35))
    return 0.8 * norm(whoosh(rng, t, 1.3)) + 0.35 * norm(ring) * np.minimum(1, t / 0.01) + 0.4 * transient(rng, t, 3000, 0.006)


def glass(rng, t):
    g = np.zeros(len(t))
    for _ in range(40):
        fr = rng.uniform(2500, 11000)
        at = rng.uniform(0, min(0.2, t[-1] * 0.3))
        g += np.sin(2 * np.pi * fr * t) * np.exp(-np.maximum(0, t - at) / rng.uniform(0.04, 0.5)) * (t >= at) * rng.uniform(0.2, 1)
    return room(0.6 * norm(g) + 0.5 * norm(hp(rng.standard_normal(len(t)), 3000)) * env_exp(t, 0.1), rng, 0.6, 6000, 0.3)


def chime(rng, t, pattern=None):
    base = 440 * 2 ** (rng.integers(-5, 7) / 12)
    steps = pattern or [0, 4, 7, 12][: max(1, min(4, int((t[-1] + 0.05) / 0.12)))]
    out = np.zeros(len(t))
    for i, st in enumerate(steps):
        at = i * min(0.12, (t[-1] + 1e-3) / (len(steps) + 0.5))
        tt = np.maximum(0, t - at)
        f = base * 2 ** (st / 12)
        note = (np.sin(2 * np.pi * f * tt) + 0.3 * np.sin(2 * np.pi * f * 2 * tt) + 0.15 * np.sin(2 * np.pi * f * 3.01 * tt))
        out += note * np.exp(-tt / 0.25) * (t >= at)
    return out


def click(rng, t):
    out = transient(rng, t, 4000, 0.004) + 0.5 * np.sin(2 * np.pi * rng.uniform(1800, 3000) * t) * env_exp(t, 0.03)
    if t[-1] > 0.15:  # a bounce or two
        for k, at in enumerate((0.09, 0.16)):
            if at < t[-1]:
                tt = np.maximum(0, t - at)
                out += (0.5 / (k + 1)) * transient(rng, tt, 4000, 0.004) * (t >= at)
    return out


def door(rng, t):
    knock = norm(bp(rng.standard_normal(len(t)), 150, 900)) * env_exp(t, 0.09)
    rattle = norm(bp(rng.standard_normal(len(t)), 900, 4000)) * env_exp(t, 0.18) * (1 + 0.5 * np.sin(2 * np.pi * 40 * t))
    return room(transient(rng, t, 900, 0.01) + knock + 0.4 * rattle, rng, 0.35, 2500, 0.3)


def block(rng, t):
    return room(transient(rng, t, 2500, 0.006) + 0.6 * np.sin(2 * np.pi * rng.uniform(900, 1500) * t) * env_exp(t, 0.05)
                + 0.7 * norm(lp(rng.standard_normal(len(t)), 700)) * env_exp(t, 0.06), rng, 0.25, 3000, 0.25)


def domain(rng, t):
    dur = t[-1] + 1e-6
    hit = min(dur * 0.4, 2.0)
    pre = t < hit
    k = np.clip(t / hit, 0, 1)
    riser = bp(rng.standard_normal(len(t)), 400, 6000) * k ** 2.5 * pre
    tone = sweep_tone(t, 70, 280, 1.8, (1.0, 0.4, 0.2)) * k ** 1.6 * pre
    tt = np.maximum(0, t - hit)
    boom = (transient(rng, tt, 1200, 0.02) + norm(lp(rng.standard_normal(len(t)), 700)) * env_exp(tt, 0.25)
            + 1.2 * sweep_tone(tt, 80, 26, 0.3) * env_exp(tt, 1.0)) * (t >= hit)
    drone = (np.sin(2 * np.pi * 55 * tt) + 0.6 * np.sin(2 * np.pi * 82.5 * tt)) * np.exp(-tt / max(0.8, (dur - hit) * 0.6)) * (t >= hit)
    return room(0.4 * norm(riser) + 0.3 * norm(tone) + boom + 0.4 * drone, rng, 1.5, 3000, 0.45)


def stinger(rng, t):
    """A wordless stand-in for a voice line: a short swell into a bright accent."""
    dur = t[-1] + 1e-6
    k = t / dur
    swell = bp(rng.standard_normal(len(t)), 600, 5000) * np.minimum(1, k * 3) * np.exp(-np.maximum(0, k - 0.35) * 4)
    acc = chime(rng, t, [0, 7, 12])
    return 0.5 * norm(swell) + 0.5 * norm(acc)


def music(rng, t, name):
    """An original loop: a chord progression on pads, a bass line, kick and hats; mood from the name."""
    bright = any(w in name for w in ('jackpot', 'idg', 'ryu', 'entrusted', 'clash'))
    bpm = rng.choice([118, 124, 132, 140]) if bright else rng.choice([84, 92, 100])
    beat = 60 / bpm
    root = 220 * 2 ** (rng.integers(-4, 3) / 12)
    prog = [[0, 4, 7], [5, 9, 12], [7, 11, 14], [4, 7, 11]] if bright else [[0, 3, 7], [8, 12, 15], [5, 8, 12], [7, 10, 14]]
    out = np.zeros(len(t))
    bar = beat * 4
    nbars = int(t[-1] / bar) + 1
    for b in range(nbars):
        chord = prog[b % len(prog)]
        s0 = int(SR * b * bar)
        seg = t_axis(bar)
        pad = sum(np.sin(2 * np.pi * root * 2 ** (n / 12) * seg) + 0.3 * np.sin(2 * np.pi * root * 2 ** (n / 12) * 2.003 * seg) for n in chord)
        pad *= np.minimum(1, seg / 0.3) * np.minimum(1, (bar - seg) / 0.3)
        bass = np.sin(2 * np.pi * root / 4 * 2 ** (chord[0] / 12) * seg) * (0.6 + 0.4 * np.sin(2 * np.pi * seg / beat) ** 2)
        piece = 0.25 * pad + 0.35 * bass
        for q in range(4):
            ks = int(SR * q * beat)
            kt = t_axis(min(0.3, beat))
            kick = np.sin(2 * np.pi * (45 + 80 * np.exp(-kt / 0.03)) * kt) * np.exp(-kt / 0.12)
            piece[ks:ks + len(kick)] += 0.6 * kick[: len(piece) - ks]
            for h in (0.5,):
                hs = int(SR * (q + h) * beat)
                ht = t_axis(0.05)
                hat = hp(rng.standard_normal(len(ht)), 7000) * np.exp(-ht / 0.015)
                piece[hs:hs + len(hat)] += 0.15 * hat[: len(piece) - hs]
        if bright:  # an arpeggio on top
            for q in range(8):
                at = int(SR * q * beat / 2)
                nt = t_axis(beat / 2)
                f = root * 2 * 2 ** (chord[q % 3] / 12)
                note = np.sin(2 * np.pi * f * nt) * np.exp(-nt / 0.15)
                piece[at:at + len(note)] += 0.15 * note[: len(piece) - at]
        e = s0 + len(piece)
        out[s0:min(len(out), e)] += piece[: max(0, min(len(out), e) - s0)]
    f = int(SR * 0.5)
    out[-f:] *= np.linspace(1, 0, min(f, len(out)))
    return out


# ---------------------------------------------------------------- choosing a recipe

RULES = [
    ('music', ('music',)),
    ('stinger', ('voice', 'wcs_line', 'speech_', 'kokusen', 'ryu_sweet', 'ryu_jingle')),
    ('domain', ('domain_expand', 'shrine_expand', 'zero_two_open', 'idg_sealed', 'aml_start', 'unlimited_purple_start')),
    ('chime', ('gamble', 'jackpot', 'rhythm', 'riichi', 'clash_beat', 'clash_countdown', 'clash_perfect', 'clash_win', 'clash_miss',
               'clash_start', 'ring', 'no_energy', 'lucky_final', 'jacobs_ladder', 'true_love_ring')),
    ('click', ('ball_',)),
    ('door', ('door', 'shutter')),
    ('glass', ('glass', 'guard_break', 'shatter', 'domain_collapse', 'rush_break', 'purple_collision')),
    ('block', ('block', 'parry', 'guard')),
    ('explosion', ('explo', 'bomb', 'burst', 'boom', 'ripple_bomb', 'collapse', 'red_amplified', 'purple_end', 'finisher', 'splash')),
    ('beam', ('beam', 'tlb_', 'granite_fire', 'ult_fire', 'purple_fire', 'purple_travel', 'red_fire', 'max_red_fire', 'open_fire',
              'open_arrow', 'every_last')),
    ('blade', ('slash', 'cleave', 'dismantle', 'sword', 'severing', 'metal', 'swing', 'aml_')),
    ('slam', ('slam', 'crush', 'ground_impact', 'ragdoll_fall', 'face_grater', 'drag', 'final', 'impact')),
    ('hit_heavy', ('heavy', 'fist', 'kick', 'break', 'launch', 'haymaker', 'black_flash', 'divergent', 'red_max', 'overwhelm')),
    ('hit_light', ('hit', 'punch', 'barrage', 'strike')),
    ('hum', ('hum', 'hold', 'ambient', 'idle', 'breathe', 'infinity_on', 'infinity_off', 'infinity_ripple', 'blue_spawn')),
    ('charge', ('charge', 'windup', 'startup', 'start', 'form', 'compress', 'power', 'absorb', 'ready', 'cast', 'awaken', 'surge',
                'summon', 'fusion', 'boost', 'slowdown', 'hands', 'clap', 'comb', 'hair', 'restyle', 'recovery', 'visual', 'signal')),
    ('whoosh', ('dash', 'slide', 'dodge', 'veilstep', 'teleport', 'leap', 'move', 'weave', 'air', 'wind', 'fly', 'spin', 'rush',
                'throw', 'grab', 'pickup', 'arm', 'vanish', 'appear', 'tick')),
]


def kind_of(name):
    for kind, keys in RULES:
        if any(k in name for k in keys):
            return kind
    return 'whoosh'


def synth(name, dur, rng):
    t = t_axis(dur)
    k = kind_of(name)
    if k == 'music':
        return music(rng, t, name)
    return {'stinger': stinger, 'domain': domain, 'chime': chime, 'click': click, 'door': door, 'glass': glass, 'block': block,
            'explosion': explosion, 'beam': beam, 'blade': blade, 'slam': slam, 'hit_heavy': hit_heavy, 'hit_light': hit_light,
            'hum': hum, 'charge': charge, 'whoosh': whoosh}[k](rng, t)


def jjs_events():
    spec = importlib.util.spec_from_file_location('rs', os.path.join(ROOT, 'tools', 'roblox_sounds.py'))
    rs = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(rs)
    return set(rs.SOUNDS) | set(getattr(rs, 'FALLBACK', {}))


def write_ogg(path, x):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '5', path], check=True)
    os.remove(tmp)


def main():
    jjs = jjs_events()
    sj = json.load(open(os.path.join(ROOT, 'src/main/resources/assets/jjk/sounds.json')))
    os.makedirs(OUT, exist_ok=True)
    only = set(sys.argv[1:])
    kinds = {}
    n = 0
    for ev, d in sj.items():
        if ev not in jjs:
            continue
        for entry in d['sounds']:
            name = (entry if isinstance(entry, str) else entry['name']).split(':')[1]
            if only and name not in only and ev not in only:
                continue
            src = os.path.join(SRC, name + '.ogg')
            if not os.path.exists(src):
                continue
            data, sr = sf.read(src, always_2d=True)
            dur = max(0.15, len(data) / sr)
            orig_rms = float(np.sqrt(np.mean(data.mean(axis=1) ** 2)) + 1e-9)
            seed = int(hashlib.sha1(name.encode()).hexdigest()[:8], 16)
            x = synth(name, dur, np.random.default_rng(seed))
            x = np.nan_to_num(x)
            x = np.tanh(norm(x) * 1.5) / np.tanh(1.5)
            # Match the original's loudness (so the mix keeps its balance), never clipping.
            rms = float(np.sqrt(np.mean(x ** 2)) + 1e-9)
            x = x * min(orig_rms / rms, 0.95 / (np.max(np.abs(x)) + 1e-9))
            f = min(int(SR * 0.015), len(x) // 4)
            if f > 0:
                x[-f:] *= np.linspace(1, 0, f)
            write_ogg(os.path.join(OUT, name + '.ogg'), x)
            kinds.setdefault(kind_of(name), []).append(name)
            n += 1
    print('wrote', n, 'clean sounds:', {k: len(v) for k, v in kinds.items()})


if __name__ == '__main__':
    main()
