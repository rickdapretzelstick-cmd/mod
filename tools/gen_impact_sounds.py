#!/usr/bin/env python3
"""
The impact kit's sounds (docs/RIKA_ANIMS_AND_IMPACT_KIT_PROMPT.md), synthesised so every hit is heavy by construction.
Game-audio practice for weighty impacts is three layers that land on the same instant:

  * a TRANSIENT: a few milliseconds of bright, sharp noise (the crack you hear first);
  * a BODY: a mid thud and filtered noise, 60-200 ms (the weight), with a short room tail on it;
  * a SUB: a low sine sweep, kept dry (the gut punch; a hit without it sounds thin).

The transient sits on the very first sample (any lead-in makes a hit feel late), tails are short (impacts repeat), and
each style tunes the three to its weight. The shockwave adds a burst of air that swells and tears away.

    python3 tools/gen_impact_sounds.py          # writes src/main/resources/assets/jjk/sounds/kit_*.ogg

Each sound gets a few variants (different seeds), so repeats don't sound copied.
"""
import os
import subprocess
import tempfile
import wave

import numpy as np
from scipy.signal import lfilter

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'sounds')


def t_axis(sec):
    return np.arange(int(SR * sec)) / SR


def env(sec, attack, decay):
    t = t_axis(sec)
    a = np.minimum(1, t / max(attack, 1e-4))
    return a * np.exp(-t / decay)


def lowpass(x, cutoff):
    """One-pole low-pass, run twice (12 dB/oct)."""
    a = np.exp(-2 * np.pi * cutoff / SR)
    for _ in range(2):
        x = lfilter([1 - a], [1, -a], x)
    return x


def highpass(x, cutoff):
    return x - lowpass(x, cutoff)


def sweep(sec, f0, f1, decay, rng=None):
    t = t_axis(sec)
    f = f1 + (f0 - f1) * np.exp(-t / (decay * 0.5))
    ph = 2 * np.pi * np.cumsum(f) / SR
    return np.sin(ph) * np.exp(-t / decay)


def room(x, amount, length=0.35, rng=None):
    """A short, dark room: the dry signal convolved with decaying noise."""
    n = int(SR * length)
    ir = rng.standard_normal(n) * np.exp(-np.arange(n) / (SR * length / 5))
    ir = lowpass(ir, 2500)
    ir /= np.max(np.abs(ir)) + 1e-9
    wet = np.convolve(x, ir) * 0.08
    out = np.concatenate([x, np.zeros(len(wet) - len(x))])
    return out + amount * wet


def mix(sec, *layers):
    n = int(SR * sec)
    out = np.zeros(n)
    for l in layers:
        m = min(n, len(l))
        out[:m] += l[:m]
    return out


def finish(x, drive=1.6):
    x = np.tanh(x * drive) / np.tanh(drive)
    x /= np.max(np.abs(x)) + 1e-9
    # Fade the very end to silence; never fade the start (the transient must be on sample 0).
    f = int(SR * 0.02)
    x[-f:] *= np.linspace(1, 0, f)
    return x * 0.95


def transient(rng, sec, cutoff, decay):
    n = rng.standard_normal(int(SR * sec))
    return highpass(n, cutoff) * env(sec, 0.0002, decay)


def body(rng, sec, cutoff, decay, thud_f0, thud_f1, thud_decay, thud_gain):
    n = lowpass(rng.standard_normal(int(SR * sec)), cutoff) * env(sec, 0.001, decay)
    n /= np.max(np.abs(n)) + 1e-9
    return n + thud_gain * sweep(sec, thud_f0, thud_f1, thud_decay)


def sub(sec, f0, f1, decay, gain):
    return gain * sweep(sec, f0, f1, decay)


def air(rng, sec, swell, decay, f_hi, f_lo):
    """A burst of air: noise through a falling band, swelling for {swell} s then tearing away."""
    t = t_axis(sec)
    n = rng.standard_normal(len(t))
    lo = lowpass(n, f_hi)
    hi = lowpass(n, f_lo)
    band = lo - hi
    e = np.minimum(1, t / swell) * np.exp(-np.maximum(0, t - swell) / decay)
    # The band falls in pitch: crossfade from bright to dark.
    dark = lowpass(band, f_lo * 1.5)
    k = np.minimum(1, t / (swell + decay))
    return (band * (1 - k) + dark * k) * e


def hit_light(rng):
    sec = 0.32
    return finish(mix(sec,
                      0.9 * transient(rng, sec, 2500, 0.006),
                      room(0.8 * body(rng, sec, 1800, 0.045, 220, 120, 0.05, 0.6), 0.5, 0.2, rng),
                      sub(sec, 110, 60, 0.07, 0.5)), 1.8)


def hit_heavy(rng):
    sec = 0.7
    return finish(mix(sec,
                      1.0 * transient(rng, sec, 1800, 0.012),
                      room(1.0 * body(rng, sec, 1100, 0.11, 160, 70, 0.12, 0.9), 0.8, 0.35, rng),
                      sub(sec, 85, 38, 0.22, 1.1)), 2.2)


def slam(rng):
    sec = 1.4
    rumble = lowpass(rng.standard_normal(int(SR * sec)), 220) * env(sec, 0.01, 0.45)
    rumble /= np.max(np.abs(rumble)) + 1e-9
    debris = np.zeros(int(SR * sec))
    for _ in range(14):
        at = int(SR * (0.08 + rng.random() * 0.7))
        k = transient(rng, 0.05, 3000, 0.006) * (0.15 + 0.25 * rng.random())
        debris[at:at + len(k)] += k[: len(debris) - at]
    return finish(mix(sec,
                      1.0 * transient(rng, sec, 1500, 0.016),
                      room(1.0 * body(rng, sec, 800, 0.18, 120, 50, 0.2, 1.0), 1.0, 0.5, rng),
                      sub(sec, 70, 30, 0.45, 1.3),
                      0.6 * rumble, debris), 2.4)


def uppercut(rng):
    sec = 0.9
    rise = air(rng, sec, 0.05, 0.25, 6000, 900)
    rise /= np.max(np.abs(rise)) + 1e-9
    return finish(mix(sec,
                      1.0 * transient(rng, sec, 2000, 0.01),
                      room(0.9 * body(rng, sec, 1300, 0.09, 140, 260, 0.1, 0.8), 0.6, 0.3, rng),
                      sub(sec, 80, 45, 0.18, 0.9),
                      0.55 * rise), 2.0)


def crush(rng):
    sec = 0.9
    # The squeeze: a creak building for 150 ms, then the burst.
    pre = int(SR * 0.15)
    creak = lowpass(rng.standard_normal(pre), 900) * np.linspace(0.05, 0.5, pre) * (1 + 0.5 * np.sin(np.arange(pre) * 2 * np.pi * 37 / SR))
    burst = mix(sec - 0.15,
                1.0 * transient(rng, sec - 0.15, 1600, 0.014),
                room(1.0 * body(rng, sec - 0.15, 900, 0.12, 130, 55, 0.13, 1.0), 0.8, 0.35, rng),
                sub(sec - 0.15, 75, 35, 0.25, 1.1))
    return finish(np.concatenate([creak, burst]), 2.2)


def shockwave(rng):
    """Air pushed out of the way: a whoosh that swells fast and tears away, falling in pitch (a passing rush, with a
    slight flutter), over a light knock and a soft low push. Mostly air, very little thud."""
    sec = 1.1
    t = t_axis(sec)
    n = rng.standard_normal(len(t))
    # A band that sweeps down from bright to dark as it passes: crossfaded low-passes of the same noise.
    bright = lowpass(n, 5200) - lowpass(n, 1400)
    mid = lowpass(n, 2200) - lowpass(n, 500)
    dark = lowpass(n, 900) - lowpass(n, 180)
    k1 = np.clip(t / 0.18, 0, 1)
    k2 = np.clip((t - 0.15) / 0.45, 0, 1)
    band = bright * (1 - k1) + mid * k1 * (1 - k2) + dark * k2
    swell = np.minimum(1, t / 0.06) ** 1.5 * np.exp(-np.maximum(0, t - 0.06) / 0.28)
    flutter = 1 + 0.35 * np.sin(2 * np.pi * (28 - 14 * k2) * t)
    whoosh = band * swell * flutter
    whoosh /= np.max(np.abs(whoosh)) + 1e-9
    # A second, smaller rush a beat behind: the next ring.
    echo = np.zeros_like(whoosh)
    lag = int(SR * 0.09)
    echo[lag:] = whoosh[:-lag] * 0.45
    return finish(mix(sec,
                      0.35 * transient(rng, sec, 2500, 0.006),
                      0.35 * body(rng, sec, 700, 0.08, 120, 60, 0.1, 0.8),
                      sub(sec, 60, 35, 0.25, 0.45),
                      1.0 * whoosh, echo), 1.7)


SOUNDS = {'kit_hit_light': (hit_light, 3), 'kit_hit_heavy': (hit_heavy, 3), 'kit_slam': (slam, 2), 'kit_uppercut': (uppercut, 2),
          'kit_crush': (crush, 2), 'kit_shockwave': (shockwave, 2)}


def write_ogg(path, x):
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
    for name, (fn, variants) in SOUNDS.items():
        for v in range(variants):
            x = fn(np.random.default_rng(1000 * (list(SOUNDS).index(name) + 1) + v))
            write_ogg(os.path.join(OUT, name + ('' if v == 0 else '_' + str(v + 1)) + '.ogg'), x)
        print('wrote', name, 'x', variants)


if __name__ == '__main__':
    main()
