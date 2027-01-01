#!/usr/bin/env python3
"""A Fly Head, the smallest curse there is: a head that has grown wings. Sculpted with the Finger Bearer's tools, in far bigger cubes, because
they come by the dozen.

Two round eyes too big for it, with next to nothing in them; clenched teeth; a plated back going on into a stub of an abdomen; six legs
that only hang there; two pairs of wings. What the wings look like when they are going too fast to see is a piece of its own ("blur").
Run: python3 -B tools/voxel_fly_head.py
     python3 -B tools/voxel_fly_head.py --sheet OUT.png [yaws]      (to look at it without the game; writes nothing else)
"""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_finger_bearer as FB  # noqa: E402
import voxel_rika as R  # noqa: E402
from gen_bullet_train import ASSETS  # noqa: E402
from voxel_finger_bearer import over, sym  # noqa: E402
from voxel_rika import Part, ball, curve, join, rod, step  # noqa: E402

NAME, SIZE, CUBE = 'fly_head', 256, .5
HIDE, BACK, EYE, RING, PUPIL, TOOTH, VOID, WING, VEIN = range(9)
RAMPS = {k: np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in v.split()], float) for k, v in {
    HIDE: '1e0c1c 3a1834 622c56 8d4679 b2669a cd8bb4 e3b2cd f5dbe8',
    BACK: '0c0916 18122a 281f44 3c3064 554682 7462a2 9888c0 c4b8de',
    EYE: '6b5f34 94874c b8ac6c d5cb92 e8e1b4 f3eed0 faf7e6 ffffff',
    RING: '240308 3d060c 5e0a12 84101a a81c22 c83a32 dd6a55 efa08a',
    PUPIL: '050204 080306 0c0509 11070c 170a10 1e0e15 26131b 301922',
    TOOTH: '3a2f1a 625232 8e7a4e b4a170 d0c092 e4d8b2 f2ead0 fdfaee',
    VOID: '0a0206 10040a 17060f 1f0914 290d1b 341223 41182d 501f38',
    WING: '4a5468 68748a 8894a8 a6b2c2 c0cad6 d6dee6 e8eef2 fafcfd',
    VEIN: '1e1a30 2e2846 423a60 584e7c 706698 8c82b2 aca4ca d0cae2'}.items()}
EYES = np.array((2.3, 1.45, -2.5))
LIP = -2.05


def skull(p):
    """Wider than it is high, and heavy over the eyes."""
    q = sym(p)
    d = ball(p, (0, 0, 0), (4.3, 3.8, 4.0))
    d = join(d, ball(q, (2.2, 2.6, -1.9), (2.0, 1.1, 1.7)), k=.8)
    # (Its mouth is hollow: the teeth stand in it.)
    return np.maximum(d, -np.maximum(mouth(p), -ball(p, (0, 0, 0), (3.3, 2.9, 3.0))))


def mouth(p):
    """Straight across and down at the ends: it isn't pleased with anything."""
    line = LIP - .10 * p[:, 0] ** 2 * .55
    return np.max([np.abs(p[:, 1] - line) - .8, np.abs(p[:, 0]) - 3.0, p[:, 2] + 1.2], 0)


def body():
    def plates(p):
        # (Three of them, over its back from one ear to the other, each standing out over the next.)
        return np.max([ball(p, (0, 0, 0), (4.55, 4.1, 4.3)), .2 - p[:, 2] - .25 * p[:, 1], -1.2 - p[:, 1]], 0)

    def crest(p):
        return np.min([ball(p, (0, 4.0 - .25 * i * i, -1.6 + 1.7 * i), (.5, .9, .6)) for i in range(3)], 0)
    q = Part((-6, -6, -6), (6, 6, 6))
    q.add(HIDE, skull, lambda p: .02 - .22 * step(-1.2, -3.6, p[:, 1]) + .05 * np.sin(p[:, 0] * 2.1 + p[:, 1] * 1.3) * np.sin(p[:, 2] * 1.7))
    q.add(HIDE, lambda p: np.maximum(skull(p), ball(sym(p), EYES, 2.45)), -.34)                     # the sockets
    q.add(BACK, plates, lambda p: .04 - .34 * step(.30, .0, ((p[:, 2] - .4) / 1.7) % 1))
    q.add(BACK, crest, .16)
    return q.add(VOID, lambda p: np.max([skull(p), mouth(p) - .3, ball(p, (0, 0, 0), (3.8, 3.3, 3.4))], 0), -.3)


def teeth(up):
    def row(p):
        x = np.abs(p[:, 0])
        line = LIP - .055 * p[:, 0] ** 2
        gap = ((x + .75) % 1.5) > .99
        deep = ball(p, (0, 0, 0), (4.1, 3.7, 3.75))
        y = p[:, 1] - line
        d = np.max([deep, x - 2.95, p[:, 2] + 1.0, (-y + .02 if up else y + .02), (y - 1.0 if up else -y - 1.0), ball(p, (0, 0, 0), (3.3, 3.0, 3.0)) * -1], 0)
        return np.where(gap, 9.0, d)
    return Part((-4, -5, -5), (4, 2, 1)).add(TOOTH, row, lambda p: .06 - .10 * step(1.5, 3, np.abs(p[:, 0])))


def jaw():
    def lip(p):
        line = LIP - .055 * p[:, 0] ** 2
        return np.max([ball(p, (0, -.4, 0), (4.0, 3.9, 4.35)), p[:, 1] - line + .95, p[:, 2] + .6, np.abs(p[:, 0]) - 3.4], 0)
    return Part((-5, -6, -6), (5, 2, 2)).add(HIDE, lip, lambda p: .04 + .05 * np.sin(p[:, 0] * 3))


def eye():
    b = lambda p: ball(p, (0, 0, 0), 2.05)  # noqa: E731

    def disc(r):
        return lambda p: np.max([b(p), np.hypot(p[:, 0], p[:, 1]) - r, p[:, 2] + .8], 0)
    return Part((-3, -3, -3), (3, 3, 3)).add(EYE, b, .10).add(RING, disc(.98), .05).add(PUPIL, disc(.55))


def lid(m):
    """Heavy, and lower toward the middle: it is always cross about something."""
    return Part((-3, -3, -3), (3, 3, 3)).add(HIDE, lambda p: np.max([ball(p, (0, 0, 0), 2.5), -ball(p, (0, 0, 0), 2.0), .95 + .42 * m * p[:, 0] - p[:, 1], p[:, 2] - 1], 0), lambda p: -.02 - .26 * step(1.4, .8, p[:, 1] - .42 * m * p[:, 0]))


def ring(r, last):
    def form(p):
        d = ball(p, (0, 0, r * .7), (r, r * .9, r * 1.15))
        return over(d, rod(p, (0, 0, r * 1.5), (0, -.5, r * 1.5 + 1.6), .6, .2)) if last else d
    return Part((-3, -3, -2), (3, 3, 6)).add(BACK, form, lambda p: .04 - .34 * step(.45, .1, (p[:, 2] / 1.1) % 1))


def leg(k):
    return Part((-2, -5, -2), (4, 1, 2)).add(BACK, lambda p: curve(p, [(.25, .2, .25), (1.35, -.9, .25), (.85, -2.3 - k, .25), (1.3, -2.9 - k, .25)], [.5, .42, .36, .34]), .12)


def feeler():
    return Part((-2, -1, -4), (3, 5, 2)).add(BACK, lambda p: curve(p, [(.25, 0, .25), (.7, 1.9, -.2), (1.3, 2.7, -1.5)], [.36, .34, .40]), .14)


def outline(x, z, L, w):
    f = np.clip(x / L, 0, 1)
    fore, aft = w * .34 * np.sin(np.clip(f * 1.02 + .05, 0, 1) * math.pi) ** .6, w * .70 * np.sin(np.clip(f * .96 + .05, 0, 1) * math.pi) ** .8
    rag = .55 * (np.sin(x * 2.9) > .72) * step(L * .4, L * .7, x)
    return np.max([-z - fore, z - aft + rag, x - L, -x], 0), (z + fore) / np.maximum(fore + aft, .3)


def wing(L, w):
    """One cube thick, out to its side from where it turns."""
    def sheet(p):
        return np.maximum(outline(p[:, 0], p[:, 2], L, w)[0], np.abs(p[:, 1] - .25) - .25)

    def veins(p):
        d, s = outline(p[:, 0], p[:, 2], L, w)
        line = (np.abs(p[:, 2] + .25) < .26) | (np.abs((s * 3.2 + p[:, 0] * .12) % 1 - .5) < .10) & (p[:, 0] > 1.2) | (p[:, 0] < .9)
        return np.where(line, sheet(p), 9.0)
    return Part((-.5, -.5, -w), (L + .5, 1, w)).add(WING, sheet, lambda p: .12 * np.sin(p[:, 0] * 1.1)).add(VEIN, veins)


def blur(L, lo, hi, seed):
    """Where a wing has been in the time it takes to look: strokes of it, each as long as it lasts."""
    def form(p):
        r, a = np.hypot(p[:, 0], p[:, 1]), np.degrees(np.arctan2(p[:, 1], p[:, 0]))
        k = np.floor(r / .5).astype(int)
        h = np.random.RandomState(seed).rand(64, 2)[np.clip(k, 0, 63)]
        a0, a1 = lo + (hi - lo) * .42 * h[:, 0], hi - (hi - lo) * .42 * h[:, 1]
        on = (a > a0) & (a < a1) & (k % 3 != 1) & (r > 2.4) & (r < L)
        return np.where(on, np.abs(p[:, 2] - .25) - .25, 9.0)
    return Part((-1, -L, -.5), (L + 1, L, 1)).add(WING, form, lambda p: .25 * step(2, L, np.hypot(p[:, 0], p[:, 1])))


MID = np.array((0, 8.0, 0))


def sculpt():
    bones, parts, same = {'root': ((0, 0, 0), (0, 0, 0), None)}, {}, np.eye(3)

    def bone(n, at, up, rest=(0, 0, 0), part=None):
        bones[n] = (tuple(float(v) for v in at), tuple(rest), up)
        if part is not None:
            part.cell = CUBE
            parts[n] = (part, same, np.array(at, float))
    bone('body', MID, 'root', part=body())
    bone('teeth', MID, 'body', part=teeth(True))
    hinge = np.array((0, -1.5, .5))
    bone('jaw', MID + hinge, 'body', part=FB._moved(jaw(), -hinge))
    bone('teeth_low', MID + hinge, 'jaw', part=FB._moved(teeth(False), -hinge))
    bone('tail_1', MID + (0, -.6, 3.2), 'body', (28, 0, 0), ring(2.3, False))
    bone('tail_2', MID + (0, -.6, 6.0), 'tail_1', (24, 0, 0), ring(1.6, True))
    for s, m in (('left', 1), ('right', -1)):
        put = (lambda q: q) if m > 0 else FB._mirror
        side = np.array((m, 1, 1))
        bone('eye_' + s, MID + EYES * side, 'body', part=eye())
        bone('lid_' + s, MID + EYES * side, 'body', part=lid(m))
        bone('feeler_' + s, MID + np.array((1.0, 3.3, -2.0)) * side, 'body', part=put(feeler()))
        for i in range(3):
            bone('leg_%s_%d' % (s, i + 1), MID + np.array((1.7, -2.9 + .1 * i, -1.5 + 1.5 * i)) * side, 'body', (0, (28, 0, -28)[i] * m, 0), put(leg(.3 * i)))
        for n, at, L, w, rest in (('wing', (1.9, 3.0, .9), 9.0, 5.0, (0, -14, 26)), ('wing_low', (2.1, 2.2, 2.2), 6.5, 4.0, (0, -34, 4))):
            bone('%s_%s' % (n, s), MID + np.array(at) * side, 'body', (rest[0], rest[1] * m, rest[2] * m), put(wing(L, w)))
        for n, at, L, lo, hi in (('blur', (1.9, 3.0, 1.2), 9.0, -30, 72), ('blur_low', (2.1, 2.2, 2.4), 6.5, -50, 40)):
            bone('%s_%s' % (n, s), MID + np.array(at) * side, 'body', (0, -12 * m, 0), put(blur(L, lo, hi, 3 if n == 'blur' else 8)))
    return bones, parts


def model():
    R.RAMPS = RAMPS
    FB.sculpt, FB.SIZE, FB.NAME, FB.CELL = sculpt, SIZE, NAME, CUBE
    return FB.model()


if __name__ == '__main__':
    m, rgb, used, count = model()
    print(len(m['elements']), 'faces', used, 'rows used', count)
    if len(sys.argv) > 1 and sys.argv[1] == '--sheet':
        yaws = [int(v) for v in sys.argv[3].split(',')] if len(sys.argv) > 3 else (0, -40, -90, 180)
        none = {'scale': (.001, .001, .001)}
        off, on = {b: none for b in ('blur_left', 'blur_right', 'blur_low_left', 'blur_low_right')}, {b: none for b in ('wing_low_left', 'wing_low_right')}
        FB.CELL = .36
        FB.picture(m, rgb, sys.argv[2], [off, on], yaws, zoom=24.0, cell=560)
    else:
        f = os.path.join(ASSETS, 'models/bb/%s.bbmodel' % NAME)
        json.dump(m, open(f, 'w'), separators=(',', ':'))
        rgb.save(os.path.join(ASSETS, 'textures/entity/%s.png' % NAME), optimize=True)
        print(os.path.getsize(f), 'bytes')
