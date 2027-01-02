#!/usr/bin/env python3
"""Ko-Guy, the grasshopper curse of Shibuya (season 2, episode 8), sculpted in small cubes with the Finger Bearer's tools.

As the show has it: a man's body, olive and corded, with four arms; on it the long green head of a locust, orange eyes like drops standing
out at its sides, and blocks of yellow teeth no lip ever covers; a spotted green shell from the back of its head all down its back and
on into an abdomen in rings, with a purple, ribbed stinger drawn out of the end of that; four long tattered wings, lavender.
Run: python3 -B tools/voxel_ko_guy.py
     python3 -B tools/voxel_ko_guy.py --sheet OUT.png [yaws]      (to look at it without the game; writes nothing else)
"""
import json
import math
import os
import sys

import numpy as np
from scipy.interpolate import PchipInterpolator

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_finger_bearer as FB  # noqa: E402
import voxel_rika as R  # noqa: E402
from gen_bullet_train import ASSETS  # noqa: E402
from voxel_finger_bearer import ink, noise, over, sym  # noqa: E402
from voxel_rika import Part, ball, curve, cut, groove, join, rod, step  # noqa: E402

NAME, SIZE = 'ko_guy', 1024
BODY, HAND, HEADS, WINGS = .205, .125, .108, .20
SKIN, SHELL, SPOT, NAIL, EYE, TOOTH, VOID, WING, GUM = range(9)
RAMPS = {k: np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in v.split()], float) for k, v in {
    SKIN: '12130a 24250f 383a1e 51522c 6c6c3c 86854e a4a268 c6c38e',
    SHELL: '060f09 0c1d14 132e1d 1e4329 2d5a36 417447 5f9160 91b888',
    SPOT: '060504 0c0907 130f0c 1b1511 251c16 31261e 41332a 564539',
    NAIL: '0e0819 1a102f 2a1a49 3d2665 533682 6f4d9e 9472ba bfa6da',
    EYE: '1c0602 3d0f04 741f06 b03a09 dc5c10 f0801f fbb055 ffe9bf',
    TOOTH: '1d1504 3e2e0a 6b5212 94761e b4962f cdb249 e3ce78 f6ecb4',
    VOID: '050204 09040a 0e0610 140917 1b0d1f 241229 2f1936 3d2246',
    WING: '241a30 3b2c4c 58446e 776090 957cae af98c6 c9b6da e4d9ee',
    GUM: '150910 27101f 3e1a33 562648 6d345e 864776 a0618f ba80a8'}.items()}


def spots(p, size, much=.42, seed=0):
    """Dark blotches, no two alike: below 0 inside one."""
    g, best = np.floor(p / size).astype(int), np.full(len(p), 9.0)
    wob = .16 * size * noise(p, 2.6 / size, 3)
    for o in np.stack(np.meshgrid(*[[-1, 0, 1]] * 3, indexing='ij'), -1).reshape(-1, 3):
        c = g + o
        n = (c[:, 0] * 73856093 ^ c[:, 1] * 19349663 ^ c[:, 2] * 83492791 ^ seed * 2654435) & 0x7fffffff
        n = (n * 1103515245 + 12345) & 0x7fffffff
        at = (c + .5 + .42 * (np.stack([n & 255, n >> 8 & 255, n >> 16 & 255], 1) / 127.5 - 1)) * size
        r = size * much * (.45 + .75 * (n >> 22 & 255) / 255)
        best = np.minimum(best, np.linalg.norm((p - at) * (1, .8, 1), axis=1) - r)
    return best + wob


def spotted(part, form, tone, size, much=.42, seed=0, where=None):
    part.add(SHELL, form, tone)
    return part.add(SPOT, lambda p: np.maximum(form(p), np.maximum(spots(p, size, much, seed), -9 if where is None else where(p))), -.28)


def grown(part, k, tall=None):
    c = part.cell
    out = FB.slim(part, k, tall or k)
    out.cell = c
    return out


def painted(part, colours):
    part.forms = [(colours.get(c, c), f, t) for c, f, t in part.forms]
    return part


# ---- Its trunk: a wrestler's, in front; a locust's, behind. All in the space of the joint each hangs on. ----

def plates(y, every, at=0.0):
    """0 at the top of a plate, 1 where it slips under the next one down."""
    return ((at - y) / every) % 1


def torso():
    """From the waist (0) to where its neck begins (10.4)."""
    def body(p):
        q = sym(p)
        d = join(ball(p, (0, 6.0, .1), (3.75, 4.1, 2.5)), rod(p, (0, -.8, .1), (0, 2.6, .1), 2.15, 2.35), k=1.2)
        d = join(d, rod(p, (0, 8.6, .2), (0, 11.0, -.2), 2.1, 1.75), k=.7)
        d = over(d, curve(q, [(3.35, 7.6, .9), (3.55, 5.3, .7), (2.5, 1.6, .5)], [1.15, 1.2, .5]))                # lats
        d = over(d, ball(q, (4.0, 8.1, .1), (1.5, 1.35, 1.5)))                                            # what its upper arms hang in
        d = over(d, ball(q, (3.35, 4.1, .2), (1.35, 1.3, 1.45)))                                           # and its lower ones
        d = over(d, curve(q, [(.9, 10.9, .1), (2.3, 9.7, .3), (4.3, 9.0, .2)], [.85, 1.05, .7]))                 # neck to shoulder
        # Two great plates of a chest, and the knot of bone between them.
        plate = join(ball(q, (1.75, 7.0, -1.55), (1.95, 1.5, 1.35)), ball(q, (3.1, 7.5, -1.0), (1.25, 1.1, 1.15)), k=.5)
        d = over(d, plate)
        d = over(d, ball(p, (0, 5.35, -2.35), (.62, .62, .42)))
        d = over(d, curve(q, [(.5, 9.3, -1.5), (2.0, 9.0, -1.5), (3.9, 8.9, -.5)], [.36, .36, .4]))
        # Its belly is cobbled: rows of stones, no two rows alike.
        for i, (y, w) in enumerate(((4.45, 1.0), (3.35, 1.04), (2.25, .98), (1.15, .92), (.05, .84))):
            z = -2.32 + .05 * i + .05 * (i == 0)
            d = over(d, ball(q, (.62 * w, y, z), (.66 * w, .60, .52)), ball(q, (1.72 * w, y + .38, z + .52), (.66, .58, .62)))
            d = over(d, ball(q, (2.42 * w, y + .85, z + 1.45), (.50, .56, .75)))
        return d

    def shell(p):
        """The plates down its back: each stands out over the next."""
        y, q = p[:, 1], sym(p)
        k = plates(y, 2.15, 11.2)
        out = .46 * k ** 1.3
        w = 2.75 + .35 * np.sin((y - 1) * .42)
        d = (np.sqrt((q[:, 0] / w) ** 2 + ((p[:, 2] - 1.0) / 2.35) ** 2) - 1) * 2.3 - out
        return np.max([d, .55 - p[:, 2] + .10 * q[:, 0], y - 11.4, -1.4 - y], 0)

    def edge(p):
        k = plates(p[:, 1], 2.15, 11.2)
        return .10 - .62 * step(.14, 0, k) + .12 * step(.7, .98, k) - .14 * step(2.0, 2.9, np.abs(p[:, 0]))
    q = Part((-6.2, -2.6, -4.2), (6.2, 12.4, 5)).add(SKIN, body, lambda p: -.02 + ink(body, 1.0)(p) + .05 * noise(p, 1.0) - .10 * step(4.6, .2, p[:, 1]))
    return spotted(q, shell, edge, 1.15, .40, 1)


def pelvis():
    def flesh(p):
        q = sym(p)
        d = join(ball(p, (0, -.4, .2), (2.75, 2.2, 2.1)), rod(p, (0, .4, .2), (0, 2.2, .2), 2.15), k=.8)
        d = over(d, ball(q, (1.45, -1.0, 1.3), (1.55, 1.75, 1.35)))
        d = over(d, curve(q, [(2.35, 1.5, -.9), (1.5, .1, -1.65), (.35, -1.5, -1.5)], [.5, .48, .3]))             # the cut of its hips
        return over(d, ball(p, (0, .75, -1.75), (1.05, 1.05, .55)))
    def shell(p):
        q = sym(p)
        k = plates(p[:, 1], 1.9, 2.4)
        d = (np.sqrt((q[:, 0] / 2.45) ** 2 + ((p[:, 2] - 1.2) / 2.1) ** 2) - 1) * 2.1 - .4 * k ** 1.3
        return np.max([d, .9 - p[:, 2], p[:, 1] - 2.6, -1.7 - p[:, 1]], 0)
    q = Part((-4, -4, -3.4), (4, 3.4, 4.6)).add(SKIN, flesh, lambda p: -.06 + ink(flesh, 1.0)(p))
    return spotted(q, shell, lambda p: .06 - .6 * step(.14, 0, plates(p[:, 1], 1.9, 2.4)), 1.05, .4, 2)


def neck():
    """Folds, like a collar pushed down."""
    def flesh(p):
        y = p[:, 1]
        r = .17 * np.abs(np.sin((y + .22 * np.abs(p[:, 0])) * 3.0))
        return np.maximum(rod(p, (0, -.8, .2), (0, 2.9, -.7), 2.05, 1.85) - r, y - 3.0)
    return Part((-3, -1.6, -3.4), (3, 3.4, 3)).add(SKIN, flesh, lambda p: -.10 - .5 * step(.35, .05, np.abs(np.sin((p[:, 1] + .22 * np.abs(p[:, 0])) * 3.0))))


def hood():
    """The saddle behind its head: two bands, the front one up over the back of its skull."""
    def band(p, c, r, k, cutoff):
        d = ball(p, c, r)
        return np.max([d, -(d + k), cutoff - p[:, 2] + .18 * np.abs(p[:, 0])], 0)
    fore = lambda p: np.maximum(band(p, (0, 2.1, .9), (3.15, 3.5, 2.9), 1.5, .35), -.6 - p[:, 1])  # noqa: E731
    aft = lambda p: np.maximum(band(p, (0, .2, 1.5), (3.35, 2.9, 2.75), 1.6, .5), -2.2 - p[:, 1])  # noqa: E731
    both = lambda p: np.minimum(fore(p), aft(p))  # noqa: E731
    rim = lambda p: .10 - .55 * step(.16, .02, np.abs(fore(p) - .05)) * (aft(p) < 0) - .35 * step(.95, .55, p[:, 2] - .18 * np.abs(p[:, 0]))  # noqa: E731
    return spotted(Part((-4, -3, -.5), (4, 6.2, 5)), both, rim, .92, .44, 3)


# ---- Its head. y up from the joint, its face toward -z. ----

AXIS, CORNER, MEET = -1.45, 1.52, -1.10
HIGH = np.array([-1.2, -.6, 0, 1, 2, 3, 4, 5, 5.8, 6.25, 6.42])
WIDE = PchipInterpolator(HIGH, [1.95, 2.05, 2.15, 2.32, 2.46, 2.58, 2.55, 2.25, 1.62, .95, .25])
FORE = PchipInterpolator(HIGH, [2.75, 2.95, 3.10, 3.02, 2.75, 2.40, 1.92, 1.25, .45, .0, -.35])
BACK = PchipInterpolator(HIGH, [2.5, 2.9, 3.3, 3.75, 4.05, 4.2, 4.15, 3.75, 2.9, 2.0, 1.2])
LOW = np.array([-4.75, -4.45, -3.9, -3.2, -2.4, -1.6, -.8, -.2])
JWIDE = PchipInterpolator(LOW, [.12, .48, 1.02, 1.52, 1.86, 2.0, 2.02, 1.9])
JFORE = PchipInterpolator(LOW, [3.35, 3.55, 3.50, 3.28, 3.02, 2.85, 2.75, 2.6])
JBACK = PchipInterpolator(LOW, [-2.9, -2.2, -1.1, .1, 1.3, 2.2, 2.7, 2.9])


def egg(p, H, W, F, B, sharp=2.35):
    y = np.clip(p[:, 1], H[0], H[-1])
    f, b = F(y), B(y)
    mid, deep = (b - f) / 2, np.maximum((b + f) / 2, .05)
    w = W(y)
    rho = ((np.abs(p[:, 0]) / w) ** sharp + (np.abs(p[:, 2] - AXIS - mid) / deep) ** sharp) ** (1 / sharp)
    return np.maximum((rho - 1) * np.minimum(w, deep), np.where(p[:, 1] == y, -9, np.abs(p[:, 1] - y)))


def skull(p):
    return egg(p, HIGH, WIDE, FORE, BACK)


def chin(p):
    return egg(p, LOW, JWIDE, JFORE, JBACK, 2.1)


def round_it(p):
    """How far round from the middle of its face, to either side (radians)."""
    return np.arctan2(np.abs(p[:, 0]), -(p[:, 2] - AXIS))


def lip(u):
    return .12 - .55 * np.minimum(1.15, u / CORNER) ** 2.2


def under(u):
    return -2.42 + .85 * np.minimum(1.15, u / CORNER) ** 2


def gape(p):
    """In the window of its mouth: below 0."""
    u, y = round_it(p), p[:, 1]
    return np.max([y - lip(u), under(u) - y, (u - CORNER) * 1.6], 0)


TILT = R.turn((-24, 0, -7))
DROP = np.array([2.18, 3.35, -1.62])


def drop(p, more=0.0):
    """An eye: a drop, its blunt end up and its point down toward the mouth."""
    q = (np.stack([np.abs(p[:, 0]), p[:, 1], p[:, 2]], 1) - DROP) @ TILT
    k = np.interp(q[:, 1], [-2.1, -1.1, 0, 1.5], [.22, .68, 1, 1.0])
    e = np.stack([q[:, 0] / (.80 + more), q[:, 1] / (1.72 + more), q[:, 2] / ((1.02 + more) * k)], 1)
    return (np.linalg.norm(e, axis=1) - 1) * .8, q


def seams(p):
    """Where the plates of its face meet: dark, and cut in."""
    x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
    line = lambda d, w=.105: step(w, w * .35, np.abs(d))  # noqa: E731
    front = z < AXIS + .6
    mid = line(x - np.interp(y, [.6, 2.2, 4.4, 5.2], [.95, .62, .70, .30])) * (y > .62) * (y < 5.1) * front
    brow = line(y - (4.55 + .5 * x)) * (x > .68) * (x < 1.5) * front
    cross = line(y - (.72 - .10 * x)) * (x < 1.75) * front
    half = .8 * line(y - (2.45 - .12 * x), .06) * (x < .64) * front
    cheek = line(z - np.interp(y, [-1.2, .2, 1.6, 2.2], [-1.25, -1.9, -2.15, -2.0])) * (y < 2.1) * (x > 1.0)
    jowl = line(y - (.15 + .22 * (z - AXIS))) * (z > -1.5) * (x > 1.2)
    back = line(z - np.interp(y, [-1, 2, 5], [1.05, 1.35, 1.1])) * (x > .5)
    return np.clip(mid + brow + cross + half + cheek + jowl + back, 0, 1)


def creases(p):
    """The folds over its teeth, and the strings at the corners of its jaw."""
    u, y = round_it(p), p[:, 1]
    over_ = step(.35, .1, np.abs(np.sin((y - .25 * np.cos(u * 2)) * 11))) * step(lip(u) + .62, lip(u) + .5, y) * (u < 1.2)
    side = step(.40, .1, np.abs(np.sin((p[:, 2] + .25 * np.sin(y * 2)) * 6.5))) * step(.0, -.35, y) * (u > CORNER - .05) * (p[:, 2] < .9)
    return np.clip(.8 * over_ + side, 0, 1)


def face(p):
    rim = step(.20, .06, np.abs(drop(p, .02)[0]))
    edge = step(.16, .05, np.abs(gape(p) - .06))
    return .05 - .74 * seams(p) - .50 * creases(p) - .75 * rim - .55 * edge + .06 * noise(p, .9) - .10 * step(.5, -1, p[:, 1])


def head():
    def whole(p):
        socket = drop(p, .05)[0]
        d = skull(p) + .11 * seams(p) + .07 * creases(p)
        d = join(d, drop(p, .10)[0] + .12, k=.35)                                                   # a lip round each eye
        # (Below its lip there is only its jaw, but for the cheeks it hangs in.)
        low = np.where(round_it(p) < CORNER, MEET - p[:, 1], -1.15 - p[:, 1])
        return np.max([d, -socket, -gape(p), low], 0)

    def palate(p):
        return np.max([skull(p) + .5, p[:, 1] - 1.0, -1.15 - p[:, 1]], 0)
    q = Part((-3.6, -1.5, -5.2), (3.6, 7, 3.6)).add(VOID, palate, -.2)
    spotted(q, whole, face, .80, .40, 4, lambda p: np.maximum(1.0 - p[:, 2] - .55 * np.maximum(0, p[:, 1] - 3.4), 1.6 - p[:, 1]))
    q.cell = HEADS
    return q


def eye(side):
    def form(p):
        return drop(p + DROP * (side, 1, 1))[0]

    def tone(p):
        d, q = drop(p + DROP * (side, 1, 1))
        # Lit from above; a dark pool low in it, with an edge; the rim of it nearly black.
        pool = step(.10, -.05, np.hypot(q[:, 2] - .05, (q[:, 1] + .62) * .78) - .60 - .10 * np.sin(q[:, 1] * 5))
        glint = step(.26, .16, np.hypot(q[:, 2] + .25, (q[:, 1] - .80) * .75))
        return -.16 - .34 * pool + .46 * glint * (1 - pool) - .45 * step(.30, .10, skull(p + DROP * (side, 1, 1)))

    def pupil(p):
        d, q = drop(p + DROP * (side, 1, 1))
        return np.maximum(np.hypot(q[:, 2] + .34, q[:, 1] + .22) - .17, np.maximum(d - .02, -d - .3) + 9 * (q[:, 0] < 0))
    q = Part((-1.3, -2.3, -1.9), (1.3, 2.3, 1.9)).add(EYE, form, tone).add(VOID, pupil, -.6)
    q.cell = .085
    return q


def jaw():
    """Long, and drawn out to a point in front."""
    def whole(p):
        u, y = round_it(p), p[:, 1]
        d = chin(p) + .07 * creases(p)
        d = join(d, curve(sym(p), [(1.55, -.3, .9), (1.72, -1.7, .2), (1.35, -3.0, -1.5), (.4, -4.2, -3.9)], [.45, .5, .42, .25]), k=.35)
        hollow = np.max([chin(p) + .62, -3.0 - y, y - .5], 0)
        return np.max([d, -gape(p), -hollow, np.where(u < CORNER, y - under(u) - .0, y - .15 - .35 * step(-1, 1, p[:, 2]))], 0)

    def tone(p):
        x, y, z = np.abs(p[:, 0]), p[:, 1], p[:, 2]
        lines = step(.30, .08, np.abs(np.sin((y + .42 * z + .1 * np.sin(z * 3)) * 4.2))) * step(-2.6, -3.0, y) * (x > .25)
        return -.04 - .5 * creases(p) - .42 * lines - .55 * step(.16, .05, np.abs(gape(p) - .06)) + .05 * noise(p, 1)

    def floor(p):
        return np.max([chin(p) + .5, -3.1 - p[:, 1], p[:, 1] + 2.35], 0)
    q = Part((-2.9, -5.1, -5.4), (2.9, .8, 2.2)).add(GUM, floor, -.3).add(SHELL, whole, tone)
    q.cell = HEADS
    return q


def tongue():
    q = Part((-1.3, -1.1, -3.2), (1.3, 1.1, 1.3)).add(NAIL, lambda p: curve(p, [(0, 0, .8), (0, .25, -.6), (0, .05, -1.9), (0, -.15, -2.6)], [.75, .85, .68, .25], ((0, 1, 0), .5)) + .09 * step(.14, 0, np.abs(p[:, 0])), .16)
    q.cell = .12
    return q


def teeth(top):
    """Each its own: long blocks, worn narrower toward the end, dark between them; a tusk either side where the row turns. The upper row bites in
    front of the lower."""
    row, at = [], .0
    for i, (w, h) in enumerate(((.30, 1.42), (.29, 1.36), (.27, 1.28), (.36, 2.15), (.25, 1.05), (.22, .85)) if top else ((.27, 1.34), (.27, 1.28), (.26, 1.24), (.25, 1.15), (.31, 1.62), (.22, .95))):
        at += w + (.02 if i == 0 else 0)
        row.append((at, w, h, i == (3 if top else 4)))
        at += w + .11
    wide, deep = (1.80, 2.72) if top else (1.66, 2.50)

    def place(s):
        """Along the gum: s from the middle round."""
        a = s / 2.05
        return wide * np.sin(min(a, 1.57)), AXIS - deep * np.cos(min(a, 1.57)) + max(0, a - 1.57) * 2, a

    def shape(p, sides=False):
        q, best, edge = sym(p), np.full(len(p), 9.0), np.full(len(p), 9.0)
        for s, w, h, tusk in row:
            x, z, a = place(s)
            out, along = np.array([math.sin(a), 0, -math.cos(a)]), np.array([math.cos(a), 0, math.sin(a)])
            root = (.34 if top else -2.74) - (.20 * a * a if top else -.34 * a * a)
            v = (q[:, 1] - root) * (-1 if top else 1)                                     # down the tooth
            long = h + .34
            f = np.clip(v / long, 0, 1)
            e = q - (x, 0, z)
            side, far = np.abs(e @ along), e @ out - (.14 if tusk else 0) + .14 * f
            half = w * ((1 - .22 * f ** 1.5) if not tusk else (1.05 - .92 * f ** 1.7))
            d = np.max([side - half, np.abs(far) - .24 * (1 - .3 * f) + .30 * (side / w) ** 4 * .24, v - long + .20 * (side / w) ** 3, -v], 0)
            edge = np.where(d < best, np.minimum(half - side, long - v), edge)
            best = np.minimum(best, d)
        return edge if sides else best

    def tone(p):
        f = (.34 - p[:, 1]) / 1.7 if top else (p[:, 1] + 2.74) / 1.6
        return -.10 - .50 * step(.085, .03, shape(p, True)) - .34 * step(.45, .05, f) + .08 * step(.5, .9, f)

    def gums(p):
        q = sym(p)
        pts = [place(s) for s in np.linspace(0, 3.5, 9)]
        y = lambda a: (.42 - .20 * a * a) if top else (-2.80 + .34 * a * a)  # noqa: E731
        return curve(q, [(x * .97, y(a), z + .05) for x, z, a in pts], [.30] * 9)

    def behind(p):
        """(Nothing to be seen between them but dark.)"""
        k = np.abs(np.hypot(p[:, 0] / wide, (p[:, 2] - AXIS) / deep) - .78) * 2 - .07
        return np.max([k, round_it(p) - 1.6, (p[:, 1] - .3) if top else (p[:, 1] - MEET + .1), (MEET - .1 - p[:, 1]) if top else (-2.7 - p[:, 1])], 0)
    q = Part((-2.5, -3.4, -4.7), (2.5, 1.0, .6)).add(VOID, behind, -.4).add(GUM, gums, -.25).add(TOOTH, shape, tone)
    q.cell = .075
    return q


def feeler(L, r0, r1):
    """A length of an antenna, in rings."""
    q = Part((-.5, -L - .3, -.5), (.5, .4, .5)).add(TOOTH, lambda p: rod(p, (0, 0, 0), (0, -L, 0), r0, r1) - .04 * (np.sin(p[:, 1] * 9) > .2), lambda p: -.08 - .30 * (np.sin(p[:, 1] * 9) < -.55))
    q.cell = .09
    return q


# ---- Arms and legs: the Finger Bearer's anatomy, heavier, and with a man's hands. ----

LIMB = {FB.SKIN: SKIN, FB.BLOOD: NAIL}


def limb(part, k, tall=1.0):
    return painted(grown(part, k, tall), LIMB)


DIGITS = [(.50, -1.62, -.02), (.17, -1.74, -.05), (-.17, -1.68, -.04), (-.49, -1.48, .0)]


def palm():
    q = FB.palm()
    q.forms = q.forms[:1]
    return painted(q, LIMB)


def digit(L, r, last):
    """A knuckly finger; the last joint of it has a dark nail, hooked a little."""
    def flesh(p):
        d = np.minimum(rod(p, (0, 0, 0), (0, -L, 0), r * .92, r * .80), ball(p, (0, 0, .01), (r * 1.14,) * 3))
        return d if last else np.minimum(d, ball(p, (0, -L, .02), (r * 1.14,) * 3))
    q = Part((-.6, -L - .9, -.7), (.6, .5, .6)).add(SKIN, flesh, lambda p: -.04 - .22 * step(.12, .04, np.abs(p[:, 1] + L * .5)) * (p[:, 2] > 0))
    if last:
        q.add(NAIL, lambda p: curve(p, [(0, -L * .80, r * .52), (0, -L - .12, r * .30), (0, -L - .46, -.10)], [r * .62, r * .56, .05]), -.10)
    q.cell = .115
    return q


def foot():
    q = painted(FB.foot(), LIMB)
    nails = lambda p: np.maximum(np.min([curve(p, [(x * 1.14, -.72, z - L * .78), (x * 1.16, -.86, z - L * .98), (x * 1.18, -1.1, z - L * 1.16)], [k * .72, k * .66, .04]) for x, z, L, k in FB.TOES], 0), -1.2 - p[:, 1])  # noqa: E731
    toes = lambda p: np.maximum(np.min([curve(p, [(x * 1.12, -.84, z - L * .40), (x * 1.16, -.90, z - L * .95)], [k * 1.05, k * .92]) for x, z, L, k in FB.TOES], 0), -1.2 - p[:, 1])  # noqa: E731
    q.forms = q.forms[:1] + [(SKIN, toes, -.08), (NAIL, nails, -.1)]
    return q


# ---- Abdomen, stinger, wings. ----

def ring(L, r0, r1, seed):
    """One ring of its abdomen, hung along -y: widest at its lower edge, where the next slips in; ribbed and darker beneath (-z)."""
    def form(p):
        f = np.clip(-p[:, 1] / L, -.25, 1)
        r = r0 + (r1 - r0) * f + .30 * np.clip(f, 0, 1) ** 2
        return np.max([np.hypot(p[:, 0], p[:, 2] * 1.06) - r, p[:, 1] - .7 * r0 * (1 - (np.hypot(p[:, 0], p[:, 2]) / r0) ** 2).clip(0, 1) - .1, -L - p[:, 1]], 0)

    def tone(p):
        f = -p[:, 1] / L
        return .06 - .5 * step(.14, .0, f) + .12 * step(.7, .97, f) - .22 * step(0, -1.2, p[:, 2])
    w = max(r0, r1) + .6
    return spotted(Part((-w, -L - .3, -w), (w, .8 * r0 + .4, w)), form, tone, .98, .42, seed, lambda p: -p[:, 2] - 1.15)


def stinger(L, r):
    def form(p):
        f = np.clip(-p[:, 1] / L, 0, 1)
        rib = .13 * np.abs(np.sin(f * 17 + .5 * p[:, 0])) * (f < .74)
        return np.max([np.hypot(p[:, 0], p[:, 2] - .55 * f * f) - r * (1 - f ** 2.1) - rib - .03, p[:, 1] - .5, -L - p[:, 1]], 0)

    def tone(p):
        f = np.clip(-p[:, 1] / L, 0, 1)
        return .02 - .42 * step(.40, .08, np.abs(np.sin(f * 17 + .5 * p[:, 0]))) * (f < .74) - .34 * step(.72, .78, f)
    q = Part((-r - .4, -L - .2, -r - .4), (r + .4, .8, r + 1)).add(NAIL, form, tone)
    q.cell = .14
    return q


def wing(L, w, hind, tip):
    """Half of a wing, along -y, its front edge out (+x). The far half is torn."""
    full = L * 2

    def outline(p):
        y = -p[:, 1] + (L if tip else 0)
        f = np.clip(y / full, 0, 1)
        fore = w * .42 * np.sin(np.clip(f * 1.25 + .05, 0, 1) * math.pi * .5) * (1 - f ** 7)
        aft = w * (.62 if hind else .48) * np.sin(np.clip(f * 1.08 + .04, 0, 1) * math.pi) ** .62
        rag = .0 if not tip else .38 * np.abs(np.sin(y * 2.3 + 1)) * step(L * .9, L * 1.5, y) + .9 * step(.14, .0, np.abs(np.sin(y * .83 + 2))) * step(L, L * 1.3, y)
        return np.max([p[:, 0] - fore - .12, -p[:, 0] - aft + rag, y - full + .2], 0), f, fore, aft

    def sheet(p):
        d, f, *_ = outline(p)
        y = -p[:, 1] + (L if tip else 0)
        wave = .16 * np.sin(p[:, 0] * 2.1 + y * .35)
        return np.max([d, np.abs(p[:, 2] + wave) - (.11 + .10 * step(.25, 0, f)), p[:, 1] - (.45 if tip else .5), -L - p[:, 1] - (.0 if tip else .05)], 0)

    def veins(p):
        d, f, fore, aft = outline(p)
        y = -p[:, 1] + (L if tip else 0)
        s = (p[:, 0] + aft) / np.maximum(fore + aft, .2)                                      # across it: 0 behind, 1 in front
        long = step(.13, .04, np.abs(np.sin((s * (5 if not hind else 6) + .25 * f) * math.pi)) * (fore + aft) / 5)
        k = np.floor(s * (5 if not hind else 6) + .25 * f)
        cross = step(.10, .03, np.abs(np.sin(y * 1.55 + k * 2.4 + s * 3)) * .6) * (np.sin(k * 7 + np.floor(y * .5) * 3) > -.1)
        return np.clip(long + .75 * cross + step(-.20, -.08, d) * (p[:, 0] > 0), 0, 1)
    q = Part((-w - .3, -L - .3, -.7), (w, .8, .7)).add(WING, sheet, lambda p: .10 - .52 * veins(p) - .16 * step(.18, 0, outline(p)[1]) + .05 * noise(p, .8))
    q.cell = WINGS
    return q


# ---- Put together. Stood as it stands when it has just noticed you: knees bent, bowed forward, hands open. ----

HIP = 14.5
AT = {'body': (0, HIP + 1.6, .6), 'torso': (0, HIP + 3.3, .6), 'neck': (0, HIP + 13.5, .6), 'head': (0, HIP + 15.9, -.35)}
REST = {'torso': (-30, 0, 0), 'neck': (-10, 0, 0), 'head': (28, 0, 0),
        'arm': (40, 0, 70), 'forearm': (74, 0, -18), 'hand': (-16, 18, 0), 'arm_low': (-8, 0, 40), 'forearm_low': (78, 0, 4), 'hand_low': (-4, 40, 0),
        'leg': (48, -20, 12), 'shin': (-78, 0, 0), 'foot': (30, 0, 0)}
ARMS = {'': ((4.75, HIP + 11.4, .7), 6.9, 6.6, 1.22), '_low': ((4.05, HIP + 7.3, .9), 6.0, 6.0, 1.05)}
TAIL = [(3.1, 2.25, 2.35), (3.0, 2.35, 2.25), (2.9, 2.2, 2.0), (2.7, 1.95, 1.65), (2.4, 1.6, 1.3)]
CURL = [(-58, 0, 0), (-4, 0, 0), (-12, 0, 0), (-16, 0, 0), (-18, 0, 0)]


def sculpt():
    bones, parts, same = {'root': ((0, 0, 0), (0, 0, 0), None)}, {}, np.eye(3)

    def bone(n, at, up, rest=(0, 0, 0), part=None):
        bones[n] = (tuple(float(v) for v in at), tuple(rest), up)
        if part is not None:
            parts[n] = (part, same, np.array(at, float))
    bone('body', AT['body'], 'root', part=pelvis())
    bone('torso', AT['torso'], 'body', REST['torso'], torso())
    bone('neck', AT['neck'], 'torso', REST['neck'], neck())
    bone('hood', AT['neck'], 'neck', (6, 0, 0), hood())
    bone('head', AT['head'], 'neck', REST['head'], head())
    h = np.array(AT['head'])
    for s, m in (('left', 1), ('right', -1)):
        bone('eye_' + s, h + DROP * (m, 1, 1), 'head', part=eye(m))
    bone('teeth', h, 'head', part=teeth(True))
    # (Its jaw turns at the back; what hangs on it is measured from there.)
    hinge = np.array([0, -.3, .7])
    bone('jaw', h + hinge, 'head', (-6, 0, 0))
    for n, f in (('jaw', jaw()), ('teeth_low', teeth(False))):
        g = FB._moved(f, -hinge)
        if n != 'jaw':
            bone(n, h + hinge, 'jaw')
        parts[n] = (g, same, h + hinge)
    bone('tongue', h + (0, -2.35, -1.3), 'jaw', part=tongue())
    for s, m in (('left', 1), ('right', -1)):
        put = (lambda q: q) if m > 0 else FB._mirror
        flip = lambda r: (r[0], r[1] * m, r[2] * m)  # noqa: E731
        # Feelers: up, forward, and over.
        a, up = h + (.95 * m, 5.35, -2.05), 'head'
        for i, (L, r0, r1, rest) in enumerate(((2.4, .21, .17, (150, 0, -14)), (2.8, .17, .13, (18, 0, -8)), (3.2, .13, .08, (22, 0, -6)))):
            n = 'feeler_%s_%d' % (s, i + 1)
            bone(n, a, up, flip(rest), feeler(L, r0, r1))
            a, up = a + (0, -L, 0), n
        for low, (at, L, K, k) in ARMS.items():
            at = np.array(at) * (m, 1, 1)
            e, w = at - (0, L, 0), at - (0, L + K, 0)
            bone('arm%s_%s' % (low, s), at, 'torso', flip(REST['arm' + low]), put(limb(FB.upper(L), k)))
            bone('forearm%s_%s' % (low, s), e, 'arm%s_%s' % (low, s), flip(REST['forearm' + low]), put(limb(FB.fore(K), k * 1.04)))
            hk = 1.30 if not low else 1.15
            hand = 'hand%s_%s' % (low, s)
            bone(hand, w, 'forearm%s_%s' % (low, s), flip(REST['hand' + low]), put(grown(palm(), hk)))
            for i, kn in enumerate(DIGITS):
                a = w + np.array(kn) * hk * (m, 1, 1)
                l0, l1 = np.array((1.15, 1.28, 1.20, .95)[i]) * hk, np.array((.95, 1.02, .98, .80)[i]) * hk
                f = 'finger%s_%s_%d' % (low, s, i + 1)
                bone(f, a, hand, flip((26 + 4 * i, 0, (9, 2, -5, -12)[i])), digit(float(l0), .185 * hk, False))
                bone(f.replace('finger', 'claw'), a - (0, l0, 0), f, (34, 0, 0), digit(float(l1), .165 * hk, True))
            a = w + np.array((.62, -.75, -.24)) * hk * (m, 1, 1)
            f = 'finger%s_%s_5' % (low, s)
            bone(f, a, hand, flip((34, 0, 46)), digit(.95 * hk, .20 * hk, False))
            bone(f.replace('finger', 'claw'), a - (0, .95 * hk, 0), f, flip((22, 0, -20)), digit(.80 * hk, .18 * hk, True))
        hip = np.array((1.75 * m, HIP, .6))
        knee = hip - (0, 8.4, 0)
        ankle = knee + np.array(FB.ANKLE) * (m * 1.12, 1.0, 1.12)
        bone('leg_' + s, hip, 'body', flip(REST['leg']), put(limb(FB.thigh(), 1.16, 1.12)))
        bone('shin_' + s, knee, 'leg_' + s, flip(REST['shin']), put(limb(FB.shin(), 1.12)))
        bone('foot_' + s, ankle, 'shin_' + s, flip(REST['foot']), put(painted(grown(foot(), 1.25), {})))
        for n, at, L, w, hind, rest in (('wing', (1.25, HIP + 12.1, 2.9), 13.4, 4.1, False, (-24, -18, 108)), ('wing_low', (1.35, HIP + 10.2, 3.1), 11.6, 4.7, True, (-30, -26, 76))):
            at = np.array(at) * (m, 1, 1)
            bone('%s_%s' % (n, s), at, 'torso', flip(rest), put(wing(L, w, hind, False)))
            bone('%s_tip_%s' % (n, s), at - (0, L, 0), '%s_%s' % (n, s), flip((-8, 0, 5)), put(wing(L, w, hind, True)))
    a, up = np.array((0, HIP + .6, 2.2)), 'body'
    for i, ((L, r0, r1), rest) in enumerate(zip(TAIL, CURL)):
        bone('tail_%d' % (i + 1), a, up, rest, ring(L, r0, r1, 20 + i))
        a, up = a - (0, L, 0), 'tail_%d' % (i + 1)
    bone('stinger', a + (0, .35, 0), up, (-10, 0, 0), stinger(5.4, 1.12))
    return bones, parts


def model():
    R.RAMPS = RAMPS
    FB.sculpt, FB.SIZE, FB.NAME, FB.CELL = sculpt, SIZE, NAME, BODY
    return FB.model()


if __name__ == '__main__':
    m, rgb, used, count = model()
    print(len(m['elements']), 'faces', used, 'rows used', sorted(count.items(), key=lambda t: -t[1])[:10])
    if len(sys.argv) > 1 and sys.argv[1] == '--sheet':
        face = ('--face' in sys.argv) and (15.0, (0, 20.6, -6.0))
        FB.picture(m, rgb, sys.argv[2], [{}], [int(v) for v in sys.argv[3].split(',')] if len(sys.argv) > 3 and sys.argv[3][0] != '-' or len(sys.argv) > 3 and ',' in sys.argv[3] else (0, -40, 180), zoom=46.0, cell=900, face=face)
    else:
        f = os.path.join(ASSETS, 'models/bb/%s.bbmodel' % NAME)
        json.dump(m, open(f, 'w'), separators=(',', ':'))
        # (One spot of plain white, in the last corner: what his wounds are lined with is coloured by itself.)
        rgb.putpixel((rgb.width - 1, rgb.height - 1), (255, 255, 255, 255)[:len(rgb.getbands())])
        rgb.save(os.path.join(ASSETS, 'textures/entity/%s.png' % NAME), optimize=True)
        print(os.path.getsize(f), 'bytes')
