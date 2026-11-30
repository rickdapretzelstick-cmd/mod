#!/usr/bin/env python3
"""
An original Domain Expansion opening sound, synthesised from scratch (no samples), stereo:

  1. the hand sign: a sharp snap with a short metallic ring;
  2. the tension (~2 s): a reversed-air riser swelling, a rising tone with harmonics, a dark detuned choir-like pad and
     a sub rumble all building toward the opening;
  3. the opening: a huge boom (transient crack, body, a long sub drop) with space shattering like glass (a burst of
     inharmonic high partials) and a soft reverse swell landing exactly on it;
  4. the domain settling: a low drone (root and fifth, slowly beating), bell-like partials ringing out in a long dark
     room, and a wind swirling from left to right.

    python3 tools/gen_domain_sounds.py [out.wav]     # default: build/domain_open_preview.wav (not wired into the mod)
"""
import os
import sys

import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

SR = 48000
DUR = 5.6
HIT = 2.25  # the opening lands here (s)


def t_axis(sec):
    return np.arange(int(SR * sec)) / SR


def band(x, lo, hi, order=4):
    sos = butter(order, [lo, hi], btype='band', fs=SR, output='sos')
    return sosfilt(sos, x)


def lp(x, f, order=4):
    return sosfilt(butter(order, f, btype='low', fs=SR, output='sos'), x)


def hp(x, f, order=4):
    return sosfilt(butter(order, f, btype='high', fs=SR, output='sos'), x)


def norm(x):
    return x / (np.max(np.abs(x)) + 1e-9)


def place(buf, x, at):
    i = int(SR * at)
    n = min(len(x), len(buf) - i)
    if n > 0:
        buf[i:i + n] += x[:n]


def room_ir(rng, sec, dark, decay):
    n = int(SR * sec)
    t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t / decay)
    ir = lp(ir, dark)
    ir[:int(SR * 0.004)] *= np.linspace(0, 1, int(SR * 0.004))
    return norm(ir)


def reverb(x, ir, wet):
    w = fftconvolve(x, ir)[: len(x)]
    return x + wet * norm(w) * np.max(np.abs(x))


def main():
    rng = np.random.default_rng(23)
    n = int(SR * DUR)
    L = np.zeros(n)
    R = np.zeros(n)

    def both(x, at, pan=0.0):
        """Place a mono layer, panned (-1 left .. 1 right, equal power)."""
        a = (pan + 1) * np.pi / 4
        place(L, x * np.cos(a), at)
        place(R, x * np.sin(a), at)

    # 1. The hand sign: a snap and a short metallic ring.
    snap_t = t_axis(0.25)
    snap = hp(rng.standard_normal(len(snap_t)), 1500) * np.exp(-snap_t / 0.012)
    snap += 0.6 * band(rng.standard_normal(len(snap_t)), 900, 2600) * np.exp(-snap_t / 0.03)
    ring = sum(np.sin(2 * np.pi * f * snap_t) * np.exp(-snap_t / d) for f, d in ((1840, 0.09), (2763, 0.06), (4120, 0.04)))
    both(norm(snap) * 0.7 + 0.12 * ring, 0.05)

    # 2. The tension, building to the opening.
    rise_len = HIT - 0.15
    rt = t_axis(rise_len)
    k = rt / rise_len
    # A reversed rush of air: noise through a band that opens upward, swelling.
    air = rng.standard_normal(len(rt))
    rush = band(air, 300, 2500) * (1 - k) + band(air, 1200, 9000) * k
    rush *= k ** 2.4
    both(0.35 * norm(rush), 0.15, -0.2)
    both(0.35 * norm(band(rng.standard_normal(len(rt)), 300, 9000) * k ** 2.4), 0.15, 0.2)
    # A rising tone with harmonics (accelerating), and a dark detuned pad underneath.
    f = 70 * (1 + 3.4 * k ** 1.8)
    ph = 2 * np.pi * np.cumsum(f) / SR
    tone = (np.sin(ph) + 0.45 * np.sin(2 * ph + 0.3) + 0.25 * np.sin(3 * ph) + 0.12 * np.sin(5 * ph)) * k ** 1.6
    both(0.28 * norm(tone), 0.15)
    pad = np.zeros(len(rt))
    for base in (55.0, 82.4, 110.0, 130.8):  # A minor-ish, low and dark
        for det in (-0.35, 0.0, 0.4):
            pp = 2 * np.pi * np.cumsum(np.full(len(rt), base * (1 + det / 100))) / SR
            saw = 2 * ((pp / (2 * np.pi)) % 1) - 1
            pad += saw
    pad = lp(pad, 600 + 2400 * k[-1]) * np.minimum(1, k * 1.5) ** 1.5
    both(0.22 * norm(lp(pad, 1800)), 0.15, -0.35)
    both(0.22 * norm(lp(np.roll(pad, 311), 1800)), 0.15, 0.35)
    rumble = lp(rng.standard_normal(len(rt)), 90) * k ** 2
    both(0.4 * norm(rumble), 0.15)
    # A reverse swell landing exactly on the opening (the "suck in" before the boom).
    sw_len = 0.6
    swt = t_axis(sw_len)
    swell = band(rng.standard_normal(len(swt)), 2000, 12000) * np.exp(-swt / 0.25)
    both(0.45 * norm(swell[::-1]), HIT - sw_len)

    # 3. The opening: the boom and space shattering.
    bt = t_axis(3.2)
    crack = hp(rng.standard_normal(len(bt)), 1200) * np.exp(-bt / 0.02)
    body = lp(rng.standard_normal(len(bt)), 700) * np.exp(-bt / 0.25)
    fsub = 26 + 54 * np.exp(-bt / 0.35)
    sub = np.sin(2 * np.pi * np.cumsum(fsub) / SR) * np.exp(-bt / 1.1)
    boom = 0.9 * norm(crack) + 0.9 * norm(body) + 1.2 * sub
    both(boom, HIT)
    glass = np.zeros(len(bt))
    for _ in range(40):
        fr = rng.uniform(2500, 11000)
        d = rng.uniform(0.05, 0.6)
        at = rng.uniform(0, 0.25)
        g = np.sin(2 * np.pi * fr * bt + rng.uniform(0, 6.28)) * np.exp(-np.maximum(0, bt - at) / d) * (bt >= at)
        glass += g * rng.uniform(0.2, 1.0)
    shatter_noise = hp(rng.standard_normal(len(bt)), 3000) * np.exp(-bt / 0.12)
    both(0.32 * norm(glass) + 0.25 * norm(shatter_noise), HIT, -0.4)
    both(0.32 * norm(np.roll(glass, 997)) + 0.25 * norm(np.roll(shatter_noise, 501)), HIT, 0.4)

    # 4. The domain settling: drone, bells, a swirling wind.
    tail = DUR - HIT
    tt = t_axis(tail)
    env = np.minimum(1, tt / 0.15) * np.exp(-tt / 2.4)
    drone = (np.sin(2 * np.pi * 55 * tt) + 0.7 * np.sin(2 * np.pi * 82.6 * tt) + 0.5 * np.sin(2 * np.pi * 110.4 * tt)
             + 0.3 * np.sin(2 * np.pi * 164.8 * tt)) * env * (1 + 0.15 * np.sin(2 * np.pi * 0.7 * tt))
    both(0.35 * norm(drone), HIT)
    bells = np.zeros(len(tt))
    for fr, amp, d in ((440, 1.0, 1.8), (440 * 2.76, 0.5, 1.2), (440 * 5.4, 0.3, 0.8), (659.3, 0.6, 1.6), (659.3 * 2.76, 0.3, 1.0)):
        bells += amp * np.sin(2 * np.pi * fr * tt) * np.exp(-tt / d)
    both(0.16 * norm(bells), HIT + 0.05, -0.15)
    wind = band(rng.standard_normal(len(tt)), 400, 3000)
    sweep = np.sin(2 * np.pi * 0.35 * tt)  # left to right and back
    wenv = np.minimum(1, tt / 0.4) * np.exp(-tt / 2.0)
    wl = wind * wenv * (0.5 - 0.5 * sweep)
    wr = wind * wenv * (0.5 + 0.5 * sweep)
    place(L, 0.25 * norm(wind) * wl / (np.max(np.abs(wl)) + 1e-9), HIT + 0.1)
    place(R, 0.25 * norm(wind) * wr / (np.max(np.abs(wr)) + 1e-9), HIT + 0.1)

    # A long dark room over everything (decorrelated left and right), then glue and limit.
    L2 = reverb(L, room_ir(rng, 3.0, 3500, 0.9), 0.55)
    R2 = reverb(R, room_ir(rng, 3.0, 3500, 0.9), 0.55)
    st = np.stack([L2, R2])
    st = np.tanh(st * 1.6) / np.tanh(1.6)
    st /= np.max(np.abs(st)) + 1e-9
    st *= 0.95
    fade = int(SR * 0.3)
    st[:, -fade:] *= np.linspace(1, 0, fade)

    out = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'build', 'domain_open_preview.wav')
    import wave
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    with wave.open(out, 'wb') as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((st.T * 32767).astype(np.int16).tobytes())
    print('wrote', out)


if __name__ == '__main__':
    main()
