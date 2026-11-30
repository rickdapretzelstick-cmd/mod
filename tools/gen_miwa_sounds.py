#!/usr/bin/env python3
"""
Kasumi Miwa's sounds (docs/MIWA_POLISH_PROMPT.md), synthesised from physical models (no samples, no Jujutsu Shenanigans
audio). Her sword is thin, bright steel and her sheath lacquered wood:

  * STEEL: 24-40 inharmonic modes of a thin bar, each split into a detuned pair so the ring shimmers, the high modes
    dying first, excited by a short noise strike so the onset is a hit and not a sine starting;
  * FRICTION: the blade leaving the sheath, grains at a rising rate rung through a resonant band and a short metal comb;
  * AIR: band noise through a moving resonant (state-variable) filter, its centre sweeping like a Doppler pass, the swell
    peaking where the blade passes;
  * WEIGHT: impacts as transient + body + dry sub, and a short wet low-mid layer for a blade meeting a body.

    python3 tools/gen_miwa_sounds.py            # writes src/main/resources/assets/jjk/sounds/miwa_*.ogg
    python3 tools/gen_miwa_sounds.py --reel R.wav   # also writes a listening reel of every sound, in order

Each sound gets a few variants (different seeds) where it repeats in play.
"""
import os
import subprocess
import sys
import tempfile
import wave

import numpy as np
from scipy.signal import butter, sosfilt, lfilter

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


SOUNDS = {'miwa_draw': (draw, 2), 'miwa_cut': (cut, 3), 'miwa_sheath': (sheath, 2), 'miwa_stance': (stance, 1),
          'miwa_perfect': (perfect, 1), 'miwa_parry': (parry, 2), 'miwa_thrust': (thrust, 4), 'miwa_kick': (kick, 2),
          'miwa_scabbard_throw': (scabbard_throw, 2), 'miwa_scabbard_hit': (scabbard_hit, 2), 'miwa_step': (step, 2),
          'miwa_swing': (swing, 3), 'miwa_hit': (hit, 3), 'miwa_line': (line, 1), 'miwa_cross': (cross, 2),
          'miwa_bite': (bite, 3), 'miwa_through': (through, 3),
          'miwa_yank': (yank, 2)}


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
    parts = []
    for k, (name, (fn, variants)) in enumerate(SOUNDS.items()):
        for v in range(variants):
            x = finish(fn(np.random.default_rng(9100 + 100 * k + v)))
            write_ogg(os.path.join(OUT, name + ('' if v == 0 else '_' + str(v + 1)) + '.ogg'), x)
            if v == 0:
                parts.append((name, x))
        print('wrote', name, 'x', variants)
    if reel:
        gap = np.zeros(int(SR * 0.6))
        write_wav(reel, np.concatenate([np.concatenate([x, gap]) for _, x in parts]))
        print('reel:', ', '.join(n for n, _ in parts))


if __name__ == '__main__':
    main()
