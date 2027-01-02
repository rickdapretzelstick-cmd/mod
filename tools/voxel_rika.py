#!/usr/bin/env python3
"""Rika sculpted in small cubes: a second body for her skeleton, to be chosen against her model (/jjkvoxels does not touch it).

Nothing of her old boxes is used but the joints: every bone of assets/jjk/models/bb/rika.bbmodel keeps its name, pivot and
place, so all of her clips play on this one too. What hangs on each is modelled here as solid form (muscle over bone: ribs,
shoulder blades, sinew, gums and single teeth, locks of hair, finger joints and claws), looked up on a grid, and painted from a
short ramp of colours by how deep in a fold or how far out on an edge each cube lies. Limbs, fingers, locks and tail have
grids of their own, turned to lie along them, so nothing long is a staircase. A side of a cube is one pixel of the texture.
Run: python3 -B tools/voxel_rika.py
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_train as V  # noqa: E402
from gen_bullet_train import ASSETS  # noqa: E402

CELL = 0.55          # her model's pixels to a cube
SIZE = 512
FACES = ('east', 'west', 'up', 'down', 'south', 'north')      # in the order of voxel_train.DIRS
SKIN, HAIR, TOOTH, GUM, VOID, CLAW, TONGUE, BONE, IRIS, WHITE = range(10)
RAMPS = {
    IRIS: ('14040a', '3a0710', '6b0c16', 'a5121c', 'd81f22', 'f5402c', 'ff7a45', 'ffd9b8'),
    WHITE: ('5a4636', '8a7058', 'b89e80', 'd8c5a6', 'ebdfc6', 'f5eedd', 'fbf8ee', 'ffffff'),
    SKIN: ('2f2840', '52486a', '7d748f', 'a59eb1', 'c4bfca', 'dad6dc', 'ece9ea', 'faf8f4'),
    HAIR: ('1d1730', '332848', '4f4168', '71628a', '978cab', 'bdb5c9', 'dcd7e0', 'f1eef1'),
    TOOTH: ('4a3a34', '86705a', 'b7a27f', 'd8c8a0', 'eadfbd', 'f5eed5', 'fcf8e8', 'fffdf4'),
    GUM: ('1d0a16', '34101f', '521a2d', '71283c', '8f3a4c', 'a94f5d', 'bd6670', 'cc7f85'),
    VOID: ('08040a', '0c060f', '120914', '180c1a', '1f1020', '271428', '30192f', '3a2038'),
    CLAW: ('08060c', '110d18', '1b1526', '292036', '3b304b', '534664', '716480', '9389a0'),
    TONGUE: ('2c0c1a', '471327', '641d36', '832b47', '9f3d58', 'b6536a', 'c96d7f', 'd98a97'),
    BONE: ('4b4152', '776b78', 'a0959b', 'c1b8b8', 'd9d2cc', 'e9e4db', 'f5f2ea', 'fffef8'),
}
RAMPS = {k: np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in v], float) for k, v in RAMPS.items()}


def turn(r):
    x, y, z = np.radians(r)
    c, s = np.cos, np.sin
    X = np.array([[1, 0, 0], [0, c(x), -s(x)], [0, s(x), c(x)]])
    Y = np.array([[c(y), 0, s(y)], [0, 1, 0], [-s(y), 0, c(y)]])
    Z = np.array([[c(z), -s(z), 0], [s(z), c(z), 0], [0, 0, 1]])
    return Z @ Y @ X


def angles(R):
    return [float(np.degrees(v)) for v in (np.arctan2(R[2, 1], R[2, 2]), -np.arcsin(np.clip(R[2, 0], -1, 1)), np.arctan2(R[1, 0], R[0, 0]))]


# ---- Solid forms: how far outside each point is (less than nothing: inside). ----

def ball(p, at, r):
    r = np.broadcast_to(np.array(r, float), 3)
    q = (p - np.array(at, float)) / r
    k = np.linalg.norm(q, axis=1)
    return (k - 1) * r.min() if r.min() == r.max() else k * (k - 1) / np.maximum(np.linalg.norm(q / r, axis=1), 1e-6)


def rod(p, a, b, r0, r1=None, flat=None):
    """A round bar from a to b, one thickness to another ({flat}: (direction, how much thinner that way))."""
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    t = np.clip((p - a) @ d / max(d @ d, 1e-9), 0, 1)
    q = p - a - t[:, None] * d
    if flat:
        n = np.array(flat[0], float)
        n /= np.linalg.norm(n)
        q = q + np.outer(q @ n, n) * (1 / flat[1] - 1)
    return np.linalg.norm(q, axis=1) - (r0 + ((r0 if r1 is None else r1) - r0) * t)


def curve(p, pts, rs, flat=None):
    return np.min([rod(p, a, b, r, s, flat) for a, b, r, s in zip(pts, pts[1:], rs, rs[1:])], 0)


def join(*ds, k=1.0):
    """Together, with the seam filled like flesh."""
    out = ds[0]
    for d in ds[1:]:
        h = np.clip(.5 + .5 * (d - out) / k, 0, 1)
        out = d * (1 - h) + out * h - k * h * (1 - h)
    return out


def cut(d, e, k=.5):
    return -join(-d, e, k=k)


def step(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def crease(line, much=.3):
    return lambda p: -much * line(p)


def groove(x, every, wide=.3):
    """0 along the top of each ridge, 1 at the bottom of the lines between them."""
    f = np.abs((x / every) % 1 - .5) * 2
    return step(1 - wide * 2, 1, f)


class Part:
    """What hangs on one bone: forms in its own space, the later ones painted over the earlier."""

    def __init__(self, lo, hi):
        self.lo, self.hi, self.forms, self.no, self.cell = np.array(lo, float), np.array(hi, float), [], [], CELL

    def add(self, what, form, tone=None):
        self.forms.append((what, form, tone))
        return self

    def less(self, form):
        self.no.append(form)
        return self


# ---- Her. x outward (each side is made once and mirrored), y up, z back: she looks toward -z. ----

def trunk():
    """body: the waist, starved to the spine, and the hips her tail grows out of."""
    def flank(p):
        x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
        return step(2.8, 4.0, x) * groove(y * .8 + z * .75, 2.9) * step(36, 33, y)

    def flesh(p):
        x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
        q = np.stack([x, y, z], 1)
        d = join(rod(p, (0, 24, 7), (0, 35, 4.5), 4.1, 4.4), ball(q, (2.6, 25.5, 6), (3.4, 4.2, 4.2)), k=1.6)
        # The hip bones, standing out like handles.
        d = join(d, curve(q, [(1.2, 23.5, 3.2), (3.6, 25.4, 2.6), (5.5, 28, 5), (4.6, 28.6, 9)], [.7, 1.15, 1.2, .9]), k=.8)
        # The belly: two columns of three, sunk in the middle.
        for i, h in enumerate((26.6, 29.4, 32.2)):
            d = join(d, ball(q, (1.75, h, 1.7 + i * .1), (1.75, 1.35, 1.7)), k=.35)
        d = cut(d, rod(p, (0, 25, .2), (0, 35, -.3), .55), k=.4)
        # Sinew down the flanks, from the ribs to the hip.
        return d + .6 * flank(p)

    def bones(p):
        out = [ball(p, (0, h, 11.4 - i * .25), (1.5, 1.0, 1.3)) for i, h in enumerate((24.6, 27.1, 29.6, 32.1))]
        out += [rod(p, (0, h, 11.4 - i * .25), (0, h - 1.0, 13.7 - i * .25), .85, .35) for i, h in enumerate((24.6, 27.1, 29.6, 32.1))]
        return np.min(out, 0)
    return Part((-8, 19, -4), (8, 37, 16)).add(SKIN, flesh, lambda p: -.10 - .24 * flank(p)).add(BONE, bones, -.10)


def rib(q, i):
    """One of her ribs, from the spine round to the breastbone."""
    h, w = 45.2 - i * 2.35, (6.4, 7.6, 8.2, 8.1, 7.6, 6.7)[i]
    return curve(q, [(1.0, h + .6, 11.2), (w * .72, h + .5, 9.8), (w, h - .9, 5.5), (w * .92, h - 2.2, 1.6), (w * .52, h - 2.8, -1.5), (1.1, h - 2.0, -2.6)], [.6, .75, .8, .8, .7, .55])


def cage(p, lo, hi):
    """The hollow between and behind the ribs, over a stretch of her height."""
    x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
    w = np.interp(y, [31, 35, 40, 44, 48], [4.6, 6.4, 7.5, 7.4, 5.0])
    dp = np.interp(y, [31, 35, 40, 44, 48], [4.4, 5.6, 6.5, 6.6, 5.4])
    zc = np.interp(y, [31, 40, 48], [4.4, 4.2, 4.6])
    d = (np.sqrt((x / w) ** 2 + ((z - zc) / dp) ** 2) - 1) * np.minimum(w, dp)
    return np.maximum(d, np.maximum(lo - y, y - hi))


def ribs(lower):
    """spine (the lower ribs) and chest (the upper ones, the breast, the back)."""
    which = range(3, 6) if lower else range(0, 3)

    def inner(p):
        return cage(p, 31.5, 39.5) if lower else cage(p, 37.5, 48.2)

    def bones(p):
        q = np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)
        d = np.min([rib(q, i) for i in which], 0)
        if lower:
            return np.minimum(d, rod(p, (0, 34.6, -1.9), (0, 39, -2.7), .7, 1.15, ((0, 0, 1), .7)))
        return np.minimum(d, rod(p, (0, 38.5, -2.7), (0, 46, -2.6), 1.1, 1.5, ((0, 0, 1), .6)))

    def back(p):
        hs = (34.4, 36.9) if lower else (39.4, 41.9, 44.4, 46.9)
        z = 11.2
        return np.min([np.minimum(ball(p, (0, h, z), (1.6, 1.05, 1.4)), rod(p, (0, h, z), (0, h - .9, z + 2.8), .95, .35)) for h in hs], 0)

    def flesh(p):
        q = np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)
        x, y, z = q.T
        # The breast: two hard plates, drawn out to the shoulders in fans.
        d = ball(q, (4.4, 42.6, -.9), (4.3, 3.0, 2.5))
        d = join(d, ball(q, (7.4, 43.6, 1.6), (2.6, 2.8, 2.8)), k=1.2)
        d = d + .5 * fan(q)
        # Collar bones.
        d = np.minimum(d, curve(q, [(.9, 46.4, -2.2), (4, 47.1, -1.6), (8.2, 47.0, 1.8)], [.75, .7, .9]))
        # The shoulder blades and the great muscles up to the neck.
        b = join(ball(q, (5.0, 42.6, 10.2), (3.2, 4.2, 1.5)), rod(q, (2.4, 45.6, 11.2), (9, 45.8, 8.0), .95, 1.1), k=.8)
        t = join(rod(q, (1.6, 40, 11), (2.6, 48.5, 6.5), 1.5, 2.6), rod(q, (2.4, 48, 5.5), (8.5, 46.2, 4.5), 2.5, 1.9), k=1.4)
        return np.minimum(d, np.minimum(b, t))

    def fan(q):
        x, y, z = np.abs(q[:, 0]), q[:, 1], q[:, 2]
        return groove(np.arctan2(y - 45.5, 12 - x), .30, .24) * step(2.0, 0, z) * step(46.2, 45.4, y) + groove(x * .9 - y * .45, 2.6, .22) * step(5, 7, z)
    pt = Part((-11, 31, -5), (11, 40, 16)) if lower else Part((-12, 37, -6), (12, 52, 16))
    pt.add(SKIN, inner, -.62).add(BONE, bones, lambda p: -.02 - .16 * step(4, 9, np.abs(p[:, 0])))
    if not lower:
        pt.add(SKIN, flesh, crease(fan, .26))
    return pt.add(BONE, back, -.10)


def neck():
    def cords(p):
        q = np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)
        d = rod(p, (0, 44.5, 4.5), (0, 50.5, -4.5), 3.4, 3.2)
        for a, b, r in (((3.6, 45, 2.5), (3.7, 50.5, -5), 1.15), ((1.9, 43.8, .6), (2.6, 47.6, -6), .95), ((3.2, 47.6, 6), (2.8, 53, -2), 1.4), ((.7, 43.8, .2), (.8, 46.8, -6), .7)):
            d = join(d, rod(q, a, b, r), k=.3)
        return d

    def bones(p):
        return np.min([rod(p, (0, 48.8 + i * 1.55, 7.2 - i * 2.4), (0, 50.4 + i * 1.6, 9.2 - i * 2.3), .95, .4) for i in range(3)], 0)
    return Part((-7, 40, -10), (7, 57, 12)).add(SKIN, cords, -.14).add(BONE, bones, .06)


ARC = lambda t, w, d, z: (w * np.sin(t), z - d * np.cos(t))      # along a row of teeth: t from the middle


def teeth(p, y, up, w, d, z, n, long, wide, phase):
    out = []
    for i in range(n):
        t = (i - (n - 1) / 2) / ((n - 1) / 2) * 1.32
        x, k = ARC(t, w, d, z)
        size = long * (.62 + .38 * abs(np.cos(i * 2.1 + phase))) * (1.32 if abs(abs(i - (n - 1) / 2) - 2) < .6 else 1) * (1 - .25 * abs(t) / 1.32)
        tip = (x * .95, y + up * size, k - (.35 if up < 0 else -.1))
        out.append(rod(p, (x, y - up * .8, k), tip, wide * (1 - .15 * abs(t)), .12, None))
    return np.min(out, 0)


EYE = np.array([0, 55.0, -13.2])
# What is there only when all of her is: where each hangs. The halves of her face turn on her temples.
FACE = {1: (6.4, 53.0, -4.6), -1: (-6.4, 53.0, -4.6)}
MORE = {'bare': (0, 53.0, -7.0), 'eye': tuple(EYE), 'iris': tuple(EYE + (0, 0, -2.6)), 'left_face': FACE[1], 'right_face': FACE[-1]}
CURLS = 5


def curl(m, i):
    """Where a lock of her mane goes (her hair, all of her there: thick as arms, curling out round her head like a sun)."""
    t, h = (14, 42, 70, 97, 121)[i], (1, -1, 1, 1, -1)[i]
    way = lambda a: np.array([m * math.sin(math.radians(a)), math.cos(math.radians(a)), (.32, .05, .34, .1, .3)[i]])  # noqa: E731
    out = [np.array([0, 54.5, -4.2]) + 4.6 * way(t)]
    for n, a in zip((6.6, 4.6, 4.0, 3.2), (0, -34, 30, 92)):
        out.append(out[-1] + n * (1 - .05 * i) * way(t + h * a))
    return out


SEEDS = {k: 9001 + 7 * i for i, k in enumerate(MORE)}
SEEDS |= {'%s_mane_%d%s' % (s, i, '_%d' % k if k else ''): 9101 + 7 * (i * 4 + k) for s in ('right', 'left') for i in range(CURLS) for k in range(4)}


def front(p):
    """In front of this and above it, her face is a thing she wears."""
    x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
    return np.maximum(50.4 - y - .12 * np.maximum(0, x - 3), z + 3.4)


def full(p):
    """Her head with its face off: an onion of a thing, all bands, round one eye (the picture its owner sent)."""
    q = np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)
    d = ball(p, (0, 54.6, -8.4), (6.3, 5.6, 6.2))
    d = join(d, ball(p, (0, 51.0, -11.0), (4.7, 3.6, 4.0)), k=1.6)
    d = d + .7 * bands(p)
    # A socket with a heavy lip round it.
    e = q - EYE
    ring = np.sqrt((np.sqrt(e[:, 0] ** 2 + e[:, 1] ** 2) - 2.75) ** 2 + (e[:, 2] + 1.0) ** 2) - .62
    d = join(d, ring, k=.5)
    return cut(d, rod(p, EYE + (0, 0, 1.0), EYE + (0, 0, -6), 2.42), k=.25)


def bands(p):
    """Deep lines from her crown to her teeth that part to go round the eye, and one straight down the middle."""
    x, y = np.abs(p[:, 0]), p[:, 1] - EYE[1]
    rr = np.maximum(x * x + y * y, 1)
    psi = x * (1 - np.minimum(.97, 3.1 ** 2 / rr))
    wide = 1 - .1 * np.abs(y)
    g = groove(psi / wide - .1, 2.9, .24)
    return np.maximum(g, step(.6, .3, x)) * step(3.2, 3.6, np.sqrt(rr))


def flow(p):
    e = np.sqrt((p[:, 0]) ** 2 + (p[:, 1] - EYE[1]) ** 2)
    return .10 - .62 * bands(p) - .24 * step(.9, .2, np.abs(e - 3.6)) - .15 * step(51, 48.5, p[:, 1])


def bare():
    a = np.array(MORE['bare'])
    return Part((-9, -7, -12), (9, 10, 9)).add(SKIN, lambda p: full(p + a), lambda p: flow(p + a))


def eye():
    # (In finer cubes than the rest of her.)
    p = Part((-3, -3, -3), (3, 3, 3)).add(WHITE, lambda p: ball(p, (0, 0, 0), (2.5, 2.5, 2.5)), lambda p: .16 - .34 * step(1.5, 2.5, np.hypot(p[:, 0], p[:, 1])))
    p.cell = .36
    return p


def iris():
    # A red disc with the dark coming down over the top of it, and one glint.
    disc = lambda r, d: lambda p: np.maximum(np.hypot(p[:, 0], p[:, 1]) - r, np.abs(p[:, 2]) - d)  # noqa: E731
    p = Part((-2, -2, -.6), (2, 2, .9)).add(IRIS, disc(1.42, .34), lambda p: -.12 - .30 * step(-.2, .8, p[:, 1]) - .2 * step(1.05, 1.4, np.hypot(p[:, 0], p[:, 1])))
    p.add(VOID, lambda p: np.maximum(np.hypot(p[:, 0], p[:, 1] - .1) - .52, np.abs(p[:, 2]) - .5), -.4)
    p.add(WHITE, lambda p: np.maximum(np.max(np.abs(p[:, :2] - (-.72, .72)), 1) - .2, np.abs(p[:, 2]) - .55), .6)
    p.cell = .24
    return p


def head(face=0):
    def skull(p):
        q = np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)
        x, y, z = q.T
        d = ball(p, (0, 52.6, -5.2), (6.2, 5.2, 8.0))
        d = join(d, ball(p, (0, 52.4, -11.0), (5.7, 4.3, 5.2)), k=1.6)
        # A blind brow, heavy and swept back at the ends; the snout under it.
        d = join(d, curve(q, [(0, 51.9, -15.7), (3.4, 52.2, -14.6), (6.0, 53.0, -11.0), (6.6, 54.4, -6.5)], [1.5, 1.6, 1.3, .7]), k=.7)
        d = join(d, curve(q, [(0, 49.4, -15.4), (3.2, 49.2, -14.2), (5.5, 48.8, -10.2)], [1.5, 1.45, 1.3]), k=.7)
        # Where eyes would be: only hollows.
        d = cut(d, ball(q, (4.4, 50.7, -13.6), (1.9, .8, 1.5)), k=.5)
        # Two slits for a nose.
        d = cut(d, rod(q, (.75, 50.9, -17.3), (1.15, 49.7, -17.0), .42), k=.2)
        # Cheek bones, and the muscle that shuts the jaw.
        d = join(d, curve(q, [(4.6, 49.6, -13.4), (6.6, 49.0, -9.2), (6.5, 50.4, -4)], [.9, 1.15, .9]), k=.5)
        jaw = rod(q, (6.1, 48.6, -7.0), (5.6, 42.0, -6.4), 1.7, 1.35, ((1, 0, 0), .7))
        d = np.minimum(d, jaw + .4 * lines(p))
        # The crown: ridges running back into the hair.
        return d + .55 * crown(p)

    def crown(p):
        x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
        return step(53.6, 55.0, y) * step(-16.5, -14.5, z) * groove(x + 1.1, 2.2, .24)

    def lines(p):
        x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
        return groove(z + y * .22, 1.9, .26) * step(49.4, 48.2, y) * step(-9.2, -8.6, z)

    def shade(p):
        x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
        # Lighter along the brow and down the middle, dusk round the eyeless hollows and the cheeks.
        hollow = np.exp(-(((x - 4.6) / 2.2) ** 2 + ((y - 50.9) / 1.0) ** 2 + ((z + 13) / 3) ** 2))
        return .03 - .34 * crown(p) - .26 * lines(p) - .5 * hollow - .12 * step(49, 45, y)

    def mouth(p):
        # Hollow: a palate, and a throat far back between the cheeks.
        x, y, z = p.T
        d = ball(p, (0, 46.0, -7.6), (5.5, 5.2, 7.0))
        return cut(d, ball(p, (0, 44.6, -12.4), (4.9, 3.7, 6.6)), k=.3)

    def gums(p):
        return np.min([rod(p, (a[0], 48.0, a[1]), (b[0], 48.0, b[1]), .85) for a, b in zip([ARC(t, 5.0, 5.4, -9.9) for t in np.linspace(-1.35, 1.2, 9)], [ARC(t, 5.0, 5.4, -9.9) for t in np.linspace(-1.2, 1.35, 9)])], 0)
    if face:
        # The blind half of a face that is on her until all of her is there: it splits down the middle.
        side = face
        a = np.array(FACE[side])
        half = lambda p: np.max([skull(p + a), -.01 - side * (p + a)[:, 0], front(p + a), -(skull(p + a) + 2.3)], 0)  # noqa: E731
        return Part((-10 - a[0], 46 - a[1], -20 - a[2]), (10 - a[0], 60 - a[1], 1 - a[2])).add(SKIN, half, lambda p: shade(p + a)).add(GUM, lambda p: np.maximum(half(p), skull(p + a) + .75), -.2)

    def under(p):
        """What is left of the skull without it, and what was behind it."""
        return np.maximum(skull(p), .15 - front(p))
    return (Part((-10, 38, -20), (10, 62, 7)).add(SKIN, under, shade).add(VOID, mouth, lambda p: .25 * step(-7, -12, p[:, 2])).add(GUM, gums)
            .add(TOOTH, lambda p: teeth(p, 47.6, -1, 3.7, 3.8, -9.7, 8, 2.0, .62, 1.0), -.42)
            .add(TOOTH, lambda p: teeth(p, 47.7, -1, 5.1, 5.8, -9.9, 10, 4.4, .8, 0), lambda p: -.05 - .36 * step(45.2, 47.6, p[:, 1])))


def jaw():
    def bone(p):
        q = np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)
        x, y, z = q.T
        d = curve(q, [(5.3, 45.6, -5.2), (5.4, 42.0, -6.4), (5.2, 39.3, -9.6), (3.7, 37.9, -13.6), (0, 37.5, -15.3)], [1.15, 1.35, 1.35, 1.3, 1.45])
        # The chin, split, with a point either side; cords under the tongue.
        d = join(d, ball(q, (1.7, 36.6, -14.8), (1.6, 1.4, 1.5)), k=.6)
        d = np.minimum(d, rod(q, (1.8, 36.3, -14.6), (2.0, 34.7, -14.2), .7, .25))
        d = join(d, rod(q, (4.2, 38.4, -8), (0, 38.0, -12.4), .9), k=.6)
        return d

    def floor(p):
        return np.maximum(ball(p, (0, 38.8, -9.6), (4.6, 1.3, 5.2)), 37.6 - p[:, 1])

    def gums(p):
        ts = np.linspace(-1.3, 1.3, 10)
        a = [ARC(t, 4.7, 5.2, -9.9) for t in ts]
        return np.min([rod(p, (u[0], 38.9, u[1]), (v[0], 38.9, v[1]), .8) for u, v in zip(a, a[1:])], 0)

    def tongue(p):
        d = curve(p, [(0, 40.4, -5.5), (0, 40.3, -9), (.3, 39.9, -12.2), (.7, 39.4, -14.0)], [1.5, 1.75, 1.35, .7], ((0, 1, 0), .55))
        return d + .3 * step(.45, 0, np.abs(p[:, 0]))
    return (Part((-9, 32, -20), (9, 48, -2)).add(SKIN, bone, -.06).add(VOID, floor).add(GUM, gums).add(TONGUE, tongue)
            .add(TOOTH, lambda p: teeth(p, 39.2, 1, 3.5, 3.7, -9.7, 7, 1.7, .6, 2.0), -.42)
            .add(TOOTH, lambda p: teeth(p, 39.1, 1, 4.8, 5.6, -9.9, 9, 3.8, .8, .7), lambda p: -.05 - .36 * step(41.4, 39.2, p[:, 1])))


def shoulder():
    """From the collar out to the arm: the yoke the arm hangs in."""
    return Part((-1, -6, -6), (8, 6, 7)).add(SKIN, lambda p: join(rod(p, (.5, 1.5, 1), (4.4, .6, .3), 2.6, 3.1), ball(p, (3.6, -1.6, -.6), (2.6, 3.0, 3.0)), k=1.0)   , -.08)


def upper(L):
    """The upper arm, hanging along -y from the shoulder."""
    def flesh(p):
        x, y, z = p.T
        a = np.arctan2(z, x)
        d = rod(p, (0, 0, 0), (0, -L, 0), 1.9, 1.75)
        # The cap of the shoulder, in three heads.
        cap = np.minimum(np.minimum(ball(p, (1.5, -1.4, 0), (2.9, 4.6, 2.5)), ball(p, (.4, -1.6, -2.1), (2.7, 4.2, 2.1))), ball(p, (.4, -1.4, 2.2), (2.7, 4.3, 2.1)))
        cap = cap + .4 * heads(p)
        d = join(d, ball(p, (-.2, -8.4, -1.35), (1.95, 4.3, 1.75)), k=.6)      # biceps
        d = join(d, ball(p, (.5, -8.2, 1.65), (1.9, 5.0, 1.7)), k=.5)           # triceps
        d = join(d, ball(p, (1.5, -11.6, -.3), (1.1, 3.6, 1.4)), k=.4)
        return np.minimum(d + .4 * cords(p), cap)

    def heads(p):
        return groove(np.arctan2(p[:, 2], p[:, 0] + 1.2) + .35, .7, .16) * step(1.0, -1.5, p[:, 1]) * step(-7, -5.4, p[:, 1]) * step(-.6, .4, p[:, 0])

    def cords(p):
        return groove(np.arctan2(p[:, 2], p[:, 0]) - p[:, 1] * .05, 1.05, .2) * step(-6, -8.5, p[:, 1])
    return Part((-5, -L - 2, -6), (6, 5, 6)).add(SKIN, flesh, lambda p: -.03 - .24 * np.maximum(heads(p), cords(p)) - .10 * step(-9, -L, p[:, 1]))


def fore(L):
    """The forearm: bundles of sinew wound from the elbow to a bony wrist."""
    def flesh(p):
        x, y, z = p.T
        t = np.clip(-y / L, 0, 1)
        r = np.interp(t, [0, .1, .28, .6, .88, 1], [2.0, 2.35, 2.75, 2.0, 1.4, 1.6])
        d = np.maximum(np.sqrt(x ** 2 + (z / 1.08) ** 2) - r, np.maximum(-L - .8 - y, y - 1.6))
        d = d + .5 * wound(p)
        return np.minimum(d, ball(p, (0, 0, 0), 2.35))

    def wound(p):
        t = np.clip(-p[:, 1] / L, 0, 1)
        return groove(np.arctan2(p[:, 2], p[:, 0]) + t * 1.5, 2 * np.pi / 5, .16) * step(.05, .2, t) * step(.95, .8, t)

    def bone(p):
        d = np.minimum(curve(p, [(0, -2.6, 1.7), (0, .4, 2.3), (0, 2.4, 3.3)], [.8, 1.05, .35]), ball(p, (1.3, -L + .3, .4), (.9, 1.2, .9)))
        return np.minimum(d, curve(p, [(1.9, -L * .3, 1.5), (1.6, -L * .45, 2.4), (1.4, -L * .42, 3.5)], [.8, .65, .25]))
    return Part((-4, -L - 2, -5), (5, 4, 6)).add(SKIN, flesh, lambda p: -.10 - .26 * wound(p) - .12 * step(-L * .3, -L, p[:, 1])).add(BONE, bone, .02)


ROOTS = np.array([(-1.9, 1, -4), (-.6, 1, -4), (.6, 1, -4), (1.9, 1, -4)], float)


def palm():
    """In the hand's own place: the wrist at 0, the fingers' roots at ROOTS, the thumb at (-2, 1, -2.2)."""
    def flesh(p):
        d = join(ball(p, (0, .2, -.2), (1.8, 1.5, 1.7)), ball(p, (0, .4, -2.5), (2.6, 1.35, 2.3)), k=.8)
        d = join(d, rod(p, (-.8, 0, -.8), (-2.0, .9, -2.2), 1.1, 1.0), k=.6)
        return cut(d, ball(p, (0, -1.4, -2.6), (1.4, .8, 1.5)), k=.4)

    def cords(p):
        return np.min([np.minimum(rod(p, (r[0] * .45, 1.0, -.2), (r[0], 1.6, -3.7), .42, .5), ball(p, r + (0, .25, 0), .95)) for r in ROOTS], 0)
    return Part((-4.5, -3, -6.5), (4.5, 4, 3)).add(SKIN, flesh, -.40).add(BONE, cords, -.30)


def digit(L, r, end, last=False):
    """One bone of a finger, along -y; the last is a claw, bent toward the palm."""
    if last:
        def claw(p):
            return curve(p, [(0, .3, 0), (0, -L * .45, -.12), (0, -L, .55)], [r, r * .85, .18], ((1, 0, 0), .8))
        return Part((-2, -L - 1, -2), (2, 2, 2)).add(CLAW, claw, lambda p: -.62 + .25 * step(-L * .5, -L, p[:, 1]))

    def flesh(p):
        d = np.minimum(rod(p, (0, 0, 0), (0, -L, 0), r * .82, end * .82), ball(p, (0, 0, .05), r * 1.18))
        return d
    # (Dusk creeps up them from the claws.)
    return Part((-2, -L - 1, -2), (2, 2, 2)).add(SKIN, flesh, lambda p: (-.30 if r > .8 else -.46) - .26 * np.clip(-p[:, 1] / L, 0, 1))


def lock(L, r0, r1, k, i):
    """A length of a lock of hair, along -y: flat, in strands, paler at the root and dark at the end."""
    def strand(p):
        x, y, z = p.T
        d = rod(p, (0, .4, 0), (0, -L, 0), r0, r1, ((0, 0, 1), .62))
        return d + .4 * combed(p)

    def combed(p):
        return groove(p[:, 0] + .3 * np.sin(p[:, 1] * .4 + i) + .55, 1.1, .2)
    return Part((-3, -L - 1.5, -3), (3, 2.5, 3)).add(HAIR, strand, lambda p: .16 - .135 * (k + np.clip(-p[:, 1] / L, 0, 1)) - (.13 if i % 2 else 0) - .2 * combed(p))


def tress(L, r0, r1, k):
    """A length of her mane, along -y: round, wet and heavy, with one deep line down it."""
    line = lambda p: groove(np.arctan2(p[:, 2], p[:, 0]) + p[:, 1] * .1 + .4, 2 * np.pi / 3, .13)  # noqa: E731
    return Part((-r0 - 1, -L - r1 - 1, -r0 - 1), (r0 + 1, r0 + 1, r0 + 1)).add(SKIN, lambda p: rod(p, (0, 0, 0), (0, -L, 0), r0, r1) + .5 * line(p), lambda p: (-.20, -.04, .02, .05)[k] + .12 * np.clip(-p[:, 1] / L, 0, 1) * (k == 0) - .42 * line(p))


def coil(i, L, r0, r1):
    """A length of the tail, along -y; its belly (-z) is ringed with plates, its back has a crest."""
    def flesh(p):
        x, y, z = p.T
        d = rod(p, (0, 0, 0), (0, -L, 0), r0, r1)
        return d + min(.4, r0 * .16) * sinew(p)

    def sinew(p):
        return groove(np.arctan2(p[:, 2], p[:, 0]) + p[:, 1] * .16, 2 * np.pi / 7, .2) * step(-r0 * .5, 0, p[:, 2]) * (r0 > 1.5)

    def plates(p):
        x, y, z = p.T
        d = rod(p, (0, 0, -.28), (0, -L, -.28), r0, r1)
        d = d + .4 * rings(p)
        return np.maximum(d, z + r0 * .42 + np.abs(x) * .18)

    def rings(p):
        return groove(p[:, 1] - np.abs(p[:, 0]) * .25, max(1.65, r0 * .62), .22)

    def crest(p):
        n = max(1, int(round(L / 2.6)))
        r = lambda t: r0 + (r1 - r0) * t
        return np.min([rod(p, (0, -L * t, r(t) * .8), (0, -L * t - r(t) * .35, r(t) * 1.5), r(t) * .32 + .2, .22) for t in (np.arange(n) + .5) / n], 0)
    pt = Part((-r0 - 1.5, -L - r1 - 1, -r0 - 1.5), (r0 + 1.5, r0 + 1, r0 * 1.8 + 1.5))
    return pt.add(SKIN, flesh, lambda p: -.12 - .035 * i - .22 * sinew(p)).add(BONE, plates, lambda p: -.02 - .035 * i - .3 * rings(p)).add(BONE, crest, -.035 * i)


def grain(v, s=1):
    a = (v[:, 0] * 374761393 + v[:, 1] * 668265263 + v[:, 2] * 1274126177 + s * 97) & 0xFFFFFFFF
    a = ((a ^ (a >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((a ^ (a >> 16)) & 0xFFFF) / 65535


def blur(a, n):
    """How full it is round about, n cubes each way."""
    a = np.pad(a.astype(float), n + 1)
    for ax in range(3):
        c = np.cumsum(a, ax)
        c = np.moveaxis(c, ax, 0)
        b = np.zeros_like(c)
        b[n + 1:-n] = (c[2 * n + 1:] - c[:-2 * n - 1]) / (2 * n + 1)
        a = np.moveaxis(b, 0, ax)
    return a[n + 1:-n - 1, n + 1:-n - 1, n + 1:-n - 1]


def carve(part, seed, R):
    """Every side that shows: (cube, direction, colour, 0, None), in cubes of the part's own space."""
    lo, hi = np.floor(part.lo / part.cell).astype(int) - 2, np.ceil(part.hi / part.cell).astype(int) + 2
    size = hi - lo
    g = np.stack(np.meshgrid(*[np.arange(a, b) for a, b in zip(lo, hi)], indexing='ij'), -1).reshape(-1, 3)
    p = (g + .5) * part.cell
    what, tone = np.full(len(g), -1), np.zeros(len(g))
    for kind, form, t in part.forms:
        inside = form(p) < 0
        what[inside] = kind
        tone[inside] = 0 if t is None else t(p[inside]) if callable(t) else t
    solid = (what >= 0).reshape(size)
    for ax in range(3):
        np.moveaxis(solid, ax, 0)[[0, -1]] = False
    near, far = blur(solid, 2), blur(solid, 4)
    # Blotches, a few cubes across.
    soft = blur(grain(g, seed).reshape(size), 2)
    soft = np.clip((soft - .5) * 9, -1, 1)
    out = []
    for d, n in enumerate(V.DIRS):
        seen = solid & ~np.roll(solid, tuple(-n), (0, 1, 2))
        q = np.argwhere(seen)
        if not len(q):
            continue
        i = np.ravel_multi_index(q.T, size)
        o = tuple((q + n).T)
        # (The game draws her with no light of its own: what light there is on her is in the paint, from above and before her.)
        w3 = R @ n
        light = .13 * w3[1] - .07 * w3[2] - .05 * abs(w3[0])
        shade = .60 + light - .9 * (near[o] - .36) - 1.0 * (far[o] - .36) + tone[i] + .045 * soft[tuple(q.T)] + .03 * (grain(g[i], seed + 1) - .5)
        k = np.clip(shade * 7, 0, 7)
        for v, a, w in zip(g[i], k, what[i]):
            # In whole steps, near enough: a ramp of paints and not an airbrush.
            b = round(a * 2) / 2
            f = int(min(6, b))
            c = RAMPS[w][f] + (RAMPS[w][f + 1] - RAMPS[w][f]) * (b - f)
            out.append((tuple(int(e) for e in v), d, tuple(c), 0, None))
    return out


def along(a, b, flip=1):
    """A frame that hangs from a toward b: -y down it, x outward (to the side she has it on)."""
    y = a - b
    y = y / np.linalg.norm(y)
    x = np.array([1.0, 0, 0])
    if abs(y[0]) > .9:
        x = np.array([0, 0, 1.0])
    x = x - y * (x @ y)
    x /= np.linalg.norm(x)
    return np.stack([x, y, np.cross(x, y)], 1)


def mirror(part):
    out = Part((-part.hi[0], *part.lo[1:]), (-part.lo[0], *part.hi[1:]))
    turned = lambda f: (lambda p: f(p * (-1, 1, 1)))
    out.forms = [(k, turned(f), turned(t) if callable(t) else t) for k, f, t in part.forms]
    return out


def sculpt(at):
    """{bone: (part, frame, where it is hung)}: with no frame the part is in the model's own space."""
    out = {'body': (trunk(), None, None), 'spine': (ribs(True), None, None), 'chest': (ribs(False), None, None), 'neck': (neck(), None, None), 'head': (head(), None, None), 'jaw': (jaw(), None, None)}
    same = np.eye(3)
    for name, part in (('bare', bare()), ('eye', eye()), ('iris', iris()), ('left_face', head(1)), ('right_face', head(-1))):
        out[name] = (part, same, np.array(MORE[name]))
    for s, m in (('right', -1), ('left', 1)):
        side = (lambda q: q) if m > 0 else mirror
        J = lambda n: at[s + '_' + n]
        limb = lambda name, part, a, b: out.__setitem__(s + '_' + name, (side(part), along(a, b), a))
        out[s + '_shoulder'] = (side(shoulder()), same, J('shoulder'))
        limb('upper_arm', upper(np.linalg.norm(J('upper_arm') - J('forearm'))), J('upper_arm'), J('forearm'))
        limb('forearm', fore(np.linalg.norm(J('forearm') - J('hand'))), J('forearm'), J('hand'))
        out[s + '_hand'] = (side(palm()), same, J('hand'))
        for i in range(1, 5):
            f, k, c = J('finger_%d' % i), J('knuckle_%d' % i), J('claw_%d' % i)
            limb('finger_%d' % i, digit(np.linalg.norm(f - k), .85, .75), f, k)
            limb('knuckle_%d' % i, digit(np.linalg.norm(k - c), .78, .62), k, c)
            limb('claw_%d' % i, digit(4.2 - .4 * (i % 2), .72, 0, True), c, c + (0, -1, -.12))
        t, c = J('thumb'), J('thumb_claw')
        limb('thumb', digit(np.linalg.norm(t - c), .95, .75), t, c)
        limb('thumb_claw', digit(3.4, .74, 0, True), c, c + (-.1 * m, -1, -.35))
        for i in range(CURLS):
            js, r = curl(m, i), [2.0, 2.45, 2.15, 1.8, 1.25]
            for k in range(4):
                limb('mane_%d%s' % (i, '_%d' % k if k else ''), tress(np.linalg.norm(js[k + 1] - js[k]), r[k] * (1 - .04 * i), r[k + 1] * (1 - .04 * i), k), js[k], js[k + 1])
        for i in range(5):
            js = [J('crest_%d' % i)] + [J('strand_%d_%d' % (i, k)) for k in range(1, 5)]
            js.append(js[-1] + (m * .4, -7.5 - (i * 7) % 4, .7))
            r = [.95, 1.35, 1.45, 1.3, 1.0, .3]
            for k in range(5):
                limb('crest_%d' % i if k == 0 else 'strand_%d_%d' % (i, k), lock(np.linalg.norm(js[k] - js[k + 1]), r[k] * (1 - .04 * i), r[k + 1] * (1 - .04 * i), k, i), js[k], js[k + 1])
    js = [at['tail_%d' % i] for i in range(12)]
    js.append(js[-1] * 2 - js[-2] + (0, 1.5, 0))
    r = [4.7, 4.2, 3.75, 3.4, 3.05, 2.7, 2.35, 2.0, 1.7, 1.4, 1.1, .8, .25]
    for i in range(12):
        # (Its belly toward the front as far down as it hangs, then down on the ground.)
        y = js[i] - js[i + 1]
        y = y / np.linalg.norm(y)
        front = np.array([0, 0, -1.0]) if i < 4 else np.array([0, -1.0, 0])
        z = -(front - y * (front @ y))
        z /= np.linalg.norm(z)
        L = np.linalg.norm(js[i] - js[i + 1])
        out['tail_%d' % i] = (coil(i, L, r[i], r[i + 1]), np.stack([np.cross(y, z), y, z], 1), js[i])
    return out


def model(src):
    at = {}

    def pivots(g):
        at[g['name']] = np.array(g['origin'], float)
        for c in g['children']:
            if isinstance(c, dict):
                pivots(c)
    for g in src['outliner']:
        pivots(g)

    def grow(g):
        if g['name'] == 'head':
            bone = lambda n, *c, at=None: dict(name=n, origin=[round(float(v), 3) for v in (MORE[n] if at is None else at)], rotation=[0, 0, 0], uuid='rika-' + n, children=list(c))  # noqa: E731
            g['children'] += [bone('bare', bone('eye', bone('iris'))), bone('left_face'), bone('right_face')]
            for s, m in (('right', -1), ('left', 1)):
                for i in range(CURLS):
                    n, js = '%s_mane_%d' % (s, i), curl(m, i)
                    g['children'].append(bone(n, bone(n + '_1', bone(n + '_2', bone(n + '_3', at=js[3]), at=js[2]), at=js[1]), at=js[0]))
        for c in g['children']:
            if isinstance(c, dict):
                grow(c)
    for g in src['outliner']:
        grow(g)
    parts, sheet, faces = sculpt(at), V.Sheet(SIZE, turn=False), []
    count = {}

    def walk(g):
        out = {k: v for k, v in g.items() if k != 'children'}
        out['children'] = []
        name = g['name']
        if name in parts:
            part, R, o = parts[name]
            # (Neighbours on one grid would lie in the same planes and flicker where they overlap.)
            nudge = np.array([.0, .0, .0]) if R is not None else np.array([.013, .017, .011]) * (['body', 'spine', 'chest', 'neck', 'head', 'jaw'].index(name) + 1)
            base = (np.zeros(3) if o is None else o) + nudge
            n = 0
            for d, _, k, a, b, w, h, cells in V.merge(carve(part, SEEDS[name] if name in SEEDS else (len(count) - sum(k in SEEDS for k in count)) * 7 + 3, np.eye(3) if R is None else R)):
                ax = d // 2
                if ax == 0:
                    # (Its texture lies along z, up y.)
                    cells = [cells[j * w + i] for i in range(w) for j in range(h)]
                    lo, hi = (k + (d == 0), a, b), (k + (d == 0), a + w, b + h)
                    i = sheet.add(h, w, cells)
                else:
                    u, v = [e for e in range(3) if e != ax]
                    lo, hi = [0] * 3, [0] * 3
                    lo[ax] = hi[ax] = k + (d % 2 == 0)
                    lo[u], hi[u], lo[v], hi[v] = a, a + w, b, b + h
                    i = sheet.add(w, h, cells)
                faces.append((d, np.array(lo) * part.cell + base, np.array(hi) * part.cell + base, i, R, o))
                out['children'].append('v%d' % (len(faces) - 1))
                n += 1
            count[name] = n
        out['children'] += [walk(c) for c in g['children'] if isinstance(c, dict)]
        return out
    outliner = [walk(g) for g in src['outliner'] if isinstance(g, dict)]
    rgb, _ = sheet.pack()
    elements = []
    for n, (d, lo, hi, i, R, o) in enumerate(faces):
        x, y, _ = sheet.at[i]
        w, h, _ = sheet.rects[i]
        # Which way the picture runs on each side, as Blockbench reads it.
        e = .03
        u, v = (x + e, x + w - e), (y + e, y + h - e)
        back, down = FACES[d] in ('east', 'north'), FACES[d] != 'up'
        uv = [u[1] if back else u[0], v[1] if down else v[0], u[0] if back else u[1], v[0] if down else v[1]]
        el = {'uuid': 'v%d' % n, 'from': [round(float(k), 3) for k in lo], 'to': [round(float(k), 3) for k in hi], 'faces': {FACES[d]: {'uv': [round(k, 2) for k in uv]}}}
        if R is not None and not np.allclose(R, np.eye(3)):
            el['origin'] = [round(float(k), 3) for k in o]
            el['rotation'] = [round(k, 3) for k in angles(R)]
        elements.append(el)
    return dict(meta=src['meta'], name='rika_voxel', resolution=dict(width=SIZE, height=SIZE), elements=elements, outliner=outliner), rgb, sheet.used, count


if __name__ == '__main__':
    src = json.load(open(os.path.join(ASSETS, 'models/bb/rika.bbmodel')))
    m, rgb, used, count = model(src)
    f = os.path.join(ASSETS, 'models/bb/rika_voxel.bbmodel')
    json.dump(m, open(f, 'w'), separators=(',', ':'))
    rgb.save(os.path.join(ASSETS, 'textures/entity/rika_voxel.png'), optimize=True)
    print(len(m['elements']), 'faces', used, 'rows used', os.path.getsize(f), 'bytes')
    print(sorted(count.items(), key=lambda t: -t[1])[:14])
