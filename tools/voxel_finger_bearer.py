#!/usr/bin/env python3
"""The Finger Bearer sculpted in small cubes (docs/FINGER_BEARER.md), with the tools Rika was made with (tools/voxel_rika.py).

As the show has it: tall, white and corded; a bare tapering head with four strings of dark swellings down it and eyes sitting in
them; a mouth of great flat teeth; fingers and toes red to the knuckle; a dark ring in its breastbone, and the finger behind that.
It keeps the names of the old model's joints, so "The King Takes Over" can have it; what is new hangs on those.
Run: python3 -B tools/voxel_finger_bearer.py
     python3 -B tools/voxel_finger_bearer.py --sheet OUT.png [clip times [yaws]]    (to look at it without the game; writes nothing else)
"""
import json
import math
import os
import sys

import numpy as np
from scipy.interpolate import PchipInterpolator

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_rika as R  # noqa: E402
import voxel_train as V  # noqa: E402
from voxel_rika import Part, ball, curve, cut, groove, join, rod, step  # noqa: E402
from gen_bullet_train import ASSETS  # noqa: E402

CELL, SIZE, NAME = .19, 512, 'finger_bearer_voxel'
FINE = .125         # its head and hands
SKIN, NAVY, BLOOD, OLIVE, PINK, CLOTH, TOOTH, GUM, VOID, WHITE, IRIS, FLESH = range(12)
R.RAMPS = {k: np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in v.split()], float) for k, v in {
    SKIN: '1d2930 3a4c54 5f767d 8aa0a4 aebfc0 cad7d5 e0e9e5 f3f8f3',
    NAVY: '04060d 090e1c 10192f 1a2644 27375c 3a4e77 5b729a 92a7c5',
    BLOOD: '1c0204 36040a 560810 760d16 95151f b0222a c83e3c e07565',
    OLIVE: '17150a 2e2a0f 4a4416 6a611f 8b7f2a a89b3a c4b658 ddd088',
    PINK: '6e1a20 96282e b8484a cf7c78 dfaca6 ead0ca f1e2dd f8f0ec',
    CLOTH: '050506 0a0a0c 101114 181a1e 212429 2d3137 3d424a 545b64',
    TOOTH: '23272a 474d50 737a7a 9da4a1 bfc4be d8dbd3 eaece5 f8f9f5',
    GUM: '16040a 2a0810 420e18 5c1621 75222b 8d353a a5504f bd706a',
    VOID: '030203 060405 0a0608 0f090b 150d10 1c1216 25181d 2f2026',
    WHITE: '555c60 7f878a a6adae c6cbca dde0de edefec f7f8f5 ffffff',
    IRIS: '050302 0b0604 150c07 24150c 352013 4a2e1c 664229 8a5f3f',
    FLESH: '2a100e 47201b 683229 8a4a3a a8654f c08169 d6a188 e8c1aa'}.items()}

HIPS, TOP = 1.2, .85       # how much higher its hips and its head are than the numbers in their own pieces say
AT = {'root': (0, 0, 0), 'body': (0, 18.4, .3), 'torso': (0, 20.2, .4), 'neck': (0, 27.85, .3), 'head': (0, 30.55, .15), 'jaw': (0, 30.8, -.30),
      'arm_left': (3.5, 27.0, .3), 'forearm_left': (4.5, 21.3, .5), 'hand_left': (5.0, 15.9, -.1), 'leg_left': (1.75, 17.6, .3), 'shin_left': (2.1, 9.5, .15)}
REST = {'torso': (-5, 0, 0), 'head': (4, 0, 0), 'arm_left': (6, 0, 7), 'forearm_left': (12, 0, -4), 'leg_left': (-3, -5, 3), 'shin_left': (5, 0, -2), 'hand_left': (0, 78, 0)}


def slim(part, k, tall=1.0):
    """Thinner, and longer."""
    out, by = Part(tuple(part.lo * (1, tall, 1)), tuple(part.hi * (1, tall, 1))), np.array([1 / k, 1 / tall, 1 / k])
    thin = lambda f: (lambda p: f(p * by) * k)  # noqa: E731
    same = lambda t: (lambda p: t(p * by))  # noqa: E731
    out.forms = [(c, thin(f), same(t) if callable(t) else t) for c, f, t in part.forms]
    out.cell = part.cell
    return out


# Two in each of the inner stripes: the upper ones stand up off the top of its head. Where, and how large.
EYES = [((.72, 33.22, -1.20), .33), ((-.72, 33.22, -1.20), .33), ((.74, 32.36, -1.72), .24), ((-.74, 32.36, -1.72), .24)]
ORB = (0, 26.3, -2.3)
def sym(p):
    return np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1)


def noise(p, f, s=0):
    """A slow, lumpy wander, from -1 to 1."""
    a = p * f + s
    return (np.sin(a[:, 0] * 1.7 + np.sin(a[:, 1] * 1.3)) + np.sin(a[:, 1] * 1.9 + np.sin(a[:, 2] * 1.1 + 2)) + np.sin(a[:, 2] * 1.6 + np.sin(a[:, 0] * 1.5 + 4))) / 3


def over(*ds):
    """One muscle laid against the next: a hard line between them."""
    return join(*ds, k=.16)


def ink(form, much=.55, h=.2, wide=.36):
    """Dark in the lines where one muscle meets another, as it is drawn (where the form turns in on itself)."""
    def tone(p):
        bend = -6 * form(p)
        for ax in np.eye(3) * h:
            bend = bend + form(p + ax) + form(p - ax)
        far = -6 * form(p)
        for ax in np.eye(3) * h * 2.6:
            far = far + form(p + ax) + form(p - ax)
        return -much * step(.25, 1.0, -bend / h) + .10 * step(.1, .8, bend / h) - wide * step(.10, .34, -far / h)
    return tone


# ---- The trunk. ----

TALL = 1.16     # its chest, drawn out upward from the hips


def torso():
    def drawn(p):
        y = p[:, 1]
        return np.stack([p[:, 0], np.where(y > 18 + HIPS, 18 + (y - 18 - HIPS) / TALL, y - HIPS), p[:, 2]], 1)

    def body(p):
        q = sym(p)
        d = join(ball(p, (0, 23.0, .4), (3.0, 3.4, 2.15)), rod(p, (0, 18.0, .35), (0, 20.4, .4), 1.95, 2.0), k=1.0)
        d = join(d, rod(p, (0, 25.2, .45), (0, 26.6, .3), 1.42, 1.2), k=.6)                                   # its neck
        d = over(d, curve(q, [(2.5, 24.8, 1.0), (2.7, 22.9, .9), (1.95, 20.0, .6)], [.9, .95, .4]))            # the wings of its back
        # Its chest: two plates with a hard lower edge, drawn in to the ring.
        plate = join(ball(q, (1.55, 24.35, -1.15), (1.7, 1.15, 1.1)), ball(q, (2.55, 24.55, -.85), (1.05, .9, .95)), k=.4)
        d = over(d, plate + .03 * fan(q))
        d = over(d, curve(q, [(.8, 26.8, .6), (1.4, 25.9, .7), (3.4, 25.2, .5)], [.42, .62, .5]))              # neck to shoulder
        d = over(d, curve(q, [(.28, 25.5, -1.3), (.5, 26.2, -.9)], [.27, .2]))                              # the two cords of its throat
        d = over(d, curve(q, [(.45, 25.5, -1.5), (1.9, 25.72, -1.15), (3.3, 25.6, .1)], [.28, .27, .3]))        # collar bones
        # Down the front: two small, two long, and two that run away under the cloth.
        d = over(d, ball(q, (.95, 22.35, -1.55), (.85, .62, .6)))
        d = over(d, curve(q, [(.80, 21.55, -1.55), (.66, 20.7, -1.66), (.50, 20.1, -1.58)], [.40, .58, .30]))
        d = over(d, curve(q, [(.84, 20.2, -1.45), (.74, 19.4, -1.58), (.48, 18.5, -1.48)], [.32, .56, .28]))
        d = over(d, curve(q, [(.86, 18.8, -1.3), (.62, 17.8, -1.45), (.3, 16.6, -1.3)], [.34, .55, .3]))
        for i in range(4):                                                                                 # down its ribs, each on a slant
            d = over(d, rod(q, (1.5 - .02 * i, 21.75 - .95 * i, -1.5 + .06 * i), (2.55 - .16 * i, 22.75 - .95 * i, -.25 + .08 * i), .30, .36))
        d = over(d, curve(q, [(1.75, 19.3, -.75), (1.85, 18.5, -.5), (1.5, 17.3, -.9)], [.5, .62, .4]))
        # Behind: blades, and two ropes beside the spine.
        d = over(d, ball(q, (1.6, 24.0, 1.75), (1.25, 1.7, .75)))
        return over(d, curve(q, [(.55, 25.4, 2.05), (.6, 22, 2.25), (.68, 18.2, 1.75)], [.42, .58, .65]))

    def flesh(p):
        return cut(body(drawn(p)), rod(p, (0, ORB[1], -4), (0, ORB[1], -1.2), .36), k=.10)

    def fan(q):
        return groove(np.arctan2(q[:, 1] - 24.5, 4.4 - q[:, 0]), .19, .17) * step(-1.1, -1.7, q[:, 2]) * step(.5, .9, q[:, 0])

    def lines(p):
        """What spreads from the ring in its breast."""
        x, y = p[:, 0], p[:, 1] - ORB[1]
        a, r = np.arctan2(y, x), np.hypot(x, y)
        return step(.15, .05, np.abs(np.sin(a * 3)) * r * .45) * step(1.5, .8, r) * step(-1.5, -1.8, p[:, 2])

    def spine(p):
        return np.min([ball(p, (0, 19.4 + 1.1 * i, 2.15 + .35 * math.sin((i + 1) * .42)), (.3, .38, .36)) for i in range(9)], 0)
    return (Part((-6, 16.5, -4), (6, 32, 4.5)).add(SKIN, flesh, lambda p: -.05 + ink(flesh, 1.0)(p) - .26 * fan(sym(drawn(p))) * step(23.3, 23.7, drawn(p)[:, 1]) - .5 * lines(p) + .05 * noise(p, 1.1))
            .add(SKIN, spine, -.04).add(VOID, lambda p: np.maximum(rod(p, (0, ORB[1], -4), (0, ORB[1], -1.2), .44), flesh(p) - .3) + (p[:, 2] < -3.2) * 9, .1))


def orb():
    """The ring in its breast, and the dark thing it holds. What it was made from is behind it."""
    def ring(p):
        return np.sqrt((np.hypot(p[:, 0], p[:, 1]) - .34) ** 2 + (p[:, 2] * 1.2) ** 2) - .12
    q = Part((-.9, -.9, -.7), (.9, .9, .8)).add(NAVY, ring, lambda p: -.85 + .10 * step(0, .5, p[:, 1])).add(VOID, lambda p: ball(p, (0, 0, .2), (.33, .33, .3)), 0)
    q.add(NAVY, lambda p: np.maximum(np.hypot(p[:, 0], p[:, 1]) - .13, np.abs(p[:, 2] + .12) - .1), -.6)
    q.cell = .11
    return q


def relic():
    """Somebody's finger, long dead, lying back in the dark with its nail out; wound about with something."""
    pts, rs = [(0, -1.0, .5), (.04, -.2, .2), (-.02, .5, -.1), (0, 1.15, -.35)], [.40, .34, .37, .25]
    q = Part((-.8, -1.6, -1.2), (.8, 1.7, 1.2)).add(FLESH, lambda p: curve(p, pts, rs) + .05 * groove(p[:, 1], .36, .24), lambda p: .03 - .2 * step(-.3, -1.1, p[:, 1]))
    q.add(CLOTH, lambda p: np.maximum(curve(p, pts, [r + .05 for r in rs]), np.abs((p[:, 1] + .35 * p[:, 0] + .9) % .66 - .2) - .08), .1).add(VOID, lambda p: ball(p, (0, 1.05, -.5), (.18, .36, .14)), .5)
    q.cell = .09
    return q


def pelvis():
    def flesh(p):
        q = sym(p)
        d = join(ball(p, (0, 17.1, .3), (2.85, 1.9, 1.95)), rod(p, (0, 17.4, .3), (0, 19.2, .4), 1.95), k=.7)
        d = join(d, ball(q, (1.2, 16.1, 1.35), (1.4, 1.6, 1.2)), k=.3)
        return over(d, curve(q, [(.6, 18.9, -1.4), (.5, 17.9, -1.35), (.25, 16.6, -1.2)], [.5, .55, .35]))

    def away(p):
        """Across the band on its hip: highest at the outside. 0 in the middle of it."""
        q = sym(p)
        return q[:, 1] - (16.75 + .52 * q[:, 0])

    def side(p):
        return 1.5 - np.abs(p[:, 0]) + .35 * away(p)

    def panel(p):
        return np.maximum(flesh(p) - .2, np.maximum(np.abs(away(p)) - .62, side(p)))

    def rims(p):
        frame = np.minimum(np.abs(np.abs(away(p)) - .68) - .11, np.maximum(np.abs(side(p)) - .11, np.abs(away(p)) - .7))
        return np.max([flesh(p) - .3, frame, side(p) - .11], 0)

    def horns(p):
        q = sym(p)
        return curve(q, [(2.15, 20.75, .55), (2.45, 20.2, -.5), (2.15, 19.45, -1.35), (1.55, 18.75, -1.85), (1.2, 18.2, -2.0)], [.24, .37, .34, .22, .07])
    veins = lambda p: np.maximum(groove(p[:, 1] * 1.5 + np.abs(p[:, 0]) * .8 + .4 * np.sin(p[:, 2] * 3), .62, .11), groove(p[:, 2] * 1.1 - p[:, 1] * .9 + .3 * np.sin(p[:, 1] * 4), .8, .11))  # noqa: E731
    vein = lambda p: groove(sym(p)[:, 1] * .7 + p[:, 2] * .7 + .15 * np.sin(p[:, 1] * 6), .55, .12)  # noqa: E731
    q = (Part((-4, 13.5, -3.5), (4, 21.5, 3.6)).add(SKIN, flesh, lambda p: -.05 + ink(flesh, 1.0)(p)).add(PINK, panel, lambda p: .12 - .62 * veins(p)).add(CLOTH, rims, -.4).add(OLIVE, horns, lambda p: -.52 + .42 * vein(p)))
    q.cell = FINE
    return q


def cloth(L, last, back):
    """A length of what it has on, hung at the top."""
    def hang(p):
        x, y, z = p.T
        fold = .10 * np.sin(x * 3.1 + .2 * y + (2 if back else 0))
        d = np.maximum(np.abs(x) - (1.38 - .062 * -y * (1 if not last else .8) - (.26 if last else 0)), np.abs(z + fold) - .17)
        end = -L - (.0 if not last else .28 * np.abs(np.sin(x * 2.9)) + .2 * np.sin(x * 7))
        return np.max([d, end - y, y - .25], 0)
    return Part((-1.9, -L - .8, -.7), (1.8, .5, .7)).add(CLOTH, hang, lambda p: -.42 + .22 * np.sin(p[:, 0] * 3.1 + .2 * p[:, 1] + (2 if back else 0)) * (1 if back else -1))


# ---- Its head, measured off it. How wide, how far forward and how far back it is at each height. ----

AXIS = -.10
HIGH = np.array([28.38, 28.62, 29.02, 29.6, 30.2, 30.9, 31.6, 32.3, 32.8, 33.2, 33.45, 33.56])
WIDE = PchipInterpolator(HIGH, [.22, .62, 1.02, 1.33, 1.46, 1.50, 1.52, 1.50, 1.40, 1.18, .82, .30])
FORE = PchipInterpolator(HIGH, [1.20, 1.42, 1.62, 1.78, 1.88, 1.93, 1.90, 1.76, 1.56, 1.24, .84, .30])
BACK = PchipInterpolator(HIGH, [.10, .15, .30, .60, .95, 1.28, 1.45, 1.46, 1.34, 1.10, .76, .28])
CORNER, GRIN = 1.10, 29.98      # of its mouth: how far round, and how high


def skull(p):
    """All of its head, with no mouth in it: long and smooth, broad above, and coming in to a small chin."""
    y = np.clip(p[:, 1], HIGH[0], HIGH[-1])
    z = p[:, 2] - AXIS
    w, d = WIDE(y), np.where(z < 0, FORE(y), BACK(y))
    rho = ((np.abs(p[:, 0]) / w) ** 2.25 + (np.abs(z) / d) ** 2.25) ** (1 / 2.25)
    return np.maximum((rho - 1) * np.minimum(w, d), np.where(p[:, 1] == y, -9, np.abs(p[:, 1] - y)))


def round_it(p):
    """How far round from the middle of its face (in the same measure as a height), to either side."""
    return np.arctan2(np.abs(p[:, 0]), -(p[:, 2] - AXIS)) * 1.5


def parting(u):
    """The line its teeth meet on, and the line its jaw goes by behind that."""
    return 29.50 + (GRIN - 29.50) * np.minimum(1, np.abs(u) / CORNER) ** 2


def mouth(p):
    """Inside the edge of its mouth: below 0. (Nearly straight above, and hung deep below: a grin.)"""
    u, y = round_it(p), p[:, 1]
    e = np.minimum(1, u / CORNER)
    over, under = GRIN + .13 * (1 - e ** 2), GRIN - .90 * np.sqrt(np.clip(1 - e ** 1.9, 0, 1)) ** 1.25
    return np.max([y - over, (under - y) * .8, (u - CORNER) * .5], 0)


def hole(p):
    return np.max([mouth(p), p[:, 2] + .3, -skull(p) - 1.25], 0)


def along_path(p, path, sided=False):
    """(how far off the middle of a stripe, how wide it is there, how far down it): path is (round, height, half its width) from the top."""
    at = np.stack([round_it(p), p[:, 1]], 1)
    off, wide, down, hand = np.full(len(p), 9.0), np.full(len(p), .1), np.zeros(len(p)), np.zeros(len(p))
    for i, (a, b) in enumerate(zip(path, path[1:])):
        A, B = np.array(a[:2]), np.array(b[:2])
        t = np.clip(((at - A) @ (B - A)) / ((B - A) @ (B - A)), 0, 1)
        d = np.linalg.norm(at - A - t[:, None] * (B - A), axis=1)
        w = a[2] + (b[2] - a[2]) * t
        near = d - w < off - wide
        hand = np.where(near, np.sign((at - A) @ np.array([B[1] - A[1], A[0] - B[0]])), hand)
        off, wide, down = np.where(near, d, off), np.where(near, w, wide), np.where(near, (i + t) / (len(path) - 1), down)
    return (off, wide, down, hand) if sided else (off, wide, down)


INNER = [(.92, 33.15, .30), (.80, 32.55, .31), (.72, 32.05, .25), (.58, 31.65, .17), (.40, 31.22, .03)]
OUTER = [(2.55, 32.75, .16), (2.25, 32.45, .30), (2.02, 31.95, .33), (1.72, 31.45, .27), (1.32, 31.0, .16), (.86, 30.62, .03)]


def stripe(path, high):
    """A swelling that runs down its face and comes to a point, its edges going in and out."""
    def form(p):
        off, wide, down = along_path(p, path)
        wave = 1 + .17 * np.sin(p[:, 1] * 15 + 1.5 * np.sin(p[:, 1] * 6)) * step(0, .1, down) * step(1, .9, down)
        w = wide * wave
        lift = high * np.sqrt(np.clip(1 - (off / np.maximum(w, .02)) ** 2, 0, 1)) * np.clip(wide / .2, .35, 1)
        return np.max([skull(p) - lift, off - w, -skull(p) - .3, -open_eyes(p)], 0)
    return form


def gloss(path):
    """Dark as ink, with one thin crooked line of light down it."""
    def tone(p):
        off, wide, down, hand = along_path(p, path, True)
        side = np.abs(off * hand + wide * .25 + .045 * np.sin(p[:, 1] * 10 + np.sin(p[:, 1] * 23)))
        return -.50 + .55 * step(.055, .03, side) * step(.10, .2, down) * step(.92, .75, down)
    return tone


def domes(p):
    """What its upper eyes sit in, standing up off its head and running back over it; and the lids of all four, half shut."""
    q = sym(p)
    d = join(ball(q, (.71, 33.26, -.92), (.44, .46, .46)), curve(q, [(.71, 33.2, -.8), (.66, 33.35, -.2), (.6, 33.25, .45)], [.36, .28, .08]), k=.15)
    d = np.minimum(d, ball(q, (.74, 32.37, -1.62), (.33, .33, .30)))
    for at, r in EYES[::2]:
        d = np.minimum(d, ball(q, at, (r * 1.2,) * 3))
    return np.maximum(d, -open_eyes(p))


def open_eyes(p):
    """(Below: a lid comes down over each to just above the middle, lower on the outside.)"""
    q, d = sym(p), np.full(len(p), 9.0)
    for at, r in EYES[::2]:
        v = q - np.array(at)
        d = np.minimum(d, np.max([np.hypot(v[:, 0], v[:, 1]) - r * .98, v[:, 1] + v[:, 0] * .25 - r * .12, v[:, 2] - .05], 0))
    return d


def drawn_on(p):
    """The lines that are drawn: round its mouth, the hooks at the corners of it, two small holes for a nose, a fold under each cheek."""
    u, y, front = round_it(p), p[:, 1], p[:, 2] < -.1
    edge = step(.10, .045, np.abs(mouth(p) - .035)) * (u < CORNER + .05)
    hook = step(.065, .035, seg(u, y, [(CORNER - .05, GRIN), (CORNER + .09, GRIN + .10), (CORNER + .06, GRIN + .26), (CORNER - .05, GRIN + .30)]))
    nose = step(.06, .03, seg(u, y, [(.05, 30.27), (.17, 30.36)])) + .5 * step(.05, .03, seg(u, y, [(.0, 30.16), (.13, 30.15)]))
    fold = step(.055, .03, seg(u, y, [(CORNER + .22, 29.78), (CORNER + .10, 29.36), (.92, 29.04)]))
    chin = .6 * step(.05, .03, seg(u, y, [(.0, 28.80), (.24, 28.83)]))
    return front * np.clip(1.0 * edge + .9 * hook + .9 * nose + .7 * fold + chin, 0, 1)


def seg(u, y, pts):
    at, d = np.stack([u, y], 1), np.full(len(u), 9.0)
    for a, b in zip(pts, pts[1:]):
        A, B = np.array(a), np.array(b)
        t = np.clip(((at - A) @ (B - A)) / ((B - A) @ (B - A)), 0, 1)
        d = np.minimum(d, np.linalg.norm(at - A - t[:, None] * (B - A), axis=1))
    return d


def face(p):
    return -.72 * drawn_on(p)


HEADS = .085


def head():
    def whole(p):
        low = np.minimum(parting(round_it(p)) - p[:, 1], -p[:, 2] + .12)
        return np.max([skull(p), low, -hole(p)], 0)

    def lining(p):
        return np.max([skull(p) + .22, -hole(p) - .16, 28.9 - p[:, 1], p[:, 2] - .3, p[:, 1] - 30.5], 0)
    q = Part((-2.2, 28.3, -2.6), (2.2, 34.1, 1.8)).add(VOID, lining, -.2).add(SKIN, whole, face)
    for path, high in ((OUTER, .20), (INNER, .17)):
        q.add(NAVY, stripe(path, high), gloss(path))
    shine = lambda p: -.50 + .55 * step(.05, .03, np.abs(np.hypot(sym(p)[:, 0] - .72, p[:, 2] + .92) - .26)) * (p[:, 1] > 33.45) * (sym(p)[:, 0] < .74) * (p[:, 2] < -.8)  # noqa: E731
    q.add(NAVY, domes, shine)
    q.cell = HEADS
    return q


def jaw():
    def whole(p):
        return np.max([skull(p), p[:, 1] - parting(round_it(p)), p[:, 2] - .12, -hole(p)], 0)

    def cheek(p):
        """What its cheeks are stretched over when it opens: inside them while it is shut."""
        u = round_it(p)
        return np.max([np.abs(skull(p) + .16) - .07, p[:, 1] - 30.5, 29.2 - p[:, 1], CORNER + .12 - u, u - 2.5], 0)

    def floor(p):
        return np.max([skull(p) + .22, -hole(p) - .16, p[:, 1] - 29.5, p[:, 2] - .1], 0)

    def tongue(p):
        return curve(p, [(0, 29.0, -.3), (0, 29.12, -.8), (0, 29.02, -1.25)], [.42, .44, .30], ((0, 1, 0), .6)) + .05 * step(.07, 0, np.abs(p[:, 0]))
    q = Part((-2.2, 28.2, -2.5), (2.2, 30.8, .5)).add(GUM, floor, -.1).add(SKIN, cheek, -.30).add(SKIN, whole, face).add(GUM, tongue, .16)
    q.cell = HEADS
    return q


def teeth(up):
    """A row of them: each its own, tall, square with the corners taken off, and dark between. The low ones stand in red."""
    sizes = ((.165, .58), (.15, .54), (.125, .42), (.08, .26), (.08, .24)) if up else ((.15, .36), (.14, .33), (.115, .26), (.08, .16), (.08, .16))

    def shape(p, more=0.0):
        u, y, best, x = round_it(p), p[:, 1], np.full(len(p), 9.0), .05
        for w, h in sizes:
            mid, x = x + w, x + 2 * w + .10
            base = parting(np.full(1, mid))[0]
            v = base + (.5 * h + .03) * (1 if up else -1)
            e = np.stack([np.abs(u - mid) - w + .08, np.abs(y - v) - h * .5 + .08], 1)
            best = np.minimum(best, np.linalg.norm(np.maximum(e, 0), axis=1) + np.minimum(e.max(1), 0) - .08 - more)
        return best

    def solid(p):
        s = shape(p)
        # (Rounded to the front as well: less far out toward its edges.)
        # (A little past the corners of its mouth too, in under the skin: they show when it grins.)
        return np.max([skull(p) + .05 + .9 * np.clip(.07 + s, 0, .07) + .09 * step(0, .06, mouth(p)), s, -skull(p) - .42, mouth(p) - .17], 0)

    def gum(p):
        return np.max([skull(p) + .17, -skull(p) - .46, mouth(p) - .2, np.abs(p[:, 1] - parting(round_it(p)) - (.52 if up else -.52)) - .55, (.02 - (p[:, 1] - parting(round_it(p)))) if up else (p[:, 1] - parting(round_it(p))) + .02], 0)
    q = Part((-1.5, 28.5, -2.3), (1.5, 30.4, .0)).add(GUM, gum, lambda p: -.42 + .42 * (0 if up else 1) * step(29.24, 29.18, p[:, 1] - .28 * np.minimum(1, round_it(p)) ** 2)).add(TOOTH, solid, lambda p: .10 - .42 * step(-.03, -.012, shape(p)))
    q.cell = .055
    return q


def neck():
    """Long, and nothing but cords."""
    def flesh(p):
        q = sym(p)
        d = rod(p, (0, 26.6, .45), (0, 30.4, .25), 1.28, 1.12)
        d = over(d, curve(q, [(.25, 26.6, -.95), (.62, 28.0, -.75), (1.05, 29.6, -.15)], [.26, .34, .34]))
        d = over(d, curve(q, [(1.15, 26.8, .5), (1.02, 28.4, .55), (.9, 30.0, .6)], [.42, .40, .36]))
        d = over(d, ball(p, (0, 27.7, -.72), (.26, .5, .3)))
        return np.maximum(d, p[:, 1] - 30.6)
    q = Part((-2, 25.6, -2), (2, 31, 2.2)).add(SKIN, flesh, lambda p: -.05 + ink(flesh, .8, .16)(p))
    q.cell = FINE
    return q


def eye(r):
    """Pale, looking up from under its lid: a hard black dot, and the white of it showing under that."""
    def spot(k):
        return lambda p: np.max([np.hypot(p[:, 0], p[:, 1] - .16 * r) - r * k, ball(p, (0, 0, 0), r) - .03, p[:, 2]], 0)
    q = Part((-r - .1,) * 3, (r + .1,) * 3).add(WHITE, lambda p: ball(p, (0, 0, 0), r), .12).add(VOID, spot(.46), -.5)
    q.cell = .045
    return q


# ---- Its arms and legs, along -y; each made once and mirrored. ----

def upper(L):
    def flesh(p):
        d = rod(p, (0, 0, 0), (0, -L, 0), .84, .72)
        d = join(d, ball(p, (0, -3.1, -.52), (.82, 1.8, .74)), k=.14)                                       # the front of it
        d = over(d, curve(p, [(.35, -1.4, .7), (.4, -3.0, .74), (.08, -5.2, .45)], [.62, .76, .42]))            # the back
        d = over(d, curve(p, [(.68, -3.3, 0), (.7, -4.7, -.15), (.55, -6.0, -.25)], [.32, .48, .42]))
        return over(d, join(ball(p, (.42, -.75, 0), (1.18, 1.85, 1.12)), ball(p, (-.1, -.55, -.8), (1.0, 1.5, .78)), ball(p, (-.1, -.5, .82), (1.0, 1.6, .78)), k=.14))
    return Part((-2.5, -L - 1.5, -2.6), (3, 2.2, 2.8)).add(SKIN, flesh, lambda p: -.07 + ink(flesh, 1.0)(p) + .05 * noise(p, 1.3))


def fore(L):
    def flesh(p):
        d = rod(p, (0, 0, 0), (0, -L, 0), .76, .50)
        d = join(d, curve(p, [(.45, .5, -.25), (.58, -1.3, -.17), (.28, -3.8, -.1)], [.45, .74, .34]), k=.14)
        d = over(d, curve(p, [(-.28, -.3, -.37), (-.32, -1.6, -.37), (-.1, -4.2, -.2)], [.42, .66, .32]))
        d = over(d, curve(p, [(0, -.2, .42), (.1, -1.9, .5), (.1, -4.5, .2)], [.46, .58, .3]))
        return np.minimum(d, ball(p, (.08, .1, .45), (.46, .54, .47)))
    return Part((-2, -L - 1.2, -2), (2.3, 1.8, 2)).add(SKIN, flesh, lambda p: -.09 + ink(flesh, 1.0)(p) + .05 * noise(p, 1.3))


# Of a hand that hangs with its palm to the front: outward along x is the thumb's side. (At rest it is turned, palm to the thigh.)
DIGITS = [(.47, -1.52, -.02), (.16, -1.64, -.05), (-.16, -1.58, -.04), (-.46, -1.40, .0)]


def palm():
    """A flat long back with its cords showing, a heel, the thumb's own muscle; pale, and red only where the fingers begin."""
    def flesh(p):
        d = join(rod(p, (0, .25, 0), (0, -.35, 0), .46, .44), ball(p, (.0, -.95, .0), (.66, .88, .30)), k=.3)
        d = join(d, curve(p, [(.28, -.35, -.12), (.62, -.75, -.22), (.70, -1.05, -.22)], [.28, .27, .2]), k=.12)       # the thumb's
        d = join(d, ball(p, (-.40, -.70, -.16), (.24, .52, .2)), k=.1)                                            # and across from it
        d = over(d, *[rod(p, (k[0] * .3, -.25, .24), (k[0], k[1] + .1, k[2] + .17), .09, .12) for k in DIGITS])        # cords
        return np.minimum(d, np.min([ball(p, (k[0], k[1], k[2] + .05), (.19, .2, .2)) for k in DIGITS], 0))            # knuckles

    def red(p):
        return np.maximum(flesh(p) - .03, p[:, 1] + 1.44 + .55 * p[:, 0] ** 2 + .07 * np.sin(p[:, 0] * 17))
    q = Part((-1.3, -2.1, -.9), (1.3, .9, .9)).add(SKIN, flesh, lambda p: -.02 + ink(flesh, .6, .1)(p)).add(BLOOD, red, -.32)
    q.cell = .095
    return q


def digit(L, r, last):
    """One joint of a finger: thicker where it bends. The last one comes to a point."""
    if last:
        form = lambda p: curve(p, [(0, .03, 0), (0, -L * .45, .0), (0, -L, -.06)], [r, r * .86, .05])  # noqa: E731
    else:
        form = lambda p: np.minimum(rod(p, (0, 0, 0), (0, -L, 0), r * .9, r * .82), ball(p, (0, -L, .02), (r * 1.05,) * 3))  # noqa: E731
    q = Part((-.5, -L - .4, -.5), (.5, .5, .5)).add(BLOOD, form, lambda p: -.32 - .2 * np.clip(-p[:, 1] / L, 0, 1) * last)
    q.cell = .08
    return q


def thigh(L=7.5):
    def flesh(p):
        d = rod(p, (-.1, .2, 0), (.3, -L, -.1), 1.75, 1.05)
        d = join(d, curve(p, [(.1, .6, -.8), (.25, -2.6, -1.0), (.3, -6.0, -.75)], [.85, 1.15, .62]), k=.14)
        d = over(d, curve(p, [(1.1, .2, 0), (1.35, -2.4, -.15), (.95, -6.1, -.35)], [.7, .95, .5]))
        d = over(d, curve(p, [(-.75, -.4, -.5), (-.75, -3.4, -.55), (-.45, -6.3, -.45)], [.8, .95, .68]))
        d = over(d, curve(p, [(.1, .2, 1.1), (.2, -3.2, 1.05), (.3, -6.8, .6)], [1.1, 1.05, .5]))
        return over(d, ball(p, (.35, -L + .1, -.8), (.62, .78, .55)))
    return Part((-3, -L - 1.6, -3), (3.3, 2.6, 3.2)).add(SKIN, flesh, lambda p: -.07 + ink(flesh, 1.0)(p) + .03 * noise(p, 1.0))


ANKLE = (.15, -8.3, .35)      # from the knee


def shin():
    """From the knee to the ankle: the calf high up on it, and then hardly anything but bone and cord."""
    def leg(p):
        d = curve(p, [(0, 0, 0), (.05, -4.2, .15), (.15, -7.9, .35)], [1.0, .76, .46])
        d = join(d, curve(p, [(-.45, -1.0, .7), (-.5, -2.9, .85), (-.05, -6.2, .5)], [.6, .95, .26]), k=.14)
        d = over(d, curve(p, [(.55, -.9, .6), (.65, -2.8, .7), (.2, -5.6, .45)], [.6, .88, .28]))
        d = over(d, curve(p, [(.25, -1.0, -.6), (.3, -3.4, -.5), (.15, -7.4, .0)], [.42, .48, .24]))
        d = over(d, rod(p, (.05, -5.4, .95), (.15, -7.9, .85), .2, .2))                                       # the cord at its heel
        return np.minimum(d, ball(p, (.15, -7.7, .35), (.54, .5, .56)))
    return Part((-2.4, -9.0, -2.4), (2.7, 1.6, 2.6)).add(SKIN, leg, lambda p: -.1 + ink(leg, 1.0)(p) + .03 * noise(p, 1.0))


# Of a foot, from its ankle: where each toe starts, how far it goes, how thick it is. The great one is the inner one.
TOES = [(-.46, -2.25, 1.45, .25), (-.06, -2.42, 1.42, .19), (.28, -2.34, 1.32, .18), (.58, -2.14, 1.20, .17), (.84, -1.84, 1.05, .16)]


def foot():
    """Long and narrow: a heel, an arch, cords fanning out over it, and a long toe at the end of each with a red claw for a nail."""
    def flesh(p):
        d = join(ball(p, (0, 0, 0), (.50, .52, .52)), ball(p, (-.02, -.72, .62), (.44, .48, .56)), k=.35)
        d = join(d, curve(p, [(0, -.1, -.1), (.04, -.50, -1.0), (.12, -.80, -1.9)], [.48, .42, .30]), k=.3)
        d = join(d, ball(p, (.16, -.90, -1.95), (.80, .30, .62)), k=.3)
        d = join(d, ball(p, (.42, -.95, -.7), (.34, .26, 1.1)), k=.2)                                         # its outer edge
        d = over(d, *[rod(p, (x * .22, -.12, -.5), (x, -.72, z + .1), .09, .13) for x, z, _, _ in TOES])
        for x, z, L, k in TOES:
            out = x * 1.12
            d = np.minimum(d, curve(p, [(x, -.88, z + .15), (out, -.80, z - L * .36), (out * 1.03, -.92, z - L * .6)], [k, k * 1.05, k * .85]))
        return np.maximum(d, -1.2 - p[:, 1])

    def claws(p):
        d = np.min([curve(p, [(x * 1.12, -.80, z - L * .40), (x * 1.16, -.84, z - L * .72), (x * 1.18, -1.12, z - L * 1.12)], [k * 1.12, k * .98, .04]) for x, z, L, k in TOES], 0)
        return np.maximum(d, -1.2 - p[:, 1])
    q = Part((-1.3, -1.5, -4.2), (1.6, .8, 1.6)).add(SKIN, flesh, lambda p: -.03 + ink(flesh, .6, .1)(p)).add(BLOOD, claws, -.32)
    q.cell = .11
    return q


# ---- Put together. ----

def fingers(side):
    """{bone: (where, what it hangs on, part, next)} of a hand, as it is before its hand is turned."""
    m, w = (1 if side == 'left' else -1), np.array(AT['hand_left'])
    out = {}
    for i, k in enumerate(DIGITS):
        a, L = w + k, (1.12, 1.24, 1.16, .92)[i]
        b = a + np.array([(.10, .03, -.04, -.12)[i], -L, -.05])
        out['finger_%s_%d' % (side, i + 1)] = (a, 'hand_' + side, (float(np.linalg.norm(b - a)), .175, False), b)
        out['claw_%s_%d' % (side, i + 1)] = (b, 'finger_%s_%d' % (side, i + 1), ((1.15, 1.25, 1.18, .98)[i], .17, True), b + ((.03, .0, -.02, -.05)[i], -1, -.06))
    a = w + (.68, -.92, -.22)
    b = a + (.34, -.72, -.14)
    out['finger_%s_5' % side] = (a, 'hand_' + side, (float(np.linalg.norm(b - a)), .19, False), b)
    out['claw_%s_5' % side] = (b, 'finger_%s_5' % side, (.95, .18, True), b + (.18, -1, -.12))
    return {n: (v[0] * (m, 1, 1), v[1], v[2], v[3] * (m, 1, 1)) for n, v in out.items()}


def sculpt():
    """(bones in order: {name: (pivot, rest turn, parent)}, parts: {name: (part, frame, hung at)})"""
    bones, parts, same = {'root': (AT['root'], (0, 0, 0), None)}, {}, np.eye(3)

    def bone(n, at, up, rest=(0, 0, 0)):
        bones[n] = (tuple(float(v) for v in at), rest, up)
    bone('body', AT['body'], 'root')
    bone('torso', AT['torso'], 'body', REST['torso'])
    bone('neck', AT['neck'], 'torso')
    bone('head', AT['head'], 'neck', REST['head'])
    bone('jaw', AT['jaw'], 'head')
    bone('teeth', AT['jaw'], 'head')
    bone('teeth_low', AT['jaw'], 'jaw')
    up, lift = (lambda q: _moved(q, np.array([0, TOP, 0]))), np.array([0, HIPS, 0])
    parts |= {'body': (_moved(pelvis(), lift), None, None), 'torso': (torso(), None, None), 'head': (up(head()), None, None), 'jaw': (up(jaw()), None, None), 'neck': (up(neck()), None, None), 'teeth': (up(teeth(True)), None, None), 'teeth_low': (up(teeth(False)), None, None)}
    for i, (at, r) in enumerate(EYES):
        at = np.array(at) + (0, TOP, 0)
        n = 'eye' if i == 0 else 'eye_%d' % (i + 1)
        bone(n, at, 'head')
        parts[n] = (eye(r), same, np.array(at))
    bone('orb', ORB, 'torso')
    parts['orb'] = (orb(), same, np.array(ORB))
    bone('finger', np.array(ORB) + (0, -.1, 1.75), 'torso')
    parts['finger'] = (relic(), same, np.array(ORB) + (0, -.1, 1.75))
    for n, under, at, L, last, back in (('cloth', 'body', (0, 17.0, -2.05), 4.2, False, False), ('cloth_tip', 'cloth', (0, 12.8, -2.05), 4.3, True, False), ('cloth_back', 'body', (0, 16.9, 2.55), 4.0, False, True), ('cloth_back_tip', 'cloth_back', (0, 12.9, 2.55), 3.6, True, True)):
        at = np.array(at) + lift
        bone(n, at, under)
        parts[n] = (cloth(L, last, back), same, np.array(at))
    for s, m in (('left', 1), ('right', -1)):
        put = (lambda q: q) if m > 0 else (lambda q: _mirror(q))
        at = {k[:-5]: np.array(v) * (m, 1, 1) for k, v in AT.items() if k.endswith('_left')}
        rest = {k[:-5]: (v[0], v[1] * m, v[2] * m) for k, v in REST.items() if k.endswith('_left')}
        bone('arm_' + s, at['arm'], 'torso', rest['arm'])
        bone('forearm_' + s, at['forearm'], 'arm_' + s, rest['forearm'])
        bone('wrist_' + s, at['hand'], 'forearm_' + s)
        bone('hand_' + s, at['hand'], 'wrist_' + s, rest['hand'])
        for n, form, b in (('arm', upper, 'forearm'), ('forearm', fore, 'hand')):
            parts[n + '_' + s] = (put(form(float(np.linalg.norm(at[n] - at[b])))), R.along(at[n], at[b]), at[n])
        parts['hand_' + s] = (put(palm()), same, at['hand'])
        for n, (a, up, how, b) in fingers(s).items():
            bone(n, a, up)
            parts[n] = (put(digit(*how)), R.along(np.array(a), np.array(b)), np.array(a))
        bone('leg_' + s, at['leg'], 'body', rest['leg'])
        bone('shin_' + s, at['shin'], 'leg_' + s, rest['shin'])
        parts['leg_' + s] = (put(slim(thigh(), .91, 1.08)), same, at['leg'])
        parts['shin_' + s] = (put(slim(shin(), .86, 1.03)), same, at['shin'])
        ankle = at['shin'] + np.array(ANKLE) * (m, 1, 1)
        bone('foot_' + s, ankle, 'shin_' + s)
        parts['foot_' + s] = (put(foot()), same, ankle)
    return bones, parts


def carve(part, seed, F):
    """R.carve, with its light laid on by the shape and not by which way a cube's side looks: so that what is smooth looks it. Lit from
    above and before it, in few steps, with hard edges between them, the way it is drawn."""
    lo, hi = np.floor(part.lo / part.cell).astype(int) - 2, np.ceil(part.hi / part.cell).astype(int) + 2
    size = hi - lo
    g = np.stack(np.meshgrid(*[np.arange(a, b) for a, b in zip(lo, hi)], indexing='ij'), -1).reshape(-1, 3)
    p = (g + .5) * part.cell
    what, which = np.full(len(g), -1), np.full(len(g), -1)
    for i, (kind, form, _) in enumerate(part.forms):
        inside = form(p) < 0
        what[inside], which[inside] = kind, i
    solid = (what >= 0).reshape(size)
    for ax in range(3):
        np.moveaxis(solid, ax, 0)[[0, -1]] = False
    far = R.blur(solid, 4)
    skin = np.zeros(size, bool)
    sides = []
    for n in V.DIRS:
        seen = solid & ~np.roll(solid, tuple(-n), (0, 1, 2))
        skin |= seen
        sides.append(seen)
    at = np.flatnonzero(skin.ravel())
    shade = np.zeros(len(g))
    h = max(part.cell, .1)
    for i, (kind, form, t) in enumerate(part.forms):
        k = at[which[at] == i]
        if not len(k):
            continue
        q = p[k]
        N = np.stack([form(q + e) - form(q - e) for e in np.eye(3) * h], 1)
        N = (N / (np.linalg.norm(N, axis=1, keepdims=True) + 1e-9)) @ F.T
        lit = .58 * N[:, 1] - .62 * N[:, 2] + .52 * N[:, 0]
        light = .70 + .14 * step(.60, .66, lit) - .15 * step(.24, .18, lit) - .13 * step(-.20, -.28, lit)
        tone = 0 if t is None else t(q) if callable(t) else t
        shade[k] = light + tone - .55 * np.clip(far.ravel()[k] - .62, 0, 1)
    k = np.round(np.clip(shade * 7, 0, 7) * 2) / 2
    out = []
    for d, seen in enumerate(sides):
        q = np.argwhere(seen)
        for i in (np.ravel_multi_index(q.T, size) if len(q) else ()):
            b, w = k[i], what[i]
            f = int(min(6, b))
            c = R.RAMPS[w][f] + (R.RAMPS[w][f + 1] - R.RAMPS[w][f]) * (b - f)
            out.append((tuple(int(e) for e in g[i]), d, tuple(c), 0, None))
    return out


def _moved(part, by):
    out = Part(part.lo + by, part.hi + by)
    turned = lambda f: (lambda p: f(p - by))  # noqa: E731
    out.forms = [(k, turned(f), turned(t) if callable(t) else t) for k, f, t in part.forms]
    out.cell = part.cell
    return out


def _mirror(part):
    out = R.mirror(part)
    out.cell = part.cell
    return out


def model():
    bones, parts = sculpt()
    sheet, faces, held = V.Sheet(SIZE, turn=False), [], {}
    for n, (name, (part, F, o)) in enumerate(parts.items()):
        if part.cell == R.CELL:
            part.cell = CELL
        nudge = np.array([.004, .006, .005]) * (n % 5) if F is None else np.zeros(3)
        base, ids = (np.zeros(3) if o is None else o) + nudge, []
        for d, _, k, a, b, w, h, cells in V.merge(carve(part, 11 + 7 * n, np.eye(3) if F is None else F)):
            ax = d // 2
            if ax == 0:
                cells = [cells[j * w + i] for i in range(w) for j in range(h)]
                lo, hi = (k + (d == 0), a, b), (k + (d == 0), a + w, b + h)
                i = sheet.add(h, w, cells)
            else:
                u, v = [e for e in range(3) if e != ax]
                lo, hi = [0] * 3, [0] * 3
                lo[ax] = hi[ax] = k + (d % 2 == 0)
                lo[u], hi[u], lo[v], hi[v] = a, a + w, b, b + h
                i = sheet.add(w, h, cells)
            ids.append('v%d' % len(faces))
            faces.append((d, np.array(lo) * part.cell + base, np.array(hi) * part.cell + base, i, F, o))
        held[name] = ids
    rgb, _ = sheet.pack()
    elements = []
    for n, (d, lo, hi, i, F, o) in enumerate(faces):
        x, y, _ = sheet.at[i]
        w, h, _ = sheet.rects[i]
        e = .03
        u, v = (x + e, x + w - e), (y + e, y + h - e)
        back, down = R.FACES[d] in ('east', 'north'), R.FACES[d] != 'up'
        uv = [u[1] if back else u[0], v[1] if down else v[0], u[0] if back else u[1], v[0] if down else v[1]]
        el = {'uuid': 'v%d' % n, 'from': [round(float(k), 3) for k in lo], 'to': [round(float(k), 3) for k in hi], 'faces': {R.FACES[d]: {'uv': [round(k, 2) for k in uv]}}}
        if F is not None and not np.allclose(F, np.eye(3)):
            el['origin'], el['rotation'] = [round(float(k), 3) for k in o], [round(k, 3) for k in R.angles(F)]
        elements.append(el)

    def grow(n):
        at, rest, _ = bones[n]
        return dict(name=n, origin=[round(v, 3) for v in at], rotation=list(rest), uuid='fb-' + n, children=held.get(n, []) + [grow(k) for k, v in bones.items() if v[2] == n])
    meta = dict(format_version='4.10', model_format='free', box_uv=False)
    return dict(meta=meta, name=NAME, resolution=dict(width=SIZE, height=SIZE), elements=elements, outliner=[grow('root')]), rgb, sheet.used, {k: len(v) for k, v in held.items()}


# ---- To look at without the game. ----

def sampled(clip, t):
    """A clip at t, from its keys."""
    keys, out = clip['keys'], {}
    for b in {b for k in keys for b in k.get('bones', {})}:
        for c, rest in (('rot', 0), ('pos', 0), ('scale', 1)):
            ks = [(k['t'], k['bones'][b][c]) for k in keys if c in k.get('bones', {}).get(b, {})]
            if ks:
                out.setdefault(b, {})[c] = [float(np.interp(t, [a for a, _ in ks], [v[i] for _, v in ks])) for i in range(3)]
    return out


def picture(m, rgb, out, poses, yaws, cell=620, zoom=40.0, face=False):
    from PIL import Image
    tex, el, got = np.asarray(rgb.convert('RGB')), {e['uuid']: e for e in m['elements']}, {}

    def walk(g, up=None):
        P, C, N = [], [], []
        for c in g['children']:
            if isinstance(c, dict):
                continue
            e = el[c]
            a, b = np.array(e['from']), np.array(e['to'])
            F = R.turn(e['rotation']) if 'rotation' in e else np.eye(3)
            o = np.array(e.get('origin', (0, 0, 0)), float)
            (f, q), = e['faces'].items()
            u = q['uv']
            w, h = max(1, round(abs(u[2] - u[0]))), max(1, round(abs(u[3] - u[1])))
            s, t = [v.ravel() for v in np.meshgrid((np.arange(w) + .5) / w, (np.arange(h) + .5) / h)]
            k = {'east': (1 + 0 * s, 1 - t, 1 - s), 'west': (0 * s, 1 - t, s), 'up': (s, 1 + 0 * s, t), 'down': (s, 0 * s, 1 - t), 'south': (s, 1 - t, 1 + 0 * s), 'north': (1 - s, 1 - t, 0 * s)}[f]
            P.append((a + (b - a) * np.stack(k, 1) - o) @ F.T + o)
            C.append(tex[np.clip((u[1] + (u[3] - u[1]) * t).astype(int), 0, SIZE - 1), np.clip((u[0] + (u[2] - u[0]) * s).astype(int), 0, SIZE - 1)])
            N.append(np.tile(F @ np.array(V.DIRS[R.FACES.index(f)], float), (len(s), 1)))
        got[g['name']] = (g, up, *(np.concatenate(v) if v else np.zeros((0, 3)) for v in (P, C, N)))
        for c in g['children']:
            if isinstance(c, dict):
                walk(c, g['name'])
    walk(m['outliner'][0])
    page = Image.new('RGB', (cell * len(yaws), cell * len(poses)))
    for j, pose in enumerate(poses):
        st, pts, cols, nor = {}, [], [], []
        for n, (g, up, P, C, N) in got.items():
            c, o, q = pose.get(n, {}), np.array(g['origin'], float), g['rotation']
            r = c.get('rot', (0, 0, 0))
            M = R.turn((q[0] - r[0], q[1] - r[1], q[2] + r[2])) * np.array(c.get('scale', (1, 1, 1)))
            t = o + np.array(c.get('pos', (0, 0, 0)), float) * (-1, 1, 1) - M @ o
            if up:
                U, u = st[up]
                M, t = U @ M, U @ t + u
            st[n] = (M, t)
            pts.append(P @ M.T + t), cols.append(C), nor.append(N @ M.T)
        if face:
            zoom, mid = (7.0, (0, 28.2, 0)) if face is True else face
            pts = [P - np.array(mid) for P in pts]
        g = np.stack(np.meshgrid(np.arange(-16, 16.1, 2.), [0.], np.arange(-16, 16, .2), indexing='ij'), -1).reshape(-1, 3)
        A, B, N = np.concatenate(pts + [g]), np.concatenate(cols + [np.tile([[74, 78, 88]], (len(g), 1))]), np.concatenate(nor + [np.zeros_like(g)])
        for i, w in enumerate(yaws):
            a, s = math.radians(w), cell / zoom
            u, v, z = A[:, 0] * math.cos(a) - A[:, 2] * math.sin(a), A[:, 1], A[:, 0] * math.sin(a) + A[:, 2] * math.cos(a)
            nz = N[:, 0] * math.sin(a) + N[:, 2] * math.cos(a)
            im, order = np.full((cell, cell, 3), (30, 31, 36), 'uint8'), np.argsort(-z, kind='stable')
            order = order[nz[order] <= .05]
            px, py, r = (cell * .5 + u * s).astype(int), (cell * (.90 if not face else .5) - (v + z * .12) * s).astype(int), int(math.ceil((.10 if face else CELL) * s)) + 1
            # (Each point's whole square at once, or the far ones' edges would lie over the near ones.)
            dx, dy = [d.ravel() for d in np.meshgrid(np.arange(r), np.arange(r))]
            x, y, col = (px[order][:, None] + dx).ravel(), (py[order][:, None] + dy).ravel(), np.repeat(B[order], r * r, 0)
            ok = (x >= 0) & (x < cell) & (y >= 0) & (y < cell)
            im[y[ok], x[ok]] = col[ok]
            page.paste(Image.fromarray(im), (i * cell, j * cell))
    page.save(out)


if __name__ == '__main__':
    m, rgb, used, count = model()
    print(len(m['elements']), 'faces', used, 'rows used', sorted(count.items(), key=lambda t: -t[1])[:8])
    if len(sys.argv) > 1 and sys.argv[1] == '--sheet':
        poses = [{}]
        if len(sys.argv) > 4:
            clip = json.load(open(os.path.join(ASSETS, 'animations', NAME, NAME + '_' + sys.argv[3] + '.json')))
            poses = [sampled(clip, int(t)) for t in sys.argv[4].split(',')]
        picture(m, rgb, sys.argv[2], poses, [int(v) for v in sys.argv[5].split(',')] if len(sys.argv) > 5 else (0, -40, 180), face='--face' in sys.argv)
    else:
        f = os.path.join(ASSETS, 'models/bb/%s.bbmodel' % NAME)
        json.dump(m, open(f, 'w'), separators=(',', ':'))
        rgb.save(os.path.join(ASSETS, 'textures/entity/%s.png' % NAME), optimize=True)
        print(os.path.getsize(f), 'bytes')
