#!/usr/bin/env python3
"""The shaggy curse of the empty building in Roppongi (season 1, episode 3: the one that takes the boy), sculpted in small cubes with the Finger Bearer's tools.

As the show has it: nearly all of it is one great ball of brown fur, squatting; on top of that, toward the front, a bare dome the green of
old soap, with a ragged edge and a row of holes; an eye as big as a fist at either corner of it, standing out, in heavy lids; a grin from
one side to the other, two rows of a man's big flat teeth shut tight, the fur hanging over the upper ones and a bare green lip under the
lower; bare green forearms out of sleeves of fur, three long fingers and a thumb with black claws; bare knees and shins; and feet with three
fat toes each, a black nail lying on top of every one.
Run: python3 -B tools/voxel_shaggy.py
     python3 -B tools/voxel_shaggy.py --sheet OUT.png [yaws]      (to look at it without the game; writes nothing else)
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
from voxel_finger_bearer import ink, noise, over, sym  # noqa: E402
from voxel_rika import Part, ball, curve, join, rod, step  # noqa: E402

NAME, SIZE = 'shaggy', 1024
FURS, FLESH, FINE = .29, .22, .16
FUR, SKIN, NAIL, EYE, TOOTH, VOID, GUM, IRIS = range(8)
RAMPS = {k: np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in v.split()], float) for k, v in {
    FUR: '0b0706 190f0c 251916 342521 45302a 5b3f37 7b5145 9e6e5b',
    SKIN: '14160e 2a2e1c 43482b 5f6539 7d834a 9ba05e b9bb78 d6d69a',
    NAIL: '040405 08080a 0e0e11 15151a 1e1e25 2c2c36 43434f 666674',
    EYE: '2b2c2c 4a4c4b 6d706e 92958f b4b6b0 cfd1ca e5e6e0 f8f8f4',
    TOOTH: '23211f 45423e 6a6660 8f8b84 afaba3 c9c6be dedbd4 f2f0ea',
    VOID: '030203 060405 0a0708 0f0b0c 151011 1d1617 281f20 3a2e2f',
    GUM: '12060a 250d13 3b161d 542128 6d2f35 874147 a35d60 c08483',
    IRIS: '010101 020202 030303 050505 080808 0e0e0e 181818 2a2a2a'}.items()}

# ---- Its bulk. y up from the floor, its face toward -z. ----

MID, BULK = np.array([0, 12.9, 1.2]), np.array([8.9, 9.9, 7.9])
POLE = np.array([0, .885, -.466])                                # where its fur is combed away from: the middle of its bare crown
SIDE = np.array([1.0, 0, 0])
FORE = np.cross(SIDE, POLE)
CROWN = (np.array([0, 21.1, -1.7]), np.array([4.9, 3.35, 4.1]))
EYES = np.array([7.6, 22.4, -2.3])


def unit(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


def skin_at(d):
    """Where its bulk ends, that way from the middle of it; and which way is out of it there."""
    d = unit(np.asarray(d, float))
    at = MID + d / np.linalg.norm(d / BULK)
    return at, unit((at - MID) / BULK ** 2)


def front_at(x, y):
    """The same, straight in from in front of it at that x and y."""
    k = max(.03, 1 - ((x - MID[0]) / BULK[0]) ** 2 - ((y - MID[1]) / BULK[1]) ** 2)
    at = np.array([x, y, MID[2] - BULK[2] * math.sqrt(k)])
    return at, unit((at - MID) / BULK ** 2)


def bulk(p):
    return ball(p, MID, BULK)


class Locks:
    """Fur: pointed locks, each laid from its root to its tip, flat against what it grows on. Only near one is it measured at all."""

    def __init__(self, locks):
        self.locks = []
        for pts, r, n in locks:
            pts = np.array(pts, float)
            self.locks.append((pts, r, unit(np.array(n, float)), pts.min(0) - r - .5, pts.max(0) + r + .5))

    def at(self, p):
        """How far; how far down the lock (0 root, 1 tip); how far across it (-1 to 1); which."""
        best, t, s, who = np.full(len(p), 9.0), np.zeros(len(p)), np.zeros(len(p)), np.full(len(p), -1)
        for i, (pts, r, n, lo, hi) in enumerate(self.locks):
            near = np.flatnonzero(((p > lo) & (p < hi)).all(1))
            if not len(near):
                continue
            q, k = p[near], len(pts) - 1
            for j in range(k):
                a, b = pts[j], pts[j + 1]
                d = b - a
                f = np.clip((q - a) @ d / max(d @ d, 1e-9), 0, 1)
                e = q - a - f[:, None] * d
                g = (j + f) / k
                # (Full a little way down it, and then to a point.)
                w = r * np.interp(g, [0, .22, .6, 1], [.85, 1, .62, .03])
                up = e @ n
                flat = e - np.outer(up, n)
                across = flat @ unit(np.cross(n, d))
                far = np.sqrt((flat ** 2).sum(1) + (up / .40) ** 2) - w
                new = far < best[near]
                at = near[new]
                best[at], t[at], s[at], who[at] = far[new], g[new], (across / np.maximum(w, .05))[new], i
        return best, t, s, who

    def form(self, p):
        return self.at(p)[0]

    def tone(self, lit):
        def tone(p):
            d, t, s, i = self.at(p)
            own = ((i * 7919) % 97) / 97.0
            # Each one dark where the next begins and down the side away from the light, pale toward its tip; now and then a hair drawn in.
            edge = -.40 * step(.62, 1.0, np.abs(s + .10)) - .12 * step(.1, .9, s)
            hair = -.26 * step(.16, .05, np.abs(s - .5 * own + .15)) * step(.25, .5, t) * (own > .35)
            return lit(p) + .20 * (own - .5) + edge + hair - .30 * step(.30, 0, t) + .17 * step(.45, 1, t)
        return tone


def lit(p):
    """The light is above it and behind: rust along the top and down its sides, nearly black in front and beneath."""
    up = (p[:, 1] - 13.4) / 9.5
    out = np.abs(p[:, 0]) / 8.5
    back = (p[:, 2] - .9) / 8
    return -.20 + .17 * np.clip(up, -1, 1) + .22 * step(.72, 1.12, out) * step(-.5, .3, up) + .16 * np.clip(back, -.5, 1) - .10 * step(.1, -.8, up)


def rings(rng, lo, hi, every, wide, keep=None):
    """Roots all over it, in rings about its crown."""
    th = lo
    while th < hi:
        a = math.radians(th)
        n = max(5, int(round(2 * math.pi * math.sin(a) * 8.2 / wide)))
        for k in range(n):
            az = 2 * math.pi * (k + rng.uniform(-.30, .30) + .5 * (round(th / every) % 2)) / n
            b = a + math.radians(rng.uniform(-.3, .3) * every)
            d = POLE * math.cos(b) + (SIDE * math.sin(az) - FORE * math.cos(az)) * math.sin(b)
            at, out = skin_at(d)
            if keep is None or keep(at, d):
                # Away from the crown, and, the further round it is, down.
                away = unit(d * math.cos(b) - POLE)
                away = unit(away - out * (away @ out))
                fall = np.array([0, -1.0, 0]) - out * -out[1]
                w = .25 + .5 * step(40, 110, np.array([th]))[0]
                way = unit(away * (1 - w) + fall * w + 1e-6)
                yield at, out, way, th
        th += every


def lock(rng, at, out, way, long, r, lift=.50):
    way = unit(way + np.cross(out, way) * rng.uniform(-.28, .28))
    k = lift * rng.uniform(.7, 1.3)
    return [at - out * .30, at + way * long * .36 + out * .22, at + way * long * .70 + out * (.22 + .22 * k * long), at + way * long + out * (.2 + .75 * k * long)], r * 1.12, out


# ---- Its face. ----

def line(x):
    """Where its teeth meet: a grin, up at the corners."""
    return 17.05 + .037 * np.minimum(np.abs(x), 5.4) ** 2


WIDE = 5.15


def mouth(p):
    """The window of its mouth: below 0 inside it."""
    x, y = np.abs(p[:, 0]), p[:, 1] - line(p[:, 0])
    f = np.sqrt(np.clip(1 - (x / WIDE) ** 2.6, 0, 1))
    return np.where(x < WIDE, np.maximum(y - 2.0 * f, -1.95 * f - y), x - WIDE + .5)


def in_front(p):
    return p[:, 2] + 1.2


def hole(p, grow=0.0):
    return np.maximum(mouth(p) - grow, in_front(p))


def trunk():
    """All of it that is one piece: the ball, its fur, and the mouth cut in that."""
    rng = np.random.default_rng(5)
    def keep(at, d):
        if ball(at[None], *CROWN)[0] < .15:
            return False
        if hole(at[None], .25)[0] < 0 or (at[2] < -1 and abs(at[0]) < 4.9 and -3.4 < at[1] - line(at[0]) < 3.6):
            return False
        return True
    locks = [lock(rng, at, out, way, rng.uniform(3.9, 5.6) * (1 if th > 40 else .75), rng.uniform(1.05, 1.45)) for at, out, way, th in rings(rng, 27, 150, 10.4, 2.35, keep)]
    fur = Locks(locks)
    inside = lambda p: np.max([ball(p, MID, BULK * .93), in_front(p) - 9], 0)  # noqa: E731
    under = lambda p: np.maximum(bulk(p) - .12, -hole(p, .1))  # noqa: E731
    hair = lambda p: np.maximum(fur.form(p), -hole(p, .05))  # noqa: E731
    dark = lambda p: np.maximum(ball(p, MID, BULK - 1.9), -9 * np.ones(len(p)))  # noqa: E731
    q = Part((-12.4, 1.2, -9.6), (12.4, 25.2, 12.6)).add(VOID, dark, -.3).add(FUR, under, lambda p: lit(p) - .52).add(FUR, hair, fur.tone(lit))
    q.cell = FURS
    del inside
    return q


def crown():
    """Bare, a dome, standing out of the fur; its edge runs out in points."""
    c, r = CROWN
    def form(p):
        d = unit(p - c)
        az, th = np.arctan2(d @ SIDE, -(d @ FORE)), np.degrees(np.arccos(np.clip(d @ POLE, -1, 1)))
        saw = np.abs(((az * 13 / (2 * math.pi) + .11 * np.sin(az * 5)) % 1) - .5) * 2
        rim = 47 + 17 * saw + 4 * np.sin(az * 3 + 1)
        deep = ball(p, c, r)
        return np.max([deep, -(deep + 1.3), (th - rim) * .062], 0)

    def pits(p):
        return np.min([ball(p, c + unit(np.array(v, float)) * r * .99, k) for v, k in HOLES], 0)
    whole = lambda p: np.maximum(form(p), -pits(p))  # noqa: E731
    def tone(p):
        rim = step(.34, .10, pits(p))
        return .16 + .09 * noise(p, 1.1) - .42 * rim - .26 * step(21.4, 19.2, p[:, 1]) + .10 * step(23.2, 24.2, p[:, 1])
    dark = lambda p: np.max([ball(p, c, r - .30), -(ball(p, c, r) + 1.2), pits(p) - .05], 0)  # noqa: E731
    q = Part((-5.6, 16.2, -7), (5.6, 25, 4)).add(SKIN, whole, tone).add(VOID, dark, -.35)
    q.cell = .19
    return q


HOLES = [((-.66, .60, -.74), (.62, .46, .62)), ((-.22, .72, -.80), (.72, .52, .72)), ((.26, .70, -.80), (.74, .52, .72)), ((.72, .55, -.68), (.62, .46, .62)), ((-.05, .99, -.20), (.34, .5, .30))]


def fringe(side):
    """What hangs over its upper teeth: the middle of it, and either end."""
    rng = np.random.default_rng(20 + side)
    locks = []
    for row, (high, long) in enumerate(((5.4, 3.5), (4.3, 3.2), (3.2, 2.7))):
        for x in np.arange(-6.0, 6.01, .92):
            x = x + rng.uniform(-.3, .3) + .46 * (row % 2)
            part = -1 if x < -1.9 else 1 if x > 1.9 else 0
            if part != side or abs(x) > 5.9:
                continue
            at, out = front_at(x, line(x) + high - .05 * x * x)
            at = at + out * (.42 + .16 * (2 - row))
            way = unit(np.array([.10 * x + .10 * np.sign(x), -1, 0]))
            locks.append(lock(rng, at, out, unit(way - out * (way @ out)), long * rng.uniform(.85, 1.15), rng.uniform(.66, .88), .22))
    fur = Locks(locks)
    q = Part((-8.4, 15.2, -9.4), (8.4, 24, -.4)).add(FUR, fur.form, fur.tone(lambda p: lit(p) + .06))
    q.cell = .25
    return q


def along(x, deep=0.0):
    """A place on the front of its face at that x, where the teeth are; and which way is out."""
    at, out = front_at(x, line(x))
    return at - out * (.55 + deep), out


def teeth(top):
    """Flat, a man's, far too big; shut. Dark between them, and the gums they stand in."""
    row, x = [], 0.0
    for w, h in (((.70, 1.95), (.67, 1.95), (.62, 1.90), (.55, 1.6), (.46, 1.25), (.36, .85)) if top else ((.62, 1.85), (.63, 1.85), (.62, 1.8), (.55, 1.55), (.46, 1.2), (.38, .85))):
        row.append((x + w, w, h))
        x += 2 * w + .05
    spots_ = [(along(c), w, h, c) for c, w, h in row]

    def shape(p, sides=False):
        q, best, edge = sym(p), np.full(len(p), 9.0), np.full(len(p), 9.0)
        for (at, out), w, h, c in spots_:
            flat = unit(np.array([out[0], 0, out[2]]))
            x_ = np.array([-flat[2], 0, flat[0]])
            e = q - at
            a, o, v = e @ x_, e @ flat, (q[:, 1] - line(c) - (.03 if top else -.03)) * (1 if top else -1)
            f = np.clip(v / h, 0, 1)
            half = w * (1 - .16 * f ** 2) - .07 * step(.16, 0, f)
            d = np.max([np.abs(a) - half + .10 * (np.abs(a) / w) ** 6, np.abs(o + .10 * f) - .46 * (1 - .25 * (a / w) ** 4) - .06 * np.sin(f * 3), v - h - .35, -v], 0)
            edge = np.where(d < best, np.minimum(half - np.abs(a), np.minimum(v + .03, h + .2 - v)), edge)
            best = np.minimum(best, d)
        return edge if sides else best

    def tone(p):
        v = (p[:, 1] - line(p[:, 0])) * (1 if top else -1)
        return .20 - .62 * step(.13, .03, shape(p, True)) - .30 * step(1.1, 2.0, v) - .20 * step(3.2, 5.2, np.abs(p[:, 0]))

    def gum(p):
        x = np.abs(p[:, 0])
        v = (p[:, 1] - line(p[:, 0])) * (1 if top else -1)
        h = 1.75 * np.sqrt(np.clip(1 - (x / (WIDE + .2)) ** 2.4, 0, 1))
        scallop = .22 * np.abs(np.sin(x * 2.35))
        return np.max([h - .25 + scallop - v, v - 3.0, -(bulk(p) + 1.2), bulk(p) + .42, x - 5.3, in_front(p)], 0)

    def behind(p):
        v = (p[:, 1] - line(p[:, 0])) * (1 if top else -1)
        return np.max([bulk(p) + 1.0, -(bulk(p) + 1.9), -v, v - 2.6, np.abs(p[:, 0]) - 5.2, in_front(p)], 0)
    q = Part((-5.8, 13.6, -8), (5.8, 22, -.8)).add(VOID, behind, -.3).add(GUM, gum, lambda p: -.02 - .2 * step(2.2, 3.0, np.abs(p[:, 1] - line(p[:, 0])))).add(TOOTH, shape, tone)
    q.cell = .145
    return q


def lip():
    """Bare, green, under the whole of its grin and up round the corners of it."""
    pts = []
    for x in np.linspace(-WIDE - .35, WIDE + .35, 23):
        f = math.sqrt(max(0, 1 - (abs(x) / (WIDE + .36)) ** 2.4))
        y = line(x) - 2.25 * f + .35 * (1 - f)
        at, out = front_at(x, y)
        pts.append(at + out * .12)
    rs = [.26 + .36 * math.sqrt(max(0, 1 - (abs(p[0]) / (WIDE + .6)) ** 2)) for p in pts]
    form = lambda p: curve(p, pts, rs)  # noqa: E731
    def tone(p):
        x = np.abs(p[:, 0])
        wrinkle = step(.20, .05, np.abs(np.sin(x * 2.1 + .6 * np.sin(p[:, 1] * 2)))) * (noise(p, 1.3) > -.1)
        return .06 - .30 * wrinkle - .34 * step(.15, -.55, p[:, 1] - line(p[:, 0]) + 2.25) * step(4.6, 3.0, x) + .06 * noise(p, 1.5)
    q = Part((-6.8, 13.4, -8.6), (6.8, 20.8, -.6)).add(SKIN, form, tone)
    q.cell = .18
    return q


def beard():
    """Rust, under its lip, in points."""
    rng = np.random.default_rng(33)
    locks = []
    for row, (low, long) in enumerate(((3.05, 4.4), (3.9, 4.2), (4.8, 3.6))):
        for x in np.arange(-5.4, 5.41, 1.5):
            x = x + rng.uniform(-.35, .35) + .55 * (row % 2)
            if abs(x) > 5.6:
                continue
            at, out = front_at(x, line(x) - low - .03 * x * x)
            way = np.array([-.10 * x, -1.0, 0])
            locks.append(lock(rng, at + out * .2 * (2 - row), out, unit(way - out * (way @ out)), long * rng.uniform(.8, 1.15) * (1 - .05 * abs(x)), rng.uniform(.95, 1.3), .30))
    fur = Locks(locks)
    q = Part((-8, 6.4, -9.4), (8, 17.5, -.4)).add(FUR, fur.form, fur.tone(lambda p: lit(p) + .20 - .22 * step(3, 6, np.abs(p[:, 0]))))
    q.cell = FURS
    return q


# ---- An eye: in the space of its own middle. ----

def ball_of(r):
    def spot(k, d=(0, 0, -1)):
        d = unit(np.array(d, float))
        return lambda p: np.maximum(k_of(p, d) - k, ball(p, (0, 0, 0), r) - .03)
    def k_of(p, d):
        return np.degrees(np.arccos(np.clip(unit(p) @ d, -1, 1)))
    q = Part((-r - .1,) * 3, (r + .1,) * 3).add(EYE, lambda p: ball(p, (0, 0, 0), r), lambda p: .22 - .34 * step(.1, -1.1, p[:, 1] / r) - .18 * step(-.3, .6, p[:, 2] / r))
    q.add(IRIS, spot(12.5), -.2).add(EYE, spot(4.2, (.12, .13, -1)), .5)
    q.cell = .115
    return q


def lid(r, top):
    """Half a shell over it, in folds; the thicker one above."""
    k = 1 if top else -1
    def form(p):
        d = ball(p, (0, 0, 0), r + (.42 if top else .30))
        fold = .11 * np.abs(np.sin(np.arctan2(p[:, 1] * k, -p[:, 2]) * 5.2)) * step(0, .5, p[:, 1] * k / r)
        rim = -p[:, 1] * k + .05 * np.cos(p[:, 0] * 1.5)
        lash = curve(p, [(r * 1.12 * math.sin(a), .10 * k, -r * 1.12 * math.cos(a)) for a in np.linspace(-1.75, 1.75, 11)], [.22 if top else .17] * 11)
        return np.minimum(np.max([d - fold, -(ball(p, (0, 0, 0), r + .04)), rim], 0), np.maximum(lash, -(ball(p, (0, 0, 0), r + .03))))
    def tone(p):
        a = np.arctan2(p[:, 1] * k, -p[:, 2])
        return (.10 if top else -.04) - .40 * step(.34, .08, np.abs(np.sin(a * 5.2))) * step(.1, .4, p[:, 1] * k / r) - .25 * step(.5, 1.3, p[:, 2] / r) + .06 * noise(p, 2)
    q = Part((-r - .9,) * 3, (r + .9,) * 3).add(SKIN, form, tone)
    q.cell = .145
    return q


def stalk(L):
    """What it stands out on, short and wrinkled, hung along -y from its eye's middle to the fur."""
    form = lambda p: np.maximum(rod(p, (0, -.9, .2), (0, -L, .2), 1.05, 1.5) - .14 * np.abs(np.sin(p[:, 1] * 3.1)), -p[:, 1] - L - .6)  # noqa: E731
    q = Part((-2.2, -L - 1, -2.2), (2.2, .6, 2.4)).add(SKIN, form, lambda p: -.16 - .38 * step(.3, .05, np.abs(np.sin(p[:, 1] * 3.1))) - .3 * step(-L * .5, -L, p[:, 1]))
    q.cell = .19
    return q


# ---- Arms and legs, hung along -y; each made for its left and mirrored. ----

def sleeve(L, seed, r0=2.0, r1=1.35, hang=4.0, more=1.0):
    """A limb in fur: locks all down it, and the last of them well past the end."""
    rng = np.random.default_rng(seed)
    locks = []
    for row in range(5):
        y = -L * row / 4.2 + .9
        r = r0 + (r1 - r0) * row / 4
        n = 7
        for k in range(n):
            a = 2 * math.pi * (k + .5 * (row % 2) + rng.uniform(-.25, .25)) / n
            out = np.array([math.sin(a), 0, math.cos(a)])
            at = np.array([0, y, 0]) + out * r
            locks.append(lock(rng, at, out, np.array([0, -1.0, 0]) + out * .05, hang * rng.uniform(.75, 1.1) * (1.0 if row < 3 else more), rng.uniform(.95, 1.35), .42))
    fur = Locks(locks)
    core = lambda p: rod(p, (0, .8, 0), (0, -L + .6, 0), r0 * .96, r1 * .96)  # noqa: E731
    lights = lambda p: -.12 + .17 * np.clip(p[:, 0] / 2.5, -1, 1) + .10 * step(-L, 1, p[:, 1])  # noqa: E731
    q = Part((-5.6, -L - hang - .8, -5.6), (5.6, 3.8, 5.6)).add(FUR, core, -.6).add(FUR, fur.form, fur.tone(lights))
    q.cell = FURS
    return q


def forearm(L):
    """Bare and stringy, a great knob of an elbow, thin above the wrist."""
    def form(p):
        d = join(ball(p, (0, .15, .35), (1.12, 1.25, 1.2)), curve(p, [(0, 0, 0), (.10, -L * .28, -.1), (0, -L * .68, 0), (0, -L - .1, 0)], [.98, 1.16, .74, .70]), k=.5)
        d = over(d, curve(p, [(.55, -.6, -.5), (.62, -L * .30, -.55), (.2, -L * .72, -.4)], [.45, .55, .20]))
        d = over(d, curve(p, [(-.55, -.7, .25), (-.62, -L * .35, .2), (-.3, -L * .8, .1)], [.42, .48, .22]))
        return over(d, ball(p, (.48, -L * .97, .18), (.34, .40, .34)))
    q = Part((-2.2, -L - 1, -2.2), (2.2, 2, 2.2)).add(SKIN, form, lambda p: .04 + ink(form, .8)(p) + .07 * noise(p, 1.3) - .12 * step(.3, 1.2, p[:, 2]))
    q.cell = FLESH
    return q


def palm():
    def form(p):
        d = join(ball(p, (0, -.95, 0), (1.12, 1.25, .56)), rod(p, (0, .2, 0), (0, -.6, 0), .66, .70), k=.5)
        for x in (-.66, 0, .66):
            d = over(d, rod(p, (x * .55, -.5, .26), (x, -1.85, .16), .26, .36))
        return over(d, ball(p, (.78, -.55, -.25), (.50, .80, .46)))
    q = Part((-1.9, -2.7, -1.3), (1.9, 1.2, 1.3)).add(SKIN, form, lambda p: .05 + ink(form, .8, .16)(p) + .05 * noise(p, 1.6))
    q.cell = .175
    return q


def digit(L, r, last):
    def form(p):
        d = join(rod(p, (0, 0, 0), (0, -L, 0), r * .84, r * .78), ball(p, (0, 0, .03), (r * 1.08,) * 3), k=.12)
        return d if last else join(d, ball(p, (0, -L, .03), (r * 1.08,) * 3), k=.12)
    q = Part((-.9, -L - 1.7, -1.0), (.9, .8, .9)).add(SKIN, form, lambda p: .03 - .34 * step(.10, .03, np.abs(np.abs(p[:, 1] + L * .48) - .10)) * (p[:, 2] > 0) + .04 * noise(p, 2))
    if last:
        q.add(NAIL, lambda p: curve(p, [(0, -L * .74, r * .62), (0, -L - .1, r * .55), (0, -L - .55, r * .12), (0, -L - .9, -.26)], [r * .62, r * .78, r * .48, .05]), lambda p: -.12 + .5 * step(.16, .05, np.abs(p[:, 0] + .10)) * (p[:, 2] > r * .2))
    q.cell = .15
    return q


def shin(L):
    """A knee like a fist, and a long bare shin."""
    def form(p):
        d = join(ball(p, (0, .1, -.15), (1.68, 1.7, 1.6)), curve(p, [(0, -.4, .1), (.05, -L * .32, .35), (0, -L * .72, .1), (0, -L, 0)], [1.40, 1.55, 1.08, 1.05]), k=.6)
        d = over(d, ball(p, (0, .25, -1.05), (1.0, 1.1, .72)))
        d = over(d, curve(p, [(.15, -1.2, -1.05), (.05, -L * .5, -.95), (.3, -L * .95, -.6)], [.42, .34, .30]))
        return over(d, ball(p, (.72, -L * .97, .1), (.36, .42, .4)), ball(p, (-.66, -L * .94, .1), (.34, .4, .38)))
    q = Part((-2.9, -L - 1.5, -2.9), (2.9, 2.6, 2.9)).add(SKIN, form, lambda p: .04 + ink(form, .8)(p) + .07 * noise(p, 1.1) - .10 * step(.4, 1.5, p[:, 2]))
    q.cell = FLESH
    return q


def shank(L):
    """What hangs behind a shin, off the back of its knee: a curtain of it, outward more than inward."""
    rng = np.random.default_rng(90)
    locks = []
    for row, (y, long) in enumerate(((1.5, 5.6), (-.2, 5.4), (-1.9, 4.6))):
        for a in np.arange(-50, 116, 27):
            a = math.radians(a + 12 * (row % 2) + rng.uniform(-6, 6))
            out = np.array([math.sin(a), 0, math.cos(a)])
            locks.append(lock(rng, np.array([0, y, 0]) + out * 1.65, out, np.array([0, -1.0, 0]) + out * .16, long * rng.uniform(.8, 1.1), rng.uniform(1.0, 1.4), .40))
    fur = Locks(locks)
    q = Part((-5.4, -L - 1, -3.2), (6, 3.6, 6)).add(FUR, fur.form, fur.tone(lambda p: -.13 + .14 * step(0, 2.4, p[:, 0])))
    q.cell = FURS
    return q


TOES = [(-1.95, -24, .96, 3.3), (.05, 0, 1.06, 3.9), (2.05, 26, .98, 3.4)]


def foot():
    """Three toes like loaves, and a nail like a coal lying on each."""
    def toe(x, a, r, L):
        s, c = math.sin(math.radians(a)), math.cos(math.radians(a))
        return [(x * .30, -.35, .2), (x * .62 + s * L * .30, -.62, -c * L * .48), (x * .72 + s * L * .72, -.92, -c * L * .90)], [r * .82, r * .90, r]
    def form(p):
        d = join(ball(p, (0, -.25, .35), (1.45, 1.15, 1.5)), rod(p, (0, .4, .1), (0, -.3, .1), .95, 1.2), k=.5)
        for t in TOES:
            d = over(d, curve(p, *toe(*t)))
        return np.maximum(d, -1.75 - p[:, 1])
    def nails(p):
        out = np.full(len(p), 9.0)
        for x, a, r, L in TOES:
            pts, rs = toe(x, a, r, L)
            at = np.array(pts[-1]) + (math.sin(math.radians(a)) * .18, .36 * r, -math.cos(math.radians(a)) * .18)
            s, c = math.sin(math.radians(a)), math.cos(math.radians(a))
            e = p - at
            u, v = e[:, 0] * c + e[:, 2] * s, -e[:, 0] * s + e[:, 2] * c
            out = np.minimum(out, (np.sqrt((u / (.66 * r)) ** 2 + (e[:, 1] / (.56 * r)) ** 2 + (v / (.74 * r)) ** 2) - 1) * .5 * r)
        return out
    q = Part((-5, -1.9, -6), (5, 1.5, 2.4)).add(SKIN, form, lambda p: .02 + ink(form, .8)(p) + .06 * noise(p, 1.2) - .2 * step(-1.0, -1.7, p[:, 1])).add(NAIL, nails, lambda p: -.1 + .35 * step(-.35, .15, p[:, 1]))
    q.cell = .20
    return q


def skirt(az, seed):
    """A curtain of it along its hem, a quarter of the way round."""
    rng = np.random.default_rng(seed)
    locks = []
    for row, (y, long) in enumerate(((7.4, 5.2), (6.0, 4.6), (4.9, 3.6))):
        for k in np.arange(-3, 3.01, 1):
            a = az + math.radians(15 * (k + .5 * (row % 2)) + rng.uniform(-4, 4))
            at, out = skin_at(np.array([math.sin(a), (y - MID[1]) / 7.2, -math.cos(a)]))
            way = np.array([0, -1.0, 0]) + np.array([out[0], 0, out[2]]) * -.12
            flat = unit(np.array([out[0], 0, out[2]]))
            locks.append(lock(rng, at + flat * .25, flat, way, long * rng.uniform(.82, 1.12), rng.uniform(1.0, 1.4), .14))
    fur = Locks(locks)
    q = Part((-11.5, .4, -10), (11.5, 9.8, 12)).add(FUR, fur.form, fur.tone(lambda p: lit(p) - .02))
    q.cell = FURS
    return q


# ---- Put together: squatting, as it squats there behind the boy. ----

HIP, KNEE, ANKLE = np.array([4.6, 7.2, .2]), np.array([9.2, 10.9, -4.6]), np.array([6.3, 2.0, -3.0])
SHOULDER, ELBOW, WRIST = np.array([8.3, 17.4, -1.0]), np.array([11.3, 12.8, -3.3]), np.array([7.6, 12.3, -10.0])


def frame(way, front):
    """Hung along -y that way, its own -z as near to {front} as it goes."""
    y = -unit(np.array(way, float))
    z = -np.array(front, float)
    z = unit(z - y * (z @ y))
    return np.stack([np.cross(y, z), y, z], 1)


def sculpt():
    bones, parts, same = {'root': ((0, 0, 0), (0, 0, 0), None)}, {}, np.eye(3)

    def bone(n, at, up, rest=(0, 0, 0), part=None):
        bones[n] = (tuple(float(v) for v in at), tuple(float(v) for v in rest), up)
        if part is not None:
            parts[n] = (part, same, np.array(at, float))

    def moved(q, by):
        return FB._moved(q, -np.array(by, float))
    base = np.array([0, 8.0, .9])
    # (It breathes and rocks over its feet; they stay.)
    bone('hips', base, 'root')
    bone('body', base, 'hips', part=moved(trunk(), base))
    bone('crown', CROWN[0], 'body', part=moved(crown(), CROWN[0]))
    bone('teeth', (0, 19, 0), 'body', part=moved(teeth(True), (0, 19, 0)))
    hinge = np.array([0, 17.6, -.6])
    bone('jaw', hinge, 'body', part=moved(lip(), hinge))
    bone('teeth_low', hinge, 'jaw', part=moved(teeth(False), hinge))
    at = np.array([0, 15.0, -6.0])
    bone('beard', at, 'jaw', part=moved(beard(), at))
    for n, k in (('fringe', 0), ('fringe_left', 1), ('fringe_right', -1)):
        at = np.array([3.9 * k, 21.0, -4.9 + .9 * abs(k)])
        bone(n, at, 'body', part=moved(fringe(k), at))
    for n, a in (('hem_front', 0), ('hem_left', 90), ('hem_back', 180), ('hem_right', -90)):
        a = math.radians(a)
        at = np.array([math.sin(a) * 5.2, 6.6, .9 - math.cos(a) * 5.0])
        bone(n, at, 'body', part=moved(skirt(a, 150 + int(math.degrees(a))), at))
    for s, m in (('left', 1), ('right', -1)):
        put = (lambda q: q) if m > 0 else FB._mirror
        flip = lambda r: (r[0], r[1] * m, r[2] * m)  # noqa: E731
        rest = lambda up, here: flip(R.angles(up.T @ here))  # noqa: E731
        e = EYES * (m, 1, 1)
        # (Out and up from the corner of its crown.)
        st = frame((-.62, -.76, .15), (0, 0, -1))
        bone('stalk_' + s, e, 'body', rest(np.eye(3), st), put(stalk(2.5)))
        bone('eye_' + s, e, 'stalk_' + s, rest(st, np.eye(3)))
        bone('eyeball_' + s, e, 'eye_' + s, (-4, 10 * m, 0), put(ball_of(1.72)))
        bone('lid_' + s, e, 'eye_' + s, (17, 0, -9 * m), put(lid(1.72, True)))
        bone('lid_low_' + s, e, 'eye_' + s, (-27, 0, -5 * m), put(lid(1.72, False)))
        # Arms.
        A, B = ELBOW - SHOULDER, WRIST - ELBOW
        LA, LB = np.linalg.norm(A), np.linalg.norm(B)
        fa, fb = frame(A, (0, -.2, -1)), frame(B, (-.3, -1, 0))
        o = SHOULDER * (m, 1, 1)
        bone('arm_' + s, o, 'body', rest(np.eye(3), fa), put(sleeve(LA, 70, more=.95)))
        bone('forearm_' + s, o - (0, LA, 0), 'arm_' + s, rest(fa, fb), put(forearm(LB)))
        w = o - (0, LA + LB, 0)
        fh = frame((-.30, -.12, -.94), (0, -1, .15))
        hand = 'hand_' + s
        bone(hand, w, 'forearm_' + s, rest(fb, fh), put(palm()))
        for i, (x, l0, l1, a) in enumerate(((.72, 1.75, 1.35, 12), (0, 1.95, 1.50, 0), (-.72, 1.75, 1.35, -12))):
            k, f = w + np.array((x, -1.95, .1)) * (m, 1, 1), 'finger_%s_%d' % (s, i + 1)
            bone(f, k, hand, flip((6 + 4 * i, 0, a * 1.5)), put(digit(l0, .40, False)))
            bone(f.replace('finger', 'claw'), k - (0, l0, 0), f, (30, 0, 0), put(digit(l1, .36, True)))
        k, f = w + np.array((1.02, -.75, -.25)) * (m, 1, 1), 'finger_%s_4' % s
        bone(f, k, hand, flip((40, 0, 50)), put(digit(1.35, .42, False)))
        bone(f.replace('finger', 'claw'), k - (0, 1.35, 0), f, flip((26, 0, -24)), put(digit(1.15, .38, True)))
        # Legs.
        A, B = KNEE - HIP, ANKLE - KNEE
        LA, LB = np.linalg.norm(A), np.linalg.norm(B)
        fa, fb, ff = frame(A, (0, 1, -.4)), frame(B, (.35, 0, -1)), R.turn((0, -16, 0))
        o = HIP * (m, 1, 1)
        bone('leg_' + s, o, 'hips', rest(np.eye(3), fa), put(sleeve(LA - 1.2, 80, 2.5, 1.9, 2.8, .5)))
        bone('shin_' + s, o - (0, LA, 0), 'leg_' + s, rest(fa, fb), put(shin(LB)))
        bone('shank_' + s, o - (0, LA, 0), 'shin_' + s, part=put(shank(LB)))
        bone('foot_' + s, o - (0, LA + LB, 0), 'shin_' + s, rest(fb, ff), put(foot()))
    return bones, parts


def model():
    R.RAMPS = RAMPS
    FB.sculpt, FB.SIZE, FB.NAME, FB.CELL = sculpt, SIZE, NAME, FLESH
    return FB.model()


if __name__ == '__main__':
    m, rgb, used, count = model()
    print(len(m['elements']), 'faces', used, 'rows used', sorted(count.items(), key=lambda t: -t[1])[:14])
    if len(sys.argv) > 1 and sys.argv[1] == '--sheet':
        face = ('--face' in sys.argv) and (16.0, (0, 20.0, 0))
        yaws = [int(v) for v in sys.argv[3].split(',')] if len(sys.argv) > 3 and sys.argv[3][:2] != '--' else (0, -40, 180)
        FB.picture(m, rgb, sys.argv[2], [{}], yaws, zoom=32.0, cell=900, face=face)
    else:
        f = os.path.join(ASSETS, 'models/bb/%s.bbmodel' % NAME)
        json.dump(m, open(f, 'w'), separators=(',', ':'))
        # (One spot of plain white, in the last corner: what its wounds are lined with is coloured by itself.)
        rgb.putpixel((rgb.width - 1, rgb.height - 1), (255, 255, 255, 255)[:len(rgb.getbands())])
        rgb.save(os.path.join(ASSETS, 'textures/entity/%s.png' % NAME), optimize=True)
        print(os.path.getsize(f), 'bytes')
