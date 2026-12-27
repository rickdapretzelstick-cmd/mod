#!/usr/bin/env python3
"""Everything the ink HUD is drawn with: white, with the ink in the alpha, so the game can tint it.

    python3 tools/gen_ink_ui.py     -> assets/jjk/textures/gui/ink/*.png (dabs, bars) and gui/mark/*.png (one per move)
"""
import math
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/jjk/textures/gui/ink')


def smooth(rng, n, step):
    """Noise that wanders: a value every `step`, eased between."""
    k = rng.random(n // step + 3)
    x = np.arange(n) / step
    i = x.astype(int)
    t = x - i
    t = t * t * (3 - 2 * t)
    return k[i] * (1 - t) + k[i + 1] * t


def stroke(w, h, seed, dry=0.5, bow=0.06, pad=0.1):
    """One pull of a loaded brush, left to right: a round wet start, bristles that run dry and split toward the end."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:w].astype(float)
    u = x / w
    # (A big mark is made with the same brush, not a bigger one.)
    b = min(h, 90)
    mid = h / 2 + (smooth(r, w, w // 3) - 0.5) * h * bow * 2
    top = mid - h * (0.5 - pad) + (smooth(r, w, 26) - 0.5) * b * 0.09 + (smooth(r, w, 7) - 0.5) * b * 0.04
    bot = mid + h * (0.5 - pad) + (smooth(r, w, 31) - 0.5) * b * 0.09 + (smooth(r, w, 6) - 0.5) * b * 0.04
    v = (y - top[None, :]) / np.maximum(1, bot - top)[None, :]
    a = np.clip(np.minimum(y - top[None, :], bot[None, :] - y) + 0.5, 0, 1)
    # The start is rounded, the end ragged: every bristle lifts off somewhere else.
    row = np.clip((v * 60).astype(int), 0, 59)
    start = (np.abs(v - 0.5) * 2) ** 2.4 * b * 0.35 + smooth(r, 60, 4)[row] * b * 0.10
    end = w - 1 - (smooth(r, 60, 3)[row] ** 1.5) * b * (0.5 + dry * 1.1) - (np.abs(v - 0.5) * 2) ** 3 * b * 0.3
    a *= np.clip(x - start + 0.5, 0, 1) * np.clip(end - x + 0.5, 0, 1)
    # Dry streaks: thin lines of bare paper along the pull, more and longer toward the end.
    line = np.clip((v * 90).astype(int), 0, 89)
    bare = r.random(90)
    wander = np.stack([smooth(r, w, 40) for _ in range(90)])
    gap = bare[line] * 0.55 + np.take_along_axis(wander, line, 0) * 0.45 if line.shape == wander.shape else \
        bare[line] * 0.55 + wander[line, x.astype(int)] * 0.45
    a *= 1 - np.clip((gap - (1.02 - dry * 0.55 * np.clip((u - 0.35) / 0.65, 0, 1) ** 1.3)) * 14, 0, 1)
    return a


def blot(s, seed, ragged=0.07):
    """A dab: nearly round, pressed down and lifted, with a couple of flecks thrown off it."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:s, 0:s].astype(float)
    dx, dy = x - s / 2, y - s / 2
    ang, d = np.arctan2(dy, dx), np.hypot(dx, dy)
    edge = 0.415 * s * np.ones_like(d)
    for k in (2, 3, 5, 9, 17):
        edge += s * ragged * r.random() / k ** 0.75 * np.sin(ang * k + r.random() * 7)
    a = np.clip(edge - d + 0.5, 0, 1)
    rad = np.clip((d / s * 60).astype(int), 0, 59)
    lines = r.random(60)[rad]
    a *= 1 - np.clip((lines - 0.82) * 6, 0, 1) * np.clip((d / edge - 0.72) * 5, 0, 0.8) * (np.sin(ang + r.random() * 6) > 0.1)
    for _ in range(3):
        t, q, z = r.random() * 6.28, s * (0.44 + r.random() * 0.04), s * (0.012 + r.random() * 0.02)
        a = np.maximum(a, np.clip(z - np.hypot(dx - np.cos(t) * q, dy - np.sin(t) * q) + 0.5, 0, 1))
    return a


def save(name, a, size, sub='ink'):
    """Drawn large, kept at about three texels to a GUI pixel, and drawn smoothed (the .mcmeta)."""
    im = Image.fromarray(np.uint8(np.clip(a, 0, 1) * 255)).filter(ImageFilter.GaussianBlur(0.4)).resize(size, Image.LANCZOS)
    out = Image.new('RGBA', size, (255, 255, 255, 0))
    out.putalpha(im)
    path = os.path.join(OUT, '..', sub, name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    out.save(path, optimize=True)
    with open(path + '.mcmeta', 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}\n')


# --- One mark per move, in a 16 by 16 box: (points, width at the start, middle and end). None as a width erases. ---

def L(x0, y0, x1, y1, a=.4, b=2.0, c=.3, bend=0.):
    t = np.linspace(0, 1, 90)
    k = np.sin(np.pi * t) * bend
    return np.stack([x0 + (x1 - x0) * t - (y1 - y0) * k, y0 + (y1 - y0) * t + (x1 - x0) * k], 1), a, b, c


def A(cx, cy, r, d0, d1, a=.4, b=2.0, c=.3, r1=None, squash=1.):
    t = np.linspace(0, 1, 260)
    d = np.radians(d0 + (d1 - d0) * t)
    q = r + ((r if r1 is None else r1) - r) * t
    return np.stack([cx + q * np.cos(d), cy + q * np.sin(d) * squash], 1), a, b, c


def O(x, y, r):
    return np.array([[x, y], [x + .01, y]]), r * 2, r * 2, r * 2


def cut(m):
    return m + ('cut',)


def rays(cx, cy, r0, r1, n, turn=0., w=1.8):
    out = []
    for i in range(n):
        d = np.radians(turn + 360 / n * i)
        q = r1 * (1 if i % 2 == 0 else .84)
        out.append(L(cx + r0 * np.cos(d), cy + r0 * np.sin(d), cx + q * np.cos(d), cy + q * np.sin(d), w, w * .75, .2))
    return out


def chev(x, y=8., s=5.2, w=1.9):
    return [L(x, y - s, x + s, y, .4, w, w * .9), L(x + s, y, x, y + s, w * .9, w * .8, .2)]


def heart(s=1., y=0.):
    p = lambda v: 8 + (v - 8) * s
    return [A(p(5.1), p(6) + y, 2.7 * s, 150, 350, 1.4 * s, 2.0 * s, 1.5 * s), A(p(10.9), p(6) + y, 2.7 * s, 190, 390, 1.5 * s, 2.0 * s, 1.4 * s),
            L(p(2.7), p(7.2) + y, p(8), p(14) + y, 1.4 * s, 1.8 * s, .8 * s, .06), L(p(13.3), p(7.2) + y, p(8), p(14) + y, 1.4 * s, 1.6 * s, .6 * s, -.06)]


ENSO = A(8, 8, 5.7, -70, 250, 2.2, 1.6, .3)
SHIELD = [L(3.2, 3.2, 12.8, 3.2, 1.6, 1.6, 1.4), L(3.2, 3.2, 3.4, 8.4, 1.6, 1.6, 1.5), L(3.4, 8.4, 8, 14, 1.5, 1.5, 1.2, -.12),
          L(12.8, 3.2, 12.6, 8.4, 1.6, 1.5, 1.4), L(12.6, 8.4, 8, 14, 1.4, 1.4, 1.1, .12)]
EYE = [L(1.6, 8.2, 14.4, 8.2, .4, 1.7, .3, -.28), L(1.6, 8.2, 14.4, 8.2, .3, 1.3, .3, .26)]
GROUND = L(1.8, 13.8, 14.2, 13.6, .8, 1.8, .3)
X = [L(2.6, 3, 13.4, 13.2, .4, 2.6, .3), L(13.2, 2.8, 2.8, 13.4, .4, 2.6, .3)]
AIM = [A(8, 8, 4.6, 0, 360, 1.3, 1.3, 1.3)] + [L(8 + 3 * x, 8 + 3 * y, 8 + 7.2 * x, 8 + 7.2 * y, 1.4, 1.3, .7) for x, y in ((1, 0), (-1, 0), (0, 1), (0, -1))]

MARKS = {
    # Everyone
    'guard': SHIELD + [L(8, 5.8, 8, 10.6, 1.6, 1.5, .4)],
    'dash': [L(14.4, 4, 4, 4, 2, 1.4, .2), L(13, 8, 1.4, 8, 2.2, 1.5, .2), L(14.4, 12, 5.4, 12, 2, 1.3, .2)],
    # Gojo
    'blue': [ENSO, O(8, 8, 1.3)],
    'max_blue': [A(8, 8, 6.4, -70, 260, 1.7, 1.3, .3), A(8, 8, 3.6, 110, 430, 1.5, 1.1, .3), O(8, 8, 1.2)],
    'red': rays(8, 8, 2.4, 6.9, 5, -90, 2.2),
    'max_red': rays(8, 8, 3.6, 7.6, 8, -90, 1.9) + [O(8, 8, 1.8)],
    'rapid_punches': [O(10, 8, 3.1), O(4, 3.6, 1.9), O(4, 12.4, 1.9), L(13.4, 4.4, 15, 2.4, 1.3, 1, .2), L(14.2, 8, 15.8, 8, 1.3, 1, .2), L(13.4, 11.6, 15, 13.6, 1.3, 1, .2)],
    'twofold_kick': [A(7, 9.4, 6.2, 165, 330, .3, 2.8, .3), A(10.2, 11.6, 5.2, 170, 335, .3, 2.4, .3)],
    'infinity': [A(4.7, 8, 3, 45, 315, 1.6, 1.6, 1.4), A(11.3, 8, 3, 225, 495, 1.4, 1.7, 1.6), L(6.8, 5.9, 9.2, 10.1, 1.5, 1.7, 1.5), L(9.2, 5.9, 6.8, 10.1, 1.5, 1.7, 1.5)],
    'teleport': chev(2.6) + chev(8.2),
    'awaken': EYE + [O(8, 8.2, 2.1), cut(O(8, 8.2, .8))],
    'hollow_purple': [A(5.8, 8, 4.3, -60, 290, 1.7, 1.5, .8), A(10.2, 8, 4.3, 120, 470, 1.7, 1.5, .8), O(8, 8, 1.2)],
    'unlimited_void': [A(8, 8, .5, 0, 800, 1, 1.9, .4, 6.8)],
    # Hakari
    'reserve_balls': [O(5, 11, 2.7), O(11.2, 11, 2.7), O(8.1, 5.2, 2.7), cut(O(4.4, 10.2, .7)), cut(O(10.6, 10.2, .7)), cut(O(7.5, 4.4, .7))],
    'shutter_doors': [L(3, 2, 3, 14, 1.8, 1.7, 1.2), L(13, 2, 13, 14, 1.8, 1.7, 1.2)] + [L(3, y, 13, y, 1.2, 1.2, 1.2) for y in (3, 6.4, 9.8, 13.2)] + [cut(L(8, 1, 8, 15, 1, 1, 1))],
    'rough_energy': [L(1.4, 9.8, 5, 4.6, .3, 1.6, 1.7), L(5, 4.6, 7.4, 11.4, 1.7, 1.7, 1.7), L(7.4, 11.4, 10.6, 4.2, 1.7, 1.7, 1.7), L(10.6, 4.2, 14.6, 10.4, 1.7, 1.5, .2)],
    'fever_breaker': [L(8, 1.2, 8, 9.4, .4, 2.6, 2.6), L(5.4, 9, 1.8, 12.8, 1.8, 1.4, .2), L(10.6, 9, 14.2, 12.8, 1.8, 1.4, .2), L(8, 11, 8, 14.8, 1.8, 1.4, .2)],
    'door_guard': [L(3.6, 2.2, 12.4, 2.2, 1.6, 1.6, 1.6), L(3.6, 2.2, 3.6, 14, 1.6, 1.6, 1.6), L(12.4, 2.2, 12.4, 14, 1.6, 1.6, 1.6), L(3.6, 14, 12.4, 14, 1.6, 1.6, 1.6), O(9.7, 8.4, 1.1)],
    'idle_death_gamble': [L(1.8, 3.6, 14.2, 3.4, 1, 1.5, .5), L(1.8, 12.6, 14.2, 12.4, 1, 1.5, .5)] + [L(x, 5.6, x, 10.4, 2, 2.1, 1.7) for x in (4, 8, 12)],
    'lucky_volley': [A(8, 8, 5.8, 0, 360, 1.5, 1.5, 1.5), A(8, 8, 2.9, 0, 360, 1.2, 1.2, 1.2), cut(L(1, 11.6, 15, 4.4, .6, 1, .6))],
    'lucky_rushdown': [L(2.8, 2.6, 8, 7.4, .4, 1.9, 1.7), L(8, 7.4, 13.2, 2.6, 1.7, 1.6, .2), L(2.8, 8.2, 8, 13, .4, 1.9, 1.7), L(8, 13, 13.2, 8.2, 1.7, 1.6, .2)],
    'overwhelming_luck': [O(5.4, 5.2, 2.5), O(10.6, 5.2, 2.5), O(5.4, 10.2, 2.5), O(10.6, 10.2, 2.5), L(8, 8, 10, 15, 1.2, 1.3, .3, .1), cut(L(8, 3, 8, 7, .7, .5, .2)), cut(L(3, 7.7, 7, 7.7, .5, .5, .2)), cut(L(13, 7.7, 9, 7.7, .5, .5, .2))],
    'energy_surge': [L(8, 14.4, 8, 1.4, 2.6, 2.2, .2, .06), L(4, 14, 3.4, 5, 2, 1.7, .2, -.08), L(12, 14, 12.6, 5, 2, 1.7, .2, .08)],
    'rhythm': [O(5, 12, 2.3), L(7, 12, 7, 2.4, 1.3, 1.3, 1.4), L(7, 2.6, 12.6, 6.6, 2.2, 1.7, .3, -.12)],
    # Yuji
    'cursed_strikes': [O(4.6, 4.6, 2.3), O(11.4, 8, 2.3), O(4.6, 11.6, 2.3), L(8, 3.6, 13.6, 2.4, .8, 1.2, .2), L(7.6, 9, 2, 8, .8, 1.2, .2), L(8, 12.6, 13.6, 13.6, .8, 1.2, .2)],
    'crushing_blow': [L(8, 1.2, 8, 9.6, 1, 3, 3.6), GROUND, L(3.6, 11, 2.2, 8.4, 1.2, .9, .2), L(12.4, 11, 13.8, 8.4, 1.2, .9, .2)],
    'divergent_fist': [L(1.2, 8, 6, 8, .3, 1.8, 2.2), O(7.2, 8, 2.1), A(6.8, 8, 5, -48, 48, .4, 1.8, .4), A(6.8, 8, 7.8, -42, 42, .4, 1.6, .4)],
    'manji_kick': [A(8, 8, 6.2, 175, 330, .3, 2.6, .3), A(8, 8, 6.2, -5, 150, .3, 2.6, .3), O(8, 8, 1.7)],
    'combat_instincts': EYE + [L(8, 5.6, 8, 10.8, 1, 1.9, 1)],
    'king_of_curses': [L(2, 3.6, 6.6, 6, .4, 1.9, .5), L(14, 3.6, 9.4, 6, .4, 1.9, .5), L(3, 8, 6.8, 9.4, .4, 1.5, .4), L(13, 8, 9.2, 9.4, .4, 1.5, .4), L(4.4, 13, 11.6, 13, .3, 1.4, .3, .12)],
    'dismantle': [L(1.8, 11, 11.6, 1.8, .3, 2, .2), L(4.4, 14.2, 14.2, 5, .3, 2, .2)],
    'cleave': [L(2, 8.6, 10, 1.6, .3, 1.5, .2), L(4, 12, 13, 4, .3, 1.7, .2), L(6.6, 14.6, 14.4, 7.6, .3, 1.5, .2), L(3, 3.6, 13, 13, .3, 1.7, .2)],
    'open': [L(1.4, 14.6, 12, 4, .3, 1.7, 1.7), L(13.8, 2.2, 7.2, 3.6, 2, 1.7, .3), L(13.8, 2.2, 12.4, 8.8, 2, 1.7, .3), L(3.2, 9, 6.4, 6.6, .2, 1.2, .3), L(7, 12.8, 9.4, 9.6, .2, 1.2, .3)],
    'rush': chev(1.4, 8, 4.4, 1.8) + chev(5.8, 8, 4.4, 1.8) + chev(10.2, 8, 4.4, 1.8),
    'malevolent_shrine': [L(1, 4, 15, 4, .5, 2.2, .5, .1), L(3, 7.6, 13, 7.6, 1.2, 1.4, 1), L(4.8, 4.6, 4.2, 14.4, 1.6, 1.6, 1.3), L(11.2, 4.6, 11.8, 14.4, 1.6, 1.6, 1.3)],
    # Yuta
    'severing_path': [L(8, .8, 8, 15.2, .2, 2, .2), A(-.6, 8, 5.4, -48, 48, .2, 1.8, .2), A(16.6, 8, 5.4, 132, 228, .2, 1.8, .2)],
    'resolute_slash': X,
    'outburst': [O(8, 8, 2.2), A(8, 8, 5.9, -110, -10, .3, 2, .3), A(8, 8, 5.9, 10, 110, .3, 2, .3), A(8, 8, 5.9, 130, 230, .3, 2, .3)],
    'second_wind': [A(9.6, 4.8, 2.5, 180, 450, .4, 1.4, 1.4), L(9.6, 7.3, 1.4, 7.4, 1.4, 1.5, .2), A(11, 12, 1.9, 270, 440, 1.3, 1.3, .3), L(11, 10.1, 2.8, 10.2, 1.3, 1.4, .2)],
    'rika': [A(8, 9.6, 4.5, 0, 360, 1.6, 1.5, 1.6), L(5.6, 2.2, 8, 5, 1.4, 1.5, 1.6), L(10.4, 2.2, 8, 5, 1.4, 1.5, 1.6), L(5.6, 2.2, 10.4, 2.2, 1.4, 1.4, 1.4)],
    'true_love': heart(),
    'rika_smash': [L(x, 2 + d, x - 1.4, 13.6 - d, 2.4, 1.9, .2, .06) for x, d in ((4.4, 1), (8.6, 0), (12.8, 1))],
    'rika_launch': [L(8, 14.6, 8, 3, .4, 2.2, 1.8), L(8, 1.8, 3.2, 7, 1.9, 1.6, .2), L(8, 1.8, 12.8, 7, 1.9, 1.6, .2)],
    'rika_haymaker': [L(1, 10.4, 7.4, 8.6, .4, 2.2, 2.6), O(9.8, 7.8, 3.1), L(13.6, 4.6, 15.2, 2.6, 1.3, 1, .2), L(14.2, 8, 15.8, 8.2, 1.3, 1, .2), L(13, 11.4, 14.6, 13.2, 1.3, 1, .2)],
    'elbow_rush': [L(4.4, 2.4, 11.4, 8, 1.8, 2.6, 2.8), L(11.4, 8, 5.4, 13.6, 2.8, 2.2, .5), L(1.2, 6.2, 5, 7.4, .2, 1.1, .3), L(1.2, 9.8, 5, 9, .2, 1.1, .3)],
    'copy': [L(2.4, 2.4, 10, 2.4, 1.4, 1.4, 1.4), L(2.4, 2.4, 2.4, 10, 1.4, 1.4, 1.4), L(6, 6, 13.6, 6, 1.5, 1.5, 1.5), L(6, 6, 6, 13.6, 1.5, 1.5, 1.5), L(13.6, 6, 13.6, 13.6, 1.5, 1.5, 1.5), L(6, 13.6, 13.6, 13.6, 1.5, 1.5, 1.5)],
    'energy_ripple': [O(3, 8, 1.6)] + [A(2.4, 8, r, -52, 52, .3, w, .3) for r, w in ((4.6, 1.5), (8.2, 1.8), (11.8, 2))],
    'authentic_mutual_love': heart(.86, -.6) + [cut(L(14.4, 1, 1.6, 15, 1, 2.8, 1)), L(14.8, .8, 1.2, 15.2, .2, 1.5, .2)],
    'copy_wheel': [O(8, 2.9, 1.9), O(13.1, 8, 1.9), O(8, 13.1, 1.9), O(2.9, 8, 1.9), O(8, 8, .9)],
    'rika_downslam': [L(8, 1, 8, 10, .4, 2.2, 1.9), L(8, 11, 3.8, 6.6, 1.9, 1.5, .2), L(8, 11, 12.2, 6.6, 1.9, 1.5, .2), GROUND],
    'rika_slam': [GROUND] + [L(8 + 1.8 * np.cos(np.radians(d)), 11.6 + 1.8 * np.sin(np.radians(d)), 8 + 9 * np.cos(np.radians(d)), 11.6 + 9 * np.sin(np.radians(d)), 2, 1.6, .2) for d in (-150, -115, -65, -30)],
    'true_love_beam': [O(3.2, 8, 1.8), L(4, 8, 15, 8, 1.4, 4, 5.4), cut(L(7, 8, 15.4, 8, .2, .9, 1.4))],
    'rika_throw': [A(8, 12.4, 6, 185, 325, .3, 1.8, 1.6), L(13, 9, 8.8, 9.2, 1.6, 1.3, .2), L(13, 9, 14, 5, 1.6, 1.3, .2), O(2.6, 13.2, 1.5)],
    # Ryu
    'granite_blast': [A(4.4, 8, 3.2, 40, 320, 1.4, 1.7, 1.4), L(4.4, 8, 15, 8, 1.6, 3.2, 3.8)],
    'unsatisfied': [A(8, 8, 5.4, 25, 335, 1, 2.2, 1), L(6.6, 8, 12.6, 8, 1.8, 1.7, .4)],
    'second_helping': [A(8, 8, 5.8, 0, 360, 1.7, 1.7, 1.7), L(8, 3, 8, 13, 1.2, 1.3, 1.2), L(3.7, 5.5, 12.3, 10.5, 1.2, 1.3, 1.2), L(3.7, 10.5, 12.3, 5.5, 1.2, 1.3, 1.2)],
    'appetizer': [O(3.4, 8, 1.5), O(7.8, 8, 1.9), O(12.8, 8, 2.4)],
    'restyle': [L(2.4, 4.4, 13.6, 4.4, 2.4, 2.6, 2.2)] + [L(x, 5, x, 13, 1.4, 1.2, .7) for x in (3, 5.5, 8, 10.5, 13)],
    'every_last_drop': [A(8, 9.8, 3.2, 0, 360, 2.9, 2.9, 2.9), O(8, 9.8, 2.8), L(8, 1.2, 8, 8, .3, 3.4, 6.6), cut(A(8, 9.8, 2.9, 100, 170, .3, 1, .3))],
    'what_are_you_after': [A(8, 5.6, 3.6, 180, 420, 1, 2.1, 1.7), L(9.6, 8.6, 8, 11, 1.7, 1.6, 1.4), O(8, 13.8, 1.2)],
    'no_idea': [L(8, 1.6, 8, 10, 2.8, 2.4, 1), O(8, 13.4, 1.4)],
    'dessert': rays(8, 8, .2, 7.4, 4, -90, 2.9) + rays(8, 8, .2, 4.8, 4, -45, 1.9),
    'not_invited': [A(8, 8, 5.6, 0, 360, 1.8, 1.8, 1.8), L(4.2, 4.2, 11.8, 11.8, 1.8, 1.8, 1.8)],
    # Miwa
    'three_beat': [L(2.4, 13.8, 6, 2, .3, 1.9, .2), L(6.4, 14.2, 10, 2.4, .3, 1.9, .2), L(10.4, 13.8, 14, 2, .3, 1.9, .2)],
    'batto_circle': [ENSO],
    'piercing_advance': [L(1.2, 11.4, 14.8, 4.6, 2.2, 1.8, .2), L(4.2, 7, 6.8, 12.4, .5, 1.3, .5)],
    'crosscut_pursuit': [L(6.4, 2.6, 14.6, 13.4, .3, 2.3, .2), L(14.6, 2.6, 6.4, 13.4, .3, 2.3, .2), L(1, 5.6, 5.6, 5.6, .2, 1.3, .3), L(1, 10.4, 5.6, 10.4, .2, 1.3, .3)],
    'perfect_draw': [L(1, 8.4, 15, 7.6, .2, 2.7, .2, -.05)],
    'rising_moon': [A(6.6, 6.8, 6.6, 110, -40, .2, 2.9, .2)],
    'batto_rush': [L(6.6, 14.2, 13.4, 1.8, .2, 2.6, .2), L(1.2, 5, 7.6, 5, .2, 1.4, .4), L(.8, 8.4, 5.8, 8.4, .2, 1.4, .4), L(1.2, 11.8, 4.4, 11.8, .2, 1.4, .4)],
    'batto_parry': [L(2.2, 14, 11.4, 4.8, .4, 1.8, .3), L(13.8, 14, 4.6, 4.8, .4, 1.8, .3), L(8, 5.4, 8, 1.2, 1.4, 1.1, .2)],
    'absolute_batto': [A(8, 8, 6, -40, 285, 1.9, 1.5, .3), L(14.8, 2, 1.2, 14, .2, 2.1, .2)],
    'evening_moon': [O(8, 7.4, 5), cut(O(10.6, 5.6, 4.1)), L(1.6, 14.4, 14.4, 14, .3, 1.5, .2)],
    'still_moon': [O(8, 5.4, 3.5), L(1.8, 11, 14.2, 10.8, .3, 1.3, .3), L(4, 14, 12, 13.8, .3, 1.2, .3)],
    # The cursed blade
    'cb_heavy_slash': [L(14, 1.6, 2, 14.4, .3, 4, .3)],
    'cb_cursed_wave': [A(3.4, 8, 5.4, -62, 62, .2, 2.4, .2), A(4.4, 8, 9.2, -48, 48, .2, 2.2, .2)],
    'cb_thorn_lunge': [L(1, 8.6, 15, 7.6, 1.8, 1.9, .2), L(4.6, 8, 3, 4, 1.4, 1, .2), L(8.4, 7.8, 6.8, 3.8, 1.3, 1, .2), L(6.4, 8.6, 5, 12.6, 1.3, 1, .2), L(10.2, 8.2, 8.8, 12, 1.3, 1, .2)],
    'cb_thorn_guard': [A(8, 8, 4, 0, 360, 1.6, 1.6, 1.6)] + rays(8, 8, 4.4, 7.6, 6, -90, 1.6),
    'cb_rising_cut': [L(3.4, 14.6, 11.6, 1.4, .3, 3, .2, .16)],
    'cb_black_thorn': rays(8, 8, .4, 7.8, 6, -90, 2.4),
    # The cursed rifle
    'rf_snap': [A(8, 8, 4.8, 20, 160, .4, 1.5, .4), A(8, 8, 4.8, 200, 340, .4, 1.5, .4), O(8, 8, 1.5)],
    'rf_aimed': AIM + [O(8, 8, .9)],
    'rf_volley': [L(x, 13.8, x, 6, 2.3, 2.3, 2.3) for x in (3.2, 8, 12.8)] + [L(x, 5.6, x, 1.8, 2.3, 1.7, .4) for x in (3.2, 8, 12.8)] + [cut(L(1, 11.4, 15, 11.4, .7, .7, .7))],
    'rf_flare': [L(8, .8, 8, 15.2, .2, 2, .2), L(.8, 8, 15.2, 8, .2, 2, .2), O(8, 8, 1.9)],
    'rf_bash': [L(1.8, 13, 9, 6.8, 3.2, 2.4, 1.8)] + [L(11 + 0 * d, 5.4, 11 + 4.6 * np.cos(np.radians(d)), 5.4 + 4.6 * np.sin(np.radians(d)), 1.5, 1.2, .2) for d in (-100, -45, 10)],
    'rf_array': [L(8 + 2.6 * np.cos(np.radians(d)), 8 + 2.6 * np.sin(np.radians(d)), 8 + 7.2 * np.cos(np.radians(d)), 8 + 7.2 * np.sin(np.radians(d)), .8, 2.6, .6) for d in range(0, 360, 60)],
}

# For a move without a mark of its own (one added later): its button's plain shape.
def path(*p, w=1.9):
    return [L(*p[i], *p[(i + 1) % len(p)], w * 1.05, w, w * .9) for i in range(len(p))]


MARKS.update({
    'skill_1': [A(8, 8, 5.4, -80, 275, 2.2, 1.9, 1.5)],
    'skill_2': path((8, 2.2), (13.8, 12.8), (2.2, 12.8)),
    'skill_3': path((3, 3), (13, 3), (13, 13), (3, 13)),
    'skill_4': path((8, 1.6), (14.2, 8), (8, 14.4), (1.8, 8)),
    'skill_5': [L(3, 3, 13, 13, 2.2, 2.2, 1.5), L(13, 3, 3, 13, 2.2, 2.2, 1.5)],
    'ultimate': rays(8, 8, .4, 7.4, 5, -90, 3.4),
})


def mark(strokes, seed):
    """Each pull of the brush laid down in order, its width swelling and wavering a little."""
    r = np.random.default_rng(seed)
    n = 384
    q = n / 16
    im = Image.new('L', (n, n))
    d = ImageDraw.Draw(im)
    for s in strokes:
        pts, a, b, c = s[:4]
        t = np.linspace(0, 1, len(pts))
        w = np.where(t < .5, a + (b - a) * t * 2, b + (c - b) * (t - .5) * 2) * (1 + .07 * np.sin(t * 19 + r.random() * 6))
        for (x, y), k in zip(pts, w / 2):
            d.ellipse([(x - k) * q, (y - k) * q, (x + k) * q, (y + k) * q], fill=0 if len(s) > 4 else 255)
    return np.asarray(im) / 255.

# (New ones go last: each symbol's brush is seeded by its place in the list.)
MARKS.update({
    # Mahito: an open hand
    'idle_transfiguration': [L(4.7, 9.4, 4.1, 3.6, 1.7, 1.2, .2), L(7, 8.6, 6.9, 1.6, 1.7, 1.2, .2), L(9.3, 8.6, 9.7, 2, 1.7, 1.2, .2), L(11.3, 9.6, 12.6, 4.2, 1.6, 1.1, .2),
                             L(4.6, 12, 1.6, 8.8, 1.7, 1.2, .2), O(8, 11.2, 3.7), cut(O(8, 11.2, 1.5))],
    # and his wheel
    'soul_wheel': [O(8 + 5.6 * math.cos(math.tau * i / 6), 8 + 5.6 * math.sin(math.tau * i / 6), 1.9) for i in range(6)] + [O(8, 8, 1.5)],
})


def main():
    os.makedirs(OUT, exist_ok=True)
    for i in range(6):
        save(f'dab_{i}', blot(192, 40 + i), (72, 72))
    save('bar', stroke(1104, 56, 3, dry=0.45), (552, 28))
    save('fill', stroke(1104, 56, 8, dry=0.25, pad=0.27), (552, 28))
    save('line', stroke(512, 48, 14, dry=0.8), (128, 12))
    for i, (name, strokes) in enumerate(MARKS.items()):
        save(name, mark(strokes, i), (48, 48), 'mark')


if __name__ == '__main__':
    main()
