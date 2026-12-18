#!/usr/bin/env python3
"""
Kasumi Miwa's sounds (docs/MIWA_POLISH_PROMPT.md), all from CC0 recordings (tools/sfx_library.py): real steel, air and
wood from Still North Media's medieval weapons library (a katana drawn, sheathed, swung and struck), sword swishes,
body and meat impacts, punches, footsteps, cloth, a metal ring and a glass tick from smaller CC0 packs; only mixing,
pitch and a touch of room are done here. No Jujutsu Shenanigans audio. Fetch first: python3 tools/sfx_library.py fetch.

The models (also used on their own where no recording fits):

  * STEEL: 24-40 inharmonic modes of a thin bar, each split into a detuned pair so the ring shimmers, the high modes
    dying first, excited by a short noise strike so the onset is a hit and not a sine starting;
  * FRICTION: the blade leaving the sheath, grains at a rising rate rung through a resonant band and a short metal comb;
  * AIR: band noise through a moving resonant (state-variable) filter, its centre sweeping like a Doppler pass, the swell
    peaking where the blade passes;
  * WEIGHT: impacts as transient + body + dry sub, and a short wet low-mid layer for a blade meeting a body.

    python3 tools/gen_miwa_sounds.py [names...]   # writes (only the named sounds, if any) src/main/resources/assets/jjk/sounds/miwa_*.ogg
    python3 tools/gen_miwa_sounds.py --reel R.wav   # also writes a listening reel of every sound, in order

Each sound gets a few variants (different seeds) where it repeats in play.

Since the Miwa audio rebuild (docs/MIWA_AUDIO_PROMPT.md, docs/MIWA_AUDIO_REPORT.md) this generator only supplies the
events no judged CC0 recording covers: the sheath clicks, the perfect draw, the parry, the scabbard throw, the step, the
yank, and the circle's line and cross ticks. Her other events play the judged recordings of the move each borrows its role
from (tools/build_sounds.py --miwa-reuse). Only files sounds.json still uses are written; the rest are reel-only.
"""
import json
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from scipy.signal import butter, sosfilt, lfilter, resample

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sfx_library as lib  # noqa: E402

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'sounds')


# ---- Building blocks ----------------------------------------------------------------------------------------------

def t_axis(sec):
    return np.arange(int(SR * sec)) / SR


def band(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, min(hi, SR / 2 - 200)], btype='band', fs=SR, output='sos'), x)


def lp(x, f, order=2):
    return sosfilt(butter(order, f, btype='low', fs=SR, output='sos'), x)


def hp(x, f, order=2):
    return sosfilt(butter(order, f, btype='high', fs=SR, output='sos'), x)


def norm(x, peak=1.0):
    m = np.max(np.abs(x))
    return x * (peak / m) if m > 0 else x


def place(buf, x, at, gain=1.0):
    i = int(SR * at)
    n = min(len(x), len(buf) - i)
    if n > 0:
        buf[i:i + n] += gain * x[:n]


def svf_band(x, fc, q):
    """A state-variable band-pass whose centre ``fc`` (an array, Hz) moves sample by sample."""
    y = np.zeros(len(x))
    low = bp = 0.0
    damp = 1.0 / q
    f = 2 * np.sin(np.pi * np.clip(fc, 20, SR / 6) / SR)
    for i in range(len(x)):
        high = x[i] - low - damp * bp
        bp += f[i] * high
        low += f[i] * bp
        y[i] = bp
    return y


BAR = [1.0, 2.756, 5.404, 8.933, 13.34, 18.64, 24.81]


def steel(sec, f0, rng, modes=32, decay=0.6, bright=1.0, shimmer=1.0, strike=1.0):
    """Struck thin steel: bar modes plus a scatter of plate-like inharmonic ones, each a beating pair."""
    t = t_axis(sec)
    ratios = list(BAR) + list(rng.uniform(1.4, 22.0, max(0, modes - len(BAR))))
    out = np.zeros(len(t))
    for r in ratios:
        f = f0 * r * (1 + rng.uniform(-0.006, 0.006))
        if f > SR * 0.45:
            continue
        amp = rng.uniform(0.4, 1.0) / (r ** (0.75 / bright))
        tau = decay / (r ** 0.55) * rng.uniform(0.7, 1.3)
        det = rng.uniform(0.0012, 0.0035) * shimmer
        ph1, ph2 = rng.uniform(0, 6.28, 2)
        pair = np.sin(2 * np.pi * f * t + ph1) + 0.8 * np.sin(2 * np.pi * f * (1 + det) * t + ph2)
        out += amp * pair * np.exp(-t / tau)
    out *= np.minimum(1, t / 0.0006)
    # The strike that excites it: a few milliseconds of bright noise.
    s = hp(rng.standard_normal(int(SR * 0.006)), 3500) * np.exp(-t_axis(0.006) / 0.0012)
    out[:len(s)] += strike * 1.2 * norm(s) * np.max(np.abs(out[:2000]) + 1e-9)
    return out


def scrape(sec, rate0, rate1, rng, lo=2200, hi=7500, comb_hz=1900):
    """Metal sliding on metal: grains whose rate rises, rung through a band and a short comb (a tube of steel)."""
    n = int(SR * sec)
    x = np.zeros(n)
    t = 0.0
    while t < sec:
        k = t / sec
        rate = rate0 + (rate1 - rate0) * k
        i = int(t * SR)
        g = rng.uniform(0.4, 1.0) * (0.3 + 0.7 * k)
        x[i:i + 3] += g * rng.standard_normal(min(3, n - i))
        t += 1.0 / rate * rng.uniform(0.6, 1.4)
    x = band(x + 0.15 * rng.standard_normal(n) * np.linspace(0.3, 1, n), lo, hi, 2)
    d = int(SR / comb_hz)
    a = np.zeros(d + 1)
    a[0], a[d] = 1, -0.55
    x = lfilter([1], a, x)
    env = np.minimum(1, t_axis(sec) / 0.01) * np.linspace(0.6, 1.0, n)
    return x * env


def swish(sec, f0, f1, rng, q=2.5, peak=0.55, width=1.0):
    """A blade through air: band noise through a moving filter (a Doppler-like sweep) swelling to the pass."""
    t = t_axis(sec)
    k = t / sec
    fc = f0 * (f1 / f0) ** k
    noise = rng.standard_normal(len(t))
    y = svf_band(noise, fc, q)
    y += 0.35 * width * svf_band(noise, fc * 1.9, q * 0.8)
    env = np.where(k < peak, (k / peak) ** 2.2, np.exp(-((k - peak) / max(1e-3, 1 - peak)) * 3.5))
    return y * env


def thump(sec, f0, f1, tau):
    t = t_axis(sec)
    f = f1 + (f0 - f1) * np.exp(-t / (tau * 0.35))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / tau)


def crack(rng, sec=0.02, lo=1800):
    t = t_axis(sec)
    return hp(rng.standard_normal(len(t)), lo) * np.exp(-t / (sec / 6))


def flesh(rng, sec=0.12):
    t = t_axis(sec)
    return band(rng.standard_normal(len(t)), 250, 1100, 2) * np.exp(-t / 0.028)


def room(x, rng, amount=0.2, length=0.35, dark=6000):
    n = int(SR * length)
    t = np.arange(n) / SR
    ir = lp(rng.standard_normal(n), dark) * np.exp(-t / (length / 5))
    ir[:int(SR * 0.003)] = 0
    w = np.convolve(x, ir)[: len(x)]
    return x + amount * norm(w, np.max(np.abs(x)))


def pad(x, sec):
    out = np.zeros(int(SR * sec))
    out[:min(len(x), len(out))] = x[:len(out)]
    return out


# ---- The sounds ---------------------------------------------------------------------------------------------------

def draw(rng):
    out = np.zeros(int(SR * 1.3))
    place(out, norm(scrape(0.11, 900, 2600, rng)), 0.0, 0.45)
    place(out, norm(swish(0.16, 1800, 6500, rng, q=3, peak=0.3)), 0.09, 0.5)
    place(out, norm(steel(1.15, rng.uniform(1650, 1850), rng, modes=34, decay=0.75, shimmer=1.2)), 0.105, 0.75)
    place(out, norm(crack(rng, 0.008, 4000)), 0.105, 0.5)
    return room(out, rng, 0.22, 0.5)


def cut(rng):
    out = np.zeros(int(SR * 0.6))
    place(out, norm(crack(rng, 0.012, 2500)), 0.0, 0.9)
    place(out, norm(swish(0.11, 7000, 2500, rng, q=2, peak=0.12, width=1.4)), 0.0, 0.75)
    place(out, norm(flesh(rng)), 0.002, 0.55)
    place(out, norm(thump(0.2, 150, 48, 0.06)), 0.003, 0.7)
    place(out, norm(steel(0.4, rng.uniform(2400, 2800), rng, modes=20, decay=0.25)), 0.0, 0.18)
    return room(out, rng, 0.14, 0.3)


def sheath(rng):
    out = np.zeros(int(SR * 0.55))
    place(out, norm(scrape(0.18, 2600, 700, rng, lo=1800, hi=6000, comb_hz=1500)), 0.0, 0.4)
    # The tsuba meets the koiguchi: a dry click with a short, small metallic tail.
    place(out, norm(crack(rng, 0.006, 2500)), 0.19, 1.0)
    place(out, norm(steel(0.25, rng.uniform(3600, 4000), rng, modes=14, decay=0.06, strike=0.5)), 0.19, 0.45)
    place(out, norm(thump(0.05, 420, 220, 0.012)), 0.19, 0.35)
    return out


def stance(rng):
    out = np.zeros(int(SR * 0.9))
    t = t_axis(0.5)
    cloth = band(rng.standard_normal(len(t)), 500, 3500) * np.minimum(1, t / 0.06) * np.exp(-t / 0.16)
    place(out, norm(cloth), 0.0, 0.5)
    breath = band(rng.standard_normal(int(SR * 0.6)), 350, 1600) * np.sin(np.pi * t_axis(0.6) / 0.6) ** 2
    place(out, norm(breath), 0.05, 0.25)
    # The thumb easing the guard off the mouth: a soft tick and a whisper of ring.
    place(out, norm(crack(rng, 0.005, 3000)), 0.32, 0.55)
    place(out, norm(steel(0.4, rng.uniform(2900, 3200), rng, modes=16, decay=0.12, strike=0.3)), 0.32, 0.25)
    return out


def perfect(rng):
    out = np.zeros(int(SR * 2.2))
    hush = swish(0.32, 500, 2600, rng, q=1.5, peak=0.97)
    place(out, norm(hush), 0.0, 0.3)
    at = 0.36   # a near-silent beat, then the crack
    place(out, norm(crack(rng, 0.025, 1500)), at, 1.0)
    place(out, norm(swish(0.16, 9000, 2200, rng, q=1.8, peak=0.08, width=1.6)), at, 0.9)
    place(out, norm(thump(0.8, 95, 30, 0.32)), at, 1.0)
    place(out, norm(flesh(rng, 0.2)), at, 0.6)
    place(out, norm(steel(1.8, rng.uniform(1250, 1400), rng, modes=40, decay=1.1, shimmer=1.6)), at, 0.6)
    y = room(out, rng, 0.35, 0.9, 5000)
    return np.tanh(1.5 * norm(y)) / np.tanh(1.5)


def parry(rng):
    out = np.zeros(int(SR * 0.9))
    place(out, norm(crack(rng, 0.015, 1500)), 0.0, 0.9)
    place(out, norm(steel(0.85, rng.uniform(1050, 1250), rng, modes=36, decay=0.55, shimmer=1.8)), 0.0, 0.85)
    place(out, norm(steel(0.6, rng.uniform(1700, 1900), rng, modes=24, decay=0.4)), 0.004, 0.5)
    place(out, norm(scrape(0.12, 2500, 1200, rng, lo=1500, hi=5000)), 0.01, 0.35)
    place(out, norm(thump(0.12, 240, 90, 0.035)), 0.0, 0.4)
    return room(out, rng, 0.2, 0.4)


def thrust(rng):
    out = np.zeros(int(SR * 0.2))
    place(out, norm(swish(0.085, 2600, 9000, rng, q=4, peak=0.7)), 0.0, 1.0)
    place(out, norm(crack(rng, 0.004, 5000)), 0.07, 0.35)
    return out


def kick(rng):
    out = np.zeros(int(SR * 0.5))
    place(out, norm(crack(rng, 0.01, 1200)), 0.0, 0.6)
    place(out, norm(lp(rng.standard_normal(int(SR * 0.16)), 900) * np.exp(-t_axis(0.16) / 0.035)), 0.0, 0.85)
    place(out, norm(thump(0.32, 115, 38, 0.11)), 0.002, 1.0)
    place(out, norm(swish(0.1, 900, 2500, rng, q=1.5, peak=0.5)), 0.0, 0.25)
    return room(out, rng, 0.12, 0.3)


def scabbard_throw(rng):
    sec = 0.42
    t = t_axis(sec)
    spin = 0.35 + 0.65 * np.abs(np.sin(2 * np.pi * rng.uniform(11, 14) * t)) ** 1.5
    y = swish(sec, 700, 1700, rng, q=2.2, peak=0.25) * spin
    return y * np.exp(-np.maximum(0, t - 0.25) / 0.08)


def scabbard_hit(rng):
    out = np.zeros(int(SR * 0.3))
    t = t_axis(0.2)
    wood = band(rng.standard_normal(len(t)), 650, 1050, 3) * np.exp(-t / 0.03)
    wood += 0.6 * band(rng.standard_normal(len(t)), 1500, 2300, 3) * np.exp(-t / 0.018)
    # The lacquered body's own hollow tone.
    wood += 0.5 * np.sin(2 * np.pi * rng.uniform(420, 470) * t) * np.exp(-t / 0.04)
    place(out, norm(wood), 0.0, 1.0)
    place(out, norm(crack(rng, 0.005, 2500)), 0.0, 0.5)
    place(out, norm(thump(0.12, 170, 80, 0.035)), 0.0, 0.5)
    return out


def step(rng):
    out = np.zeros(int(SR * 0.3))
    place(out, norm(swish(0.18, 500, 1800, rng, q=1.4, peak=0.35)), 0.0, 0.8)
    t = t_axis(0.12)
    place(out, norm(band(rng.standard_normal(len(t)), 300, 2500) * np.exp(-t / 0.03)), 0.0, 0.4)
    return out


def swing(rng):
    return pad(swish(0.15, rng.uniform(1500, 2100), rng.uniform(5500, 7500), rng, q=2.8, peak=0.5), 0.2)


def hit(rng):
    out = np.zeros(int(SR * 0.35))
    place(out, norm(crack(rng, 0.008, 3000)), 0.0, 0.8)
    place(out, norm(swish(0.07, 7000, 3000, rng, q=2, peak=0.12)), 0.0, 0.6)
    place(out, norm(flesh(rng, 0.09)), 0.002, 0.5)
    place(out, norm(thump(0.12, 160, 70, 0.035)), 0.002, 0.5)
    return out


def line(rng):
    """The cut line hanging in the air: a thin, high, fading whine."""
    t = t_axis(0.35)
    f = rng.uniform(5200, 5800)
    y = (np.sin(2 * np.pi * f * t) + 0.5 * np.sin(2 * np.pi * f * 1.003 * t)) * np.minimum(1, t / 0.02) * np.exp(-t / 0.12)
    y += 0.3 * norm(band(rng.standard_normal(len(t)), 6000, 12000)) * np.exp(-t / 0.05)
    return y


def cross(rng):
    """Someone crossing her circle: a sharp tick with a quick bright ring."""
    out = np.zeros(int(SR * 0.3))
    place(out, norm(crack(rng, 0.004, 4000)), 0.0, 0.8)
    place(out, norm(steel(0.25, rng.uniform(3300, 3700), rng, modes=14, decay=0.08, strike=0.4)), 0.0, 0.45)
    return out


def bite(rng):
    """The blade meeting resistance: a dense, dull chock as it sinks in and binds, the steel shuddering under load."""
    out = np.zeros(int(SR * 0.3))
    place(out, norm(thump(0.16, 120, 55, 0.05)), 0.0, 0.9)
    place(out, norm(flesh(rng, 0.14)), 0.0, 0.7)
    place(out, norm(crack(rng, 0.01, 1400)), 0.0, 0.45)
    # Held steel: low modes, damped, with a fast tremor (the blade fighting the cut).
    t = t_axis(0.22)
    shudder = norm(steel(0.22, rng.uniform(900, 1100), rng, modes=16, decay=0.08, bright=0.5, strike=0.6))
    place(out, shudder * (0.6 + 0.4 * np.sin(2 * np.pi * 38 * t)), 0.004, 0.35)
    return lp(out, 5000)


def through(rng):
    """Driving through: a tearing rip that opens into a fast, bright swish as the blade comes free."""
    out = np.zeros(int(SR * 0.4))
    place(out, norm(flesh(rng, 0.1)), 0.0, 0.6)
    place(out, norm(scrape(0.07, 3200, 6200, rng, lo=2500, hi=8000, comb_hz=2100)), 0.0, 0.3)
    place(out, norm(swish(0.16, rng.uniform(2500, 3200), rng.uniform(7500, 9000), rng, q=2.2, peak=0.35, width=1.3)), 0.012, 0.9)
    place(out, norm(crack(rng, 0.006, 3500)), 0.0, 0.4)
    return room(out, rng, 0.12, 0.3)


def yank(rng):
    """The blade ripped back out of a body: a wet tearing drag, steel scraping free, and a bright ring as it clears."""
    out = np.zeros(int(SR * 0.6))
    place(out, norm(flesh(rng, 0.16)), 0.0, 0.75)
    place(out, norm(scrape(0.14, 1400, 4200, rng, lo=1500, hi=6500, comb_hz=1700)), 0.0, 0.5)
    place(out, norm(thump(0.12, 110, 60, 0.04)), 0.0, 0.5)
    place(out, norm(swish(0.18, rng.uniform(2200, 2800), rng.uniform(6500, 8000), rng, q=2.4, peak=0.3, width=1.3)), 0.1, 0.8)
    place(out, norm(steel(0.45, rng.uniform(2600, 3000), rng, modes=22, decay=0.22, strike=0.5)), 0.12, 0.3)
    return room(out, rng, 0.16, 0.35)


# ---- From the recordings ------------------------------------------------------------------------------------------

# Which sound and variant is being made (set by main): variants of one sound take different takes of a recording.
_MAKING = ['', 0]


def rec(name, rng, min_len=0.1, max_len=9.0, pitch=1.0, trim=False):
    """One take of a recording, of a usable length, pitched by resampling. Each variant of a sound gets a different take
    (stepping through the pool from a start fixed per sound); ``trim`` cuts any quiet lead-in so it starts on its
    attack (for sounds that must land on their frame)."""
    pool = [a for a in lib.takes(name) if min_len * SR <= len(a) <= max_len * SR]
    import zlib
    start = zlib.crc32((_MAKING[0] + '|' + name).encode()) % len(pool)
    x = pool[(start + _MAKING[1]) % len(pool)]
    if trim:
        env = np.abs(x)
        i = int(np.argmax(env > 0.1 * env.max()))
        x = x[max(0, i - int(SR * 0.003)):]
    if abs(pitch - 1) > 1e-3:
        x = resample(x, max(16, int(len(x) / pitch)))
    return norm(x)


def pick(pool, rng, pitch=1.0, max_len=None):
    """One recording from an extra-pack pool (a glob, tools/sfx_library.extra), a different one per variant, pitched."""
    files = lib.extra(pool)
    import zlib
    start = zlib.crc32((_MAKING[0] + '|' + pool).encode()) % len(files)
    x = lib.load_any(files[(start + _MAKING[1]) % len(files)])
    if max_len:
        x = x[:int(SR * max_len)]
    if abs(pitch - 1) > 1e-3:
        x = resample(x, max(16, int(len(x) / pitch)))
    return norm(x)


SWISH = 'swishes/**/swish-*.wav'
SWING = 'rpg_sound_pack/**/battle/swing*.wav'
MEAT = 'qubodup_impact/**/qubodupImpactMeat0*.flac'
PUNCH = 'qubodup_punch/**/qubodupPunch0*.flac'
HITS = 'ljudbank_hits/**/hit*.flac'
STEP = 'kenney_rpg/**/OGG/footstep0*.ogg'
CLOTH = 'kenney_rpg/**/OGG/cloth*.ogg'
TICK = 'kenney_interface/**/Audio/glass_00*.ogg'
RING = 'rpg_sound_pack/**/inventory/metal-ringing.wav'


def body_hit(rng, out, at, gain=1.0, heavy=False):
    """A blade meeting a body, from recordings: a wet meat impact over a dull body hit (a punch, for weight)."""
    place(out, pick(MEAT, rng, rng.uniform(0.9, 1.1)), at, 0.7 * gain)
    place(out, pick(HITS, rng, rng.uniform(0.85, 1.0)), at + 0.002, (0.55 if heavy else 0.4) * gain)
    if heavy:
        place(out, pick(PUNCH, rng, 0.8), at + 0.004, 0.5 * gain)


def r_swing(rng):
    """The swing: a recorded sword swish, with a breath of real katana air under it."""
    out = np.zeros(int(SR * 0.45))
    place(out, pick(SWISH, rng, rng.uniform(0.95, 1.08)), 0.0, 1.0)
    place(out, rec('Katana Swing', rng, 0.14, 0.45, 1.1, trim=True), 0.0, 0.3)
    return out


def r_draw(rng):
    out = np.zeros(int(SR * 1.2))
    place(out, rec('Katana Draw Fast', rng, 0.3), 0.0, 1.0)
    return room(out, rng, 0.16, 0.45)


def r_sheath(rng):
    out = np.zeros(int(SR * 0.9))
    place(out, rec('Katana Sheath Fast', rng, 0.3), 0.0, 1.0)
    return out


def r_stance(rng):
    """The thumb easing the guard off the mouth of the scabbard: just the recorded koiguchi click, clean (no cloth: its
    rustle read as static)."""
    out = np.zeros(int(SR * 0.6))
    place(out, rec('Katana Draw Slow', rng, 0.15, 0.4, trim=True), 0.0, 1.0)
    return lp(out, 9000)


def r_perfect(rng):
    out = np.zeros(int(SR * 2.2))
    # The hush before it: a swish slowed right down.
    place(out, pick(SWISH, rng, 0.35), 0.0, 0.3)
    at = 0.36
    place(out, rec('Katana Draw Fast', rng, 0.3), at - 0.03, 0.9)
    place(out, pick(SWISH, rng, 0.8), at, 0.7)
    body_hit(rng, out, at, 1.0, heavy=True)
    # (Clean: no saturation, a modest room.)
    return room(out, rng, 0.22, 0.7, 6000)


def r_parry(rng):
    out = np.zeros(int(SR * 1.0))
    src = 'Norse Sword Katana Blade on Blade' if rng.random() < 0.5 else 'Sabre Katana Blade on Blade'
    place(out, rec(src, rng, 0.2, trim=True), 0.0, 1.0)
    return room(out, rng, 0.18, 0.4)


def r_cut(rng):
    out = np.zeros(int(SR * 0.7))
    place(out, pick(SWISH, rng, 0.9), 0.0, 0.8)
    body_hit(rng, out, 0.03, 1.0, heavy=True)
    return room(out, rng, 0.14, 0.3)


def r_hit(rng):
    out = np.zeros(int(SR * 0.5))
    place(out, pick(SWISH, rng, 1.05), 0.0, 0.6)
    body_hit(rng, out, 0.02, 0.9)
    return out


def r_thrust(rng):
    return pad(rec('Seax Swing', rng, 0.12, 0.35, rng.uniform(1.15, 1.3), trim=True), 0.35)


def r_kick(rng):
    out = np.zeros(int(SR * 0.5))
    place(out, pick(PUNCH, rng, rng.uniform(0.75, 0.85)), 0.0, 1.0)
    place(out, pick(HITS, rng, 0.8), 0.003, 0.6)
    place(out, pick(CLOTH, rng, 1.2, 0.2), 0.0, 0.3)
    return room(out, rng, 0.12, 0.3)


def r_scabbard_throw(rng):
    x = rec('Sabre Swing', rng, 0.18, 0.4, 0.65)
    t = np.arange(len(x)) / SR
    spin = 0.4 + 0.6 * np.abs(np.sin(2 * np.pi * rng.uniform(11, 14) * t)) ** 1.5
    return pad(x * spin, 0.6)


def r_scabbard_hit(rng):
    out = np.zeros(int(SR * 0.5))
    place(out, rec('Spear Spear Haft on Haft', rng, 0.2, trim=True), 0.0, 1.0)
    place(out, pick(HITS, rng, 1.0), 0.0, 0.35)
    return out


def r_step(rng):
    out = np.zeros(int(SR * 0.35))
    place(out, pick(STEP, rng, rng.uniform(0.95, 1.05)), 0.0, 1.0)
    place(out, pick(CLOTH, rng, 1.3, 0.25), 0.0, 0.45)
    return out


def r_line(rng):
    """The cut line hanging in the air: a soft, short, high ring (a recorded metal ring, pitched up and faded quickly)."""
    x = pick(RING, rng, 1.6, 0.5)
    x = x * np.exp(-np.arange(len(x)) / (SR * 0.09))
    return pad(lp(x, 9000), 0.4)


def r_cross(rng):
    """Someone crossing her circle: a crisp metal tick (a recorded koiguchi click, pitched up, the top end rolled off)."""
    x = rec('Katana Draw Slow', rng, 0.15, 0.4, rng.uniform(1.35, 1.5), trim=True)[:int(SR * 0.18)]
    x = x * np.exp(-np.arange(len(x)) / (SR * 0.05))
    return pad(lp(x, 8000), 0.3)


def r_bite(rng):
    out = np.zeros(int(SR * 0.45))
    body_hit(rng, out, 0.0, 1.0, heavy=True)
    # The blade binding under load: a recorded strike on the katana, darkened and slowed.
    place(out, norm(lp(rec('Mace Katana Blade', rng, 0.2, 0.5, 0.8, trim=True), 3500)), 0.004, 0.4)
    return lp(out, 6000)


def r_through(rng):
    out = np.zeros(int(SR * 0.55))
    place(out, pick(MEAT, rng, 1.15), 0.0, 0.5)
    place(out, pick(SWISH, rng, 1.0), 0.0, 0.9)
    return room(out, rng, 0.12, 0.3)


def r_yank(rng):
    out = np.zeros(int(SR * 0.9))
    body_hit(rng, out, 0.0, 0.9)
    # Steel dragged back out: a recorded draw, a little low, then the swing it carries on into.
    place(out, rec('Katana Draw Fast', rng, 0.3, 0.8, 0.9), 0.0, 0.85)
    place(out, pick(SWISH, rng, 0.85), 0.12, 0.6)
    return room(out, rng, 0.16, 0.35)


def r_m1_draw(rng):
    """An M1's draw: the quick rasp of the blade leaving the scabbard (the front of a recorded fast draw)."""
    x = rec('Katana Draw Fast', rng, 0.3, 0.8, rng.uniform(1.05, 1.12), trim=True)[:int(SR * 0.32)]
    x = x * np.minimum(1, np.linspace(6, 0, len(x)))
    return pad(x, 0.34)


def r_m1_sheath(rng):
    """An M1's noto: the blade slid home quick, the guard clicking against the mouth (a recorded fast sheath, hurried)."""
    return pad(rec('Katana Sheath Fast', rng, 0.3, 0.8, rng.uniform(1.12, 1.2), trim=True), 0.6)


# (name: (maker, variants)). Kept in this order: each sound's seeds follow from its position.
SOUNDS = {'miwa_draw': (r_draw, 2), 'miwa_cut': (r_cut, 3), 'miwa_sheath': (r_sheath, 2), 'miwa_stance': (r_stance, 1),
          'miwa_perfect': (r_perfect, 1), 'miwa_parry': (r_parry, 2), 'miwa_thrust': (r_thrust, 4), 'miwa_kick': (r_kick, 2),
          'miwa_scabbard_throw': (r_scabbard_throw, 2), 'miwa_scabbard_hit': (r_scabbard_hit, 2), 'miwa_step': (r_step, 2),
          'miwa_swing': (r_swing, 3), 'miwa_hit': (r_hit, 3), 'miwa_line': (r_line, 1), 'miwa_cross': (r_cross, 2),
          'miwa_bite': (r_bite, 3), 'miwa_through': (r_through, 3),
          'miwa_yank': (r_yank, 2), 'miwa_m1_draw': (r_m1_draw, 3), 'miwa_m1_sheath': (r_m1_sheath, 3)}


def finish(x):
    x = norm(x, 0.95)
    fade = int(SR * 0.012)
    x[-fade:] *= np.linspace(1, 0, fade)
    return x


def write_wav(path, x):
    with wave.open(path, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype(np.int16).tobytes())


def write_ogg(path, x):
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    write_wav(tmp, x)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '6', path], check=True)
    os.remove(tmp)


def main():
    reel = sys.argv[sys.argv.index('--reel') + 1] if '--reel' in sys.argv else None
    only = set(a for a in sys.argv[1:] if not a.startswith('-') and a != reel)
    if not lib.available():
        sys.exit('The recorded library is missing: run  python3 tools/sfx_library.py fetch  first.')
    parts = []
    used = set()
    for v in json.load(open(os.path.join(OUT, '..', 'sounds.json'))).values():
        for item in v['sounds']:
            n = item if isinstance(item, str) else item['name']
            if n.startswith('jjk:'):
                used.add(n[4:])
    for k, (name, (fn, variants)) in enumerate(SOUNDS.items()):
        if only and name not in only:
            continue
        for v in range(variants):
            _MAKING[0], _MAKING[1] = name, v
            x = finish(fn(np.random.default_rng(9100 + 100 * k + v)))
            file = name + ('' if v == 0 else '_' + str(v + 1))
            if file in used:
                write_ogg(os.path.join(OUT, file + '.ogg'), x)
            if v == 0:
                parts.append((name, x))
        print('wrote', name, 'x', variants)
    if reel:
        gap = np.zeros(int(SR * 0.6))
        write_wav(reel, np.concatenate([np.concatenate([x, gap]) for _, x in parts]))
        print('reel:', ', '.join(n for n, _ in parts))


if __name__ == '__main__':
    main()
