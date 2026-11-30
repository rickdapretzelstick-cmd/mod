#!/usr/bin/env python3
"""
Kasumi Miwa's sounds (docs/MIWA_KIT_PROMPT.md), synthesised from scratch (no samples, no Jujutsu Shenanigans audio).
Her sword is thin, bright steel and her sheath lacquered wood, so the palette is metal partials, air and small clicks:

  * miwa_draw            the draw: a scrape up the mouth of the sheath, then a bright "shing" with a long ring;
  * miwa_cut             the cut landing a beat later: a crisp slice with a low thump under it;
  * miwa_sheath          the sword going home: two small metal clicks ("chin") and a short ring;
  * miwa_stance          planting the stance: a low hum, a breath, a tick of steel;
  * miwa_perfect         the Perfect Draw: a held hush, then one enormous crack with a long ring;
  * miwa_parry           a blow caught on the blade: a hard clang;
  * miwa_thrust          one thrust of the flurry: a short, rising swish;
  * miwa_kick            the kick off the blade: a body thud;
  * miwa_scabbard_throw  the scabbard leaving her hand: a spinning whoosh;
  * miwa_scabbard_hit    the scabbard landing: a wooden knock;
  * miwa_step            Iai Step: a soft, quick whoosh;
  * miwa_swing, miwa_hit her M1s: a swish, and a light slicing hit.

    python3 tools/gen_miwa_sounds.py      # writes src/main/resources/assets/jjk/sounds/miwa_*.ogg

Each sound gets a few variants (different seeds) where it repeats in play.
"""
import os
import subprocess
import tempfile
import wave

import numpy as np
from scipy.signal import butter, sosfilt

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'sounds')


def t_axis(sec):
    return np.arange(int(SR * sec)) / SR


def band(x, lo, hi, order=2):
    return sosfilt(butter(order, [lo, hi], btype='band', fs=SR, output='sos'), x)


def lp(x, f, order=2):
    return sosfilt(butter(order, f, btype='low', fs=SR, output='sos'), x)


def hp(x, f, order=2):
    return sosfilt(butter(order, f, btype='high', fs=SR, output='sos'), x)


def norm(x, peak=1.0):
    m = np.max(np.abs(x))
    return x * (peak / m) if m > 0 else x


def place(buf, x, at):
    i = int(SR * at)
    n = min(len(x), len(buf) - i)
    if n > 0:
        buf[i:i + n] += x[:n]


def ring(sec, partials, rng, vibrato=0.0):
    """Struck steel: inharmonic partials, each with its own decay, a little detune shimmer."""
    t = t_axis(sec)
    out = np.zeros(len(t))
    for f, amp, decay in partials:
        f = f * (1 + rng.uniform(-0.01, 0.01))
        wob = 1 + vibrato * np.sin(2 * np.pi * rng.uniform(4, 7) * t)
        ph = 2 * np.pi * np.cumsum(np.full(len(t), f) * wob) / SR
        out += amp * np.sin(ph + rng.uniform(0, 6.28)) * np.exp(-t / decay)
    return out


def swish(sec, lo, hi, rng, rise=True, peak_at=0.4):
    """Air cut by a blade: band noise swelling then dying, its band sliding."""
    t = t_axis(sec)
    n = rng.standard_normal(len(t))
    k = t / sec
    a = band(n, lo, hi)
    b = band(n, lo * 1.8, min(hi * 1.8, SR / 2 - 100))
    mix = a * (1 - k) + b * k if rise else a * k + b * (1 - k)
    env = np.where(k < peak_at, (k / peak_at) ** 2, np.exp(-(k - peak_at) / (1 - peak_at) * 4))
    return mix * env


def click(rng, sec=0.012, f=6000):
    t = t_axis(sec)
    return hp(rng.standard_normal(len(t)), f) * np.exp(-t / 0.0015)


def thump(sec, f0, f1, decay):
    t = t_axis(sec)
    f = f1 + (f0 - f1) * np.exp(-t / (decay * 0.4))
    return np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t / decay)


def room(x, rng, amount=0.25, length=0.4):
    n = int(SR * length)
    t = np.arange(n) / SR
    ir = lp(rng.standard_normal(n), 5000) * np.exp(-t / (length / 4))
    w = np.convolve(x, ir)[: len(x)]
    return x + amount * norm(w, np.max(np.abs(x)))


STEEL = [(2140, 1.0, 0.55), (3390, 0.7, 0.42), (5230, 0.45, 0.3), (7910, 0.25, 0.18), (10400, 0.12, 0.1)]


def draw(rng):
    out = np.zeros(int(SR * 1.0))
    # The scrape up the mouth of the sheath, rising.
    place(out, 0.35 * norm(swish(0.12, 2500, 7000, rng, peak_at=0.8)), 0.0)
    # The shing: the blade clears the sheath and rings.
    place(out, 0.9 * norm(click(rng, f=5000)), 0.11)
    place(out, 0.55 * norm(ring(0.85, STEEL, rng, vibrato=0.002)), 0.11)
    place(out, 0.4 * norm(swish(0.18, 1500, 6000, rng)), 0.11)
    return room(out, rng, 0.2)


def cut(rng):
    out = np.zeros(int(SR * 0.45))
    place(out, 0.8 * norm(click(rng, f=4000)), 0)
    place(out, 0.7 * norm(swish(0.09, 3000, 12000, rng, peak_at=0.15)), 0)
    place(out, 0.8 * norm(thump(0.18, 140, 50, 0.07)), 0.004)
    place(out, 0.18 * norm(ring(0.3, STEEL[1:], rng)), 0.002)
    return room(out, rng, 0.15)


def sheath(rng):
    out = np.zeros(int(SR * 0.35))
    place(out, 0.6 * norm(swish(0.06, 2000, 5000, rng, peak_at=0.7)), 0)
    place(out, 0.9 * norm(click(rng, f=3000)), 0.055)
    place(out, 0.7 * norm(click(rng, f=4500)), 0.085)
    place(out, 0.3 * norm(ring(0.22, [(3810, 1.0, 0.08), (6020, 0.5, 0.05)], rng)), 0.085)
    return out


def stance(rng):
    sec = 1.3
    t = t_axis(sec)
    hum = (np.sin(2 * np.pi * 92 * t) + 0.5 * np.sin(2 * np.pi * 184.6 * t) + 0.25 * np.sin(2 * np.pi * 277 * t))
    hum *= (1 + 0.2 * np.sin(2 * np.pi * 1.3 * t)) * np.minimum(1, t / 0.25) * np.exp(-t / 0.9)
    breath = band(rng.standard_normal(len(t)), 300, 1800) * np.minimum(1, t / 0.4) * np.exp(-t / 0.5)
    out = 0.6 * norm(hum) + 0.25 * norm(breath)
    place(out, 0.35 * norm(click(rng, f=5000)), 0.02)
    place(out, 0.15 * norm(ring(0.4, STEEL[2:], rng)), 0.02)
    return out


def perfect(rng):
    out = np.zeros(int(SR * 1.8))
    # A hush drawn in, then the crack.
    hush = swish(0.25, 400, 3000, rng, peak_at=0.95)
    place(out, 0.25 * norm(hush), 0.0)
    at = 0.25
    place(out, 1.0 * norm(click(rng, sec=0.02, f=2500)), at)
    place(out, 0.9 * norm(swish(0.14, 2000, 14000, rng, peak_at=0.1)), at)
    place(out, 1.0 * norm(thump(0.6, 90, 32, 0.28)), at)
    place(out, 0.5 * norm(lp(rng.standard_normal(int(SR * 0.4)), 700) * np.exp(-t_axis(0.4) / 0.12)), at)
    place(out, 0.5 * norm(ring(1.4, [(f * 0.8, a, d * 2) for f, a, d in STEEL], rng, vibrato=0.003)), at)
    return np.tanh(1.4 * room(out, rng, 0.35, 0.8)) / np.tanh(1.4)


def parry(rng):
    out = np.zeros(int(SR * 0.7))
    place(out, 0.9 * norm(click(rng, sec=0.015, f=2000)), 0)
    place(out, 0.8 * norm(ring(0.65, [(1230, 1.0, 0.35), (1910, 0.8, 0.28), (2740, 0.6, 0.22), (4410, 0.4, 0.14), (6320, 0.2, 0.08)], rng)), 0)
    place(out, 0.3 * norm(thump(0.12, 220, 90, 0.04)), 0)
    return room(out, rng, 0.2)


def thrust(rng):
    out = np.zeros(int(SR * 0.16))
    place(out, norm(swish(0.08, 2500 + rng.uniform(-300, 300), 9000, rng, peak_at=0.55)), 0)
    place(out, 0.4 * norm(click(rng, f=6000)), 0.06)
    return out


def kick(rng):
    out = np.zeros(int(SR * 0.45))
    place(out, 0.6 * norm(click(rng, sec=0.01, f=1500)), 0)
    place(out, 0.9 * norm(lp(rng.standard_normal(int(SR * 0.15)), 900) * np.exp(-t_axis(0.15) / 0.04)), 0)
    place(out, 1.0 * norm(thump(0.3, 110, 40, 0.12)), 0.002)
    return room(out, rng, 0.15)


def scabbard_throw(rng):
    sec = 0.32
    t = t_axis(sec)
    n = band(rng.standard_normal(len(t)), 500, 3500)
    spin = 0.6 + 0.4 * np.sin(2 * np.pi * 14 * t) ** 2
    return n * spin * np.minimum(1, t / 0.05) * np.exp(-t / 0.15)


def scabbard_hit(rng):
    out = np.zeros(int(SR * 0.3))
    t = t_axis(0.2)
    wood = band(rng.standard_normal(len(t)), 600, 1100, order=3) * np.exp(-t / 0.035)
    wood += 0.6 * band(rng.standard_normal(len(t)), 1400, 2200, order=3) * np.exp(-t / 0.02)
    place(out, norm(wood), 0)
    place(out, 0.5 * norm(click(rng, f=3000)), 0)
    place(out, 0.5 * norm(thump(0.12, 160, 80, 0.04)), 0)
    return out


def step(rng):
    return swish(0.16, 600, 3000, rng, peak_at=0.3)


def swing(rng):
    return swish(0.14, 1800 + rng.uniform(-200, 200), 7000, rng, peak_at=0.45)


def hit(rng):
    out = np.zeros(int(SR * 0.3))
    place(out, 0.7 * norm(click(rng, f=4500)), 0)
    place(out, 0.6 * norm(swish(0.06, 3000, 11000, rng, peak_at=0.1)), 0)
    place(out, 0.6 * norm(thump(0.12, 160, 70, 0.04)), 0.002)
    return out


SOUNDS = {'miwa_draw': (draw, 2), 'miwa_cut': (cut, 3), 'miwa_sheath': (sheath, 2), 'miwa_stance': (stance, 1),
          'miwa_perfect': (perfect, 1), 'miwa_parry': (parry, 2), 'miwa_thrust': (thrust, 4), 'miwa_kick': (kick, 2),
          'miwa_scabbard_throw': (scabbard_throw, 2), 'miwa_scabbard_hit': (scabbard_hit, 2), 'miwa_step': (step, 2),
          'miwa_swing': (swing, 3), 'miwa_hit': (hit, 3)}


def write_ogg(path, x):
    x = norm(x, 0.95)
    fade = int(SR * 0.01)
    x[-fade:] *= np.linspace(1, 0, fade)
    with tempfile.NamedTemporaryFile(suffix='.wav', delete=False) as f:
        tmp = f.name
    with wave.open(tmp, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((np.clip(x, -1, 1) * 32767).astype(np.int16).tobytes())
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-i', tmp, '-c:a', 'libvorbis', '-q:a', '6', path], check=True)
    os.remove(tmp)


def main():
    for k, (name, (fn, variants)) in enumerate(SOUNDS.items()):
        for v in range(variants):
            x = fn(np.random.default_rng(7000 + 100 * k + v))
            write_ogg(os.path.join(OUT, name + ('' if v == 0 else '_' + str(v + 1)) + '.ogg'), x)
        print('wrote', name, 'x', variants)


if __name__ == '__main__':
    main()
