#!/usr/bin/env python3
"""Hanami sculpted in small cubes (docs/DISASTERS.md): a forest that stood up, as white as a stripped branch.

As the show has it: enormous, every muscle with an edge; ink run into the white; no eyes, but two boughs growing out of where they would be; bare
teeth in a square jaw; its left shoulder and all of that arm sewn into white cloth, with crosses of black thread down the seams, and under that the arm
it keeps covered, which is wood with a bud in it (the bones wrap_*: shrink them to nothing and there it is); loose black trousers, a white sash with a
bow in it, bare feet.
Run: python3 -B tools/voxel_hanami.py [--sheet OUT.png [clip times] [yaws] [--face y zoom]]
"""
import numpy as np
from scipy.interpolate import PchipInterpolator

import disaster_body as D
import voxel_finger_bearer as fb
from disaster_body import grown
from voxel_finger_bearer import BLOOD, CLOTH, FLESH, IRIS, NAVY, OLIVE, PINK, SKIN, TOOTH, VOID, WHITE, ink, noise, over, sym
from voxel_rika import Part, ball, curve, groove, join, rod, step

NAME = 'hanami_voxel'
SKINS = '35323c 625e68 8f8b93 b6b2b6 d2cfcf e4e1de f1efea fcfaf6'
INK, WOOD, WRAP, PETAL, SASH = NAVY, FLESH, WHITE, IRIS, PINK
D.ramps(SKIN=SKINS, BLOOD=SKINS, NAVY='040306 08070b 0d0b12 141119 1d1a24 292530 393540 504b58', FLESH='15100d 261d17 3a2d23 4f3f31 655341 7d6954 96826b b3a088',
        OLIVE='13200c 22380f 345213 4a6e1b 638b28 80a73c a2c25c c6dc8a', PINK='6a6660 8f8a82 b0aaa0 cbc6bb ddd9ce eae7de f4f2ec fdfcf8', CLOTH='050507 09090c 0f0f13 16161b 1f1f26 2a2a33 383843 4b4b58',
        TOOTH='4e4a48 7d7872 a8a299 c9c4ba dedad0 ece9e0 f6f4ee ffffff', GUM='0a070a 130d12 1c141a 271c23 33262e 41323b 524149 67545c', VOID='030203 060506 0a080a 0f0c0f 151115 1c171c 251f25 302830',
        WHITE='7d7a78 a09c98 bdb9b3 d3d0c9 e2dfd8 eeebe5 f6f4f0 fefdfb', IRIS='2a0410 52081e 7e0f2e a8193f cc2f54 e4557a f08aa6 fbc9d6')

fb.HIGH = np.array([28.38, 28.62, 29.02, 29.6, 30.2, 30.9, 31.6, 32.3, 32.8, 33.2, 33.45, 33.56])
fb.WIDE = PchipInterpolator(fb.HIGH, [.72, 1.10, 1.30, 1.38, 1.40, 1.50, 1.54, 1.46, 1.26, .94, .62, .24])
fb.FORE = PchipInterpolator(fb.HIGH, [1.22, 1.46, 1.58, 1.62, 1.62, 1.60, 1.62, 1.52, 1.3, .95, .62, .2])
fb.BACK = PchipInterpolator(fb.HIGH, [.15, .35, .70, 1.10, 1.42, 1.62, 1.66, 1.52, 1.26, .92, .6, .2])
fb.CORNER, fb.GRIN = 1.30, 29.80
BIG, CHIN, NECK = 1.34, 28.38, 27.5
SOCKET = np.array([.66, 31.10, -1.50])
bigger = lambda q: grown(q, BIG, (0, CHIN, -.1), (0, NECK, -.75))  # noqa: E731
on_head = lambda v: (np.array(v) - (0, CHIN, -.1)) * BIG + (0, NECK, -.75)  # noqa: E731


def head():
    def form(p):
        q = sym(p)
        d = fb.skull(p)
        d = over(d, curve(q, [(.12, 31.5, -1.52), (.75, 31.72, -1.42), (1.28, 31.35, -.95)], [.24, .28, .2]))                   # a heavy brow
        d = join(d, curve(q, [(.0, 31.5, -1.62), (.0, 30.9, -1.78), (.0, 30.5, -1.78)], [.16, .2, .24]), k=.14)               # its nose
        d = over(d, curve(q, [(1.34, 30.9, -.75), (1.05, 30.5, -1.25), (.5, 30.45, -1.6)], [.22, .24, .14]))                 # cheekbones
        d = over(d, curve(q, [(.0, 32.2, -1.62), (.0, 33.2, -1.05), (.0, 33.5, 0), (0, 33.2, .9)], [.1, .12, .12, .1]))
        return np.maximum(d, -ball(q, SOCKET, (.44, .36, .5)))

    def whole(p):
        low = np.minimum(fb.parting(fb.round_it(p)) - p[:, 1], -p[:, 2] + .12)
        return np.max([form(p), low, -fb.hole(p)], 0)

    def lining(p):
        return np.max([fb.skull(p) + .22, -fb.hole(p) - .16, 28.9 - p[:, 1], p[:, 2] - .3, p[:, 1] - 30.5], 0)

    def marks(p):
        """Round its eyes, down either side of its nose, over its skull from the front to the back, and by its jaw."""
        u, y = fb.round_it(p), p[:, 1]
        a = np.arctan2(np.abs(p[:, 0]), -(p[:, 2] + .1))
        hole = np.hypot((np.abs(p[:, 0]) - .66) / .66, (y - 31.08) / .44) - 1 + .2 * np.sin(u * 9)
        runs = [fb.seg(u, y, s) - w for s, w in (([(.52, 30.9), (.34, 30.5), (.40, 30.2)], .09), ([(1.05, 31.2), (1.5, 31.5), (1.9, 31.1)], .11), ([(1.35, 30.7), (1.62, 30.1), (1.45, 29.5)], .12),
                                                 ([(.30, 31.9), (.38, 32.5), (.22, 33.0)], .10), ([(.95, 32.0), (1.1, 32.6)], .12), ([(1.9, 32.2), (2.3, 31.6), (2.2, 30.8)], .15), ([(3.2, 32.7), (3.4, 31.6), (3.1, 30.6)], .16), ([(.62, 29.0), (.55, 28.7), (.85, 28.55)], .08))]
        front = np.where(p[:, 2] < -.2, hole, 9)
        return np.minimum(front, np.min(runs, 0)) + .03 * np.sin(y * 13) + 0 * a
    q = Part((-2.1, 28.2, -2.4), (2.1, 34.1, 2.1)).add(VOID, lining, -.2).add(SKIN, whole, lambda p: -.02 + .9 * fb.face(p) + ink(form, .7, .13)(p))
    q.add(INK, lambda p: np.maximum(whole(p) - .015, marks(p)), -.25).add(VOID, lambda p: np.max([ball(sym(p), SOCKET, (.46, .38, .5)), fb.skull(p) + .10], 0), -.3)
    q.cell = fb.HEADS
    return bigger(q)


def bough(fork):
    """One of the two out of its eyes: short, thick and brown, out of the socket and then straight up past its skull, and two stumps of branches on it."""
    lines = [([(0, -.05, .7), (.06, .05, -.45), (.22, .55, -.95), (.42, 1.5, -1.0), (.52, 2.6, -.75), (.86, 3.7, -.6), (.95, 4.6, -.5)], [.44, .50, .47, .42, .36, .27, .10]),
             ([(.38, 1.35, -1.0), (.98, 1.85, -1.15), (1.38, 2.5, -1.1), (1.46, 3.2, -1.05)], [.32, .27, .21, .09]),
             ([(.52, 2.65, -.75), (.10, 3.15, -.95), (-.08, 3.75, -1.0)], [.28, .20, .08])]
    if fork:
        lines.append(([(1.3, 2.3, -1.1), (1.85, 2.55, -1.3), (2.1, 3.05, -1.3)], [.18, .13, .05]))

    def form(p):
        return np.min([curve(p, a, r) for a, r in lines], 0) + .04 * np.sin(p[:, 1] * 8 + p[:, 0] * 5) + .03 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5)

    def root(p):
        """What holds on to the bone round it."""
        return np.min([curve(p, [(.1 * np.cos(a), .1 * np.sin(a) - .05, -.25), (.52 * np.cos(a), .44 * np.sin(a) - .05, -.22), (.86 * np.cos(a + .25), .70 * np.sin(a + .25) - .05, .06)], [.2, .14, .04]) for a in np.arange(6) * 1.047 + .3], 0)
    q = Part((-1.1, -1.0, -2), (2.4, 5.0, 1.2)).add(WOOD, form, lambda p: .16 + .12 * noise(p, 4) - .34 * groove(np.arctan2(p[:, 0] - .3, p[:, 2] + .9) * 1.1 + .4 * np.sin(p[:, 1] * 1.3), .55, .18)).add(WOOD, root, -.05)
    q.cell = .105
    return q


def torso():
    q = Part((-6, 16.5, -4), (6, 32, 4.8)).add(SKIN, D.chest, lambda p: -.04 + ink(D.chest, 1.0)(p) + .04 * noise(p, 1.1))
    def tattoo(p):
        """The great marks of it: over its collarbones, round its breast and down each side of its belly, and a spine and ribs of ink behind."""
        q = sym(p)
        x, y, front = q[:, 0], q[:, 1], p[:, 2] < .6
        ragged = .10 * np.sin(y * 5 + x * 3) + .06 * np.sin(y * 11)
        on = [fb.seg(x, y, r) - w for r, w in (([(.9, 27.3), (2.0, 26.7), (3.2, 27.0)], .20), ([(.25, 25.9), (.35, 24.6), (.30, 23.6)], .17), ([(1.0, 23.35), (2.4, 23.1), (3.6, 23.9), (3.9, 25.1)], .24),
                                               ([(1.55, 25.9), (2.5, 25.4), (3.2, 25.6)], .20), ([(1.9, 22.3), (1.6, 21.2), (1.85, 20.2)], .20), ([(2.5, 22.2), (2.9, 21.2)], .19), ([(.85, 21.9), (.75, 21.3)], .11), ([(.8, 20.9), (.7, 20.2)], .11))]
        back = [fb.seg(x, y, r) - w for r, w in (([(0, 27.4), (.1, 24), (0, 20)], .26), ([(.6, 26.4), (2.2, 26.0), (3.8, 26.6)], .26), ([(.7, 24.9), (2.4, 24.0), (3.3, 24.6)], .24), ([(.7, 23.3), (2.0, 22.1), (2.6, 22.6)], .21), ([(.6, 21.7), (1.5, 20.8)], .18))]
        return np.where(front, np.min(on, 0), np.min(back, 0)) + ragged
    q.add(INK, lambda p: np.maximum(D.chest(p) - .025, tattoo(p)), -.3)
    return D.strokes(q, INK, .42, .8, 1.3)


def hips():
    def form(p):
        q = sym(p)
        return join(ball(p, (0, 18.0, .3), (3.0, 1.9, 2.1)), ball(q, (1.3, 17.2, 1.2), (1.5, 1.7, 1.3)), k=.5)

    def sash(p):
        y = p[:, 1] - 19.3 + .12 * p[:, 2] + .1 * np.sin(p[:, 0] * 1.7)
        return np.max([np.hypot(p[:, 0] / 2.95, (p[:, 2] - .35) / 2.25) - 1 - .05 * np.sin(y * 7 + p[:, 0]), np.abs(y) - .85], 0)
    q = Part((-4, 14.6, -3), (4, 21.2, 3.4)).add(CLOTH, form, lambda p: -.05 + .06 * noise(p, 1.5)).add(SASH, sash, lambda p: -.1 - .4 * groove(p[:, 1] * 1.6 + .5 * np.sin(p[:, 0] * 1.2 + p[:, 2]), .9, .2))
    def bow(p):
        q = sym(p)
        loop = np.maximum(ball(q, (1.65, 19.45, -2.45), (1.55, .98, .62)), -ball(q, (1.8, 19.40, -2.8), (.85, .42, .6)))
        return np.minimum(loop, ball(p, (0, 19.3, -2.5), (.50, .60, .48))) + .05 * np.sin(q[:, 0] * 6 + p[:, 1] * 3)
    q.add(SASH, bow, lambda p: .08 - .34 * groove(np.abs(p[:, 0]) * 1.1 + .6 * p[:, 1], .5, .16) - .25 * step(.62, .5, np.abs(p[:, 0])) * step(.4, .5, np.abs(p[:, 0])))
    q.cell = .15
    return q


def tail(L, last, back):
    """The ends of its sash, before it; behind, only trousers' slack."""
    def hang(p):
        fold = .12 * np.sin(p[:, 0] * 4 + .3 * p[:, 1])
        wide = .95 - (.15 if last else 0)
        end = -L - (.3 * np.abs(np.sin(p[:, 0] * 3)) if last else 0)
        return np.max([np.abs(p[:, 0] - .5) - wide, np.abs(p[:, 2] + fold) - .17, end - p[:, 1], p[:, 1] - .25], 0)
    return Part((-1.2, -L - .8, -.7), (2, .5, .7)).add(SASH, hang, lambda p: -.1 + .25 * np.sin(p[:, 0] * 4 + .3 * p[:, 1]) * (1 if back else -1))


def crosses(part, line, gap=1.05, wide=.30, deep=.10):
    """A seam, and what it was sewn with: one black cross after another. {line}: a place -> how far beside the seam, and how far along it."""
    forms = [f for _, f, _ in part.forms]

    def near(p):
        return np.min([f(p) for f in forms], 0) - .07

    def thread(p):
        off, on = line(p)
        k = (on / gap) % 1 - .5
        x = np.minimum(np.abs(off / wide - k * 2), np.abs(off / wide + k * 2))
        return np.max([near(p), x * wide * .72 - .075, np.abs(off) - wide, np.abs(k) * gap - wide * 1.05], 0)
    seam = lambda p: np.maximum(near(p) + .03, np.abs(line(p)[0]) - .06)  # noqa: E731
    return part.add(WOOD, seam, -.1).add(INK, thread, -.2)


def shawl():
    """Over its shoulder, up to its neck and across its breast: heavy, thick as a sail."""
    def form(p):
        d = np.minimum(ball(p, (4.7, 26.0, .4), (3.1, 2.7, 3.3)), curve(p, [(1.2, 28.3, .9), (2.8, 28.0, .7), (4.9, 27.0, .4)], [1.25, 1.75, 2.2]))
        d = join(d, ball(p, (2.3, 24.6, -.9), (2.75, 2.6, 2.75)), k=.8)
        d = join(d, ball(p, (2.5, 24.2, 1.5), (2.9, 3.6, 2.4)), k=.8)
        edge = np.where(p[:, 2] < .4, .45 - p[:, 0] + .42 * (27.6 - p[:, 1]) * .55 + .15 * np.sin(p[:, 1] * 4), -.5 - p[:, 0])
        hem = 21.6 + .30 * p[:, 0] + .22 * np.sin(p[:, 0] * 3 + p[:, 2] * 2)
        return np.max([d + .10 * np.sin(p[:, 0] * 2.1 + p[:, 1] * 2.9), edge * .8, hem - p[:, 1]], 0)
    fold = lambda p: .05 - .36 * groove(p[:, 0] * .55 + p[:, 1] * .95 + .35 * np.sin(p[:, 2] * 1.6), 1.15, .13) + .04 * noise(p, 2)  # noqa: E731
    q = Part((-1.4, 20.6, -4.6), (8.2, 30.2, 5.2)).add(WRAP, form, fold)
    return crosses(q, lambda p: (np.where(p[:, 2] < 1, p[:, 0] - 2.35 - .18 * (26 - p[:, 1]), 9), p[:, 1]), 1.25, .36)


def wrap(L, low):
    """That cloth again, round its arm; the lower of them goes on over its hand and is tied off there, like a sack."""
    def form(p):
        y, a = p[:, 1], np.arctan2(p[:, 0], -p[:, 2])
        k = np.clip(-y / L, 0, 2)
        if low:
            r = np.interp(k, [-.1, 0, .25, .6, .92, 1.0, 1.1, 1.3, 1.6, 1.85, 1.95], [1.85, 2.0, 2.0, 1.7, 1.38, 1.30, 1.55, 1.68, 1.55, 1.05, .2])
        else:
            r = np.interp(k, [-.3, 0, .3, .8, 1.05], [2.1, 2.45, 2.4, 2.05, 2.0])
        fold = .11 * np.sin(y * 3.4 + 1.5 * np.sin(a * 2)) + .07 * np.sin(a * 5 + y)
        return np.max([np.hypot(p[:, 0], p[:, 2] * .94) - r + fold, -L * (1.93 if low else 1.04) - y, y - (.5 if low else 1.2)], 0)
    q = Part((-2.9, -L * 2.0 - .2, -2.9), (2.9, 1.5, 2.9)).add(WRAP, form, lambda p: .04 - .34 * groove(p[:, 1] * 1.0 + .45 * np.sin(np.arctan2(p[:, 0], -p[:, 2]) * 2 + p[:, 1] * .4), 1.0, .13))
    if low:
        q.add(WOOD, lambda p: np.maximum(form(p) - .09, np.abs(np.abs(p[:, 1] + L * .97) - .18) - .09), -.05)
    return crosses(q, lambda p: (np.where(p[:, 2] < 0, p[:, 0] - .25 - .2 * np.sin(p[:, 1] * .8), 9), p[:, 1]), 1.2, .34)


def neck():
    def form(p):
        q = sym(p)
        d = rod(p, (0, 26.4, .5), (0, 29.6, .1), 1.75, 1.45)
        return np.maximum(over(d, curve(q, [(.3, 26.4, -1.2), (.95, 27.8, -1.0), (1.4, 29.3, -.3)], [.3, .42, .4])), p[:, 1] - 30)
    q = Part((-2.5, 25.6, -2.3), (2.5, 30.4, 2.6)).add(SKIN, form, lambda p: -.05 + ink(form, .8, .16)(p))
    q.cell = .15
    return D.strokes(q, INK, .5, .8, 4.1)


def limb(make, k, seed, much=.5):
    def go(*a):
        q = fb.slim(make(*a), k)
        flesh = q.forms[0][1]

        def bands(p):
            """Brushed round it on the slant, thick to thin, and broken."""
            a = np.arctan2(p[:, 0], -p[:, 2])
            f = (p[:, 1] * .62 + a * .34 + seed + .12 * np.sin(a * 3 + p[:, 1])) % 1
            return np.abs(f - .5) - .15 * np.clip(.55 + np.sin(a * 1.5 + 5 * np.floor(p[:, 1] * .62 + a * .34 + seed)) - .35, 0, 1) + .012
        q.add(INK, lambda p: np.maximum(flesh(p) - .02, bands(p)), -.3)
        return D.strokes(q, INK, much, .7, seed)
    return go


def fist():
    q = grown(fb.palm(), 1.46)
    flesh = q.forms[0][1]
    return q.add(INK, lambda p: np.maximum(flesh(p) - .02, np.minimum(p[:, 1] + 1.75 + .2 * np.sin(p[:, 0] * 5), np.abs(p[:, 1] + .2 + p[:, 0] * .5) - .2)), -.2)


def trousers(part, loose):
    def grow(f):
        return lambda p: f(p) - loose * (1 + .35 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .4))
    part.lo, part.hi = part.lo - 1, part.hi + 1
    part.forms = [(CLOTH, grow(f), lambda p: -.02 + .22 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .4)) for _, f, _ in part.forms]
    return part


def shin():
    """Trousers to the middle of it, gathered, and bare below."""
    q = fb.slim(fb.shin(), 1.05, 1.03)
    bare = q.forms[0][1]
    wide = lambda p: np.maximum(bare(p) - .80 * (1 + .35 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .4)) * step(-5.9, -5.2, p[:, 1]), -5.9 - p[:, 1])  # noqa: E731
    q.lo, q.hi = q.lo - 1.2, q.hi + 1.2
    D.strokes(q, INK, .5, .8, 2.2)
    return q.add(CLOTH, wide, lambda p: -.02 + .22 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .4))


AT = dict(D.LEGS) | {'torso': (0, 20.2, .4), 'neck': (0, 27.4, .4), 'head': (0, 29.3, .0), 'jaw': (0, 30.5, -.9), 'arm_left': (4.45, 26.6, .4), 'forearm_left': (5.5, 20.6, .6), 'hand_left': (6.05, 14.6, -.1)}


def veins(flesh, seed, forks):
    """Like lightning down it, or a root: one from end to end that never goes straight, and others off that, each thinner than what it came from."""
    def on(p):
        a, y = np.arctan2(p[:, 0], -p[:, 2]), p[:, 1]
        jag = lambda v, k: k * (2 * np.abs((v * .42 + seed) % 1 - .5) - .5) + .18 * np.sin(v * 3.1 + seed)  # noqa: E731
        near = lambda b, w: np.abs((a - b + np.pi) % (2 * np.pi) - np.pi) * np.hypot(p[:, 0], p[:, 2]) - w  # noqa: E731
        d = np.minimum(near(.7 + jag(y, .9), .20), near(-2.2 + jag(y + 1.1, .9), .17))
        if forks:
            for i in range(5):
                top = -.2 - 1.35 * i
                down = top - y
                side = 1 if i % 2 else -1
                for root in (.7, -2.2):
                    went = np.clip(down, 0, 2)
                    b = root + jag(np.full_like(y, top), .9) + side * (went * .62 + .16 * np.sin(went * 5 + i))
                    d = np.minimum(d, np.where((down > 0) & (down < 1.9), near(b, .15 - .05 * went), 9))
        return d
    return lambda p: np.maximum(flesh(p) - .03, on(p))


BUD = (4.9, 28.3, .5)


def cup():
    """What it grows out of: wood, in leaves."""
    def leaf(p):
        d = np.full(len(p), 9.)
        for i in range(5):
            a = i * 1.257 + .3
            x, z = p[:, 0] * np.cos(a) + p[:, 2] * np.sin(a), -p[:, 0] * np.sin(a) + p[:, 2] * np.cos(a)
            k = np.clip((p[:, 1] + .2) / 1.1, 0, 1)
            d = np.minimum(d, np.max([np.hypot(x - 1.05 - .30 * np.sin(k * 3), z * .8) - .52 * (1 - k * .8), -.3 - p[:, 1], p[:, 1] - .9], 0))
        return d
    q = Part((-2.2, -1.9, -2.2), (2.2, 1.6, 2.2)).add(WOOD, lambda p: join(ball(p, (0, -.5, 0), (1.15, .85, 1.15)), rod(p, (-.3, -1.8, 0), (0, -.4, 0), 1.2, .8), k=.5), lambda p: .05 - .4 * groove(np.arctan2(p[:, 0], p[:, 2]) * 1.4, .7, .2))
    q.add(OLIVE, leaf, -.45)
    q.cell = .14
    return q


# The flower itself is the one that hangs in the lush caves, the other way up and red: four wide petals with a point. Each is in three pieces with a hinge
# between them, so that it can be shut (client/disaster/DisasterRenderer) round what is in the middle of it.
PETAL_AT = (0, 1.25, 2.45, 3.6)
_half = PchipInterpolator([-.3, 0, .5, 1.1, 1.6, 2.2, 2.9, 3.35, 3.62], [.45, .62, 1.12, 1.42, 1.36, .98, .58, .30, .10])


def petal(i):
    """One of those pieces, its hinge at 0: outward is ahead of it, and it is hollow on the inside."""
    low, high = PETAL_AT[i], PETAL_AT[i + 1]

    def form(p):
        y = p[:, 1] + low
        edge = (np.abs(p[:, 0]) - _half(np.clip(y, -.3, 3.62))) * .8
        skin = np.abs(p[:, 2] + .55 - .26 * p[:, 0] ** 2) - .15
        return np.max([edge, skin, low - .12 - y, y - high - (.10 if i < 2 else 0)], 0)

    def tone(p):
        y, x = p[:, 1] + low, np.abs(p[:, 0])
        rim = _half(np.clip(y, -.3, 3.62)) - x
        t = np.interp(y, [0, .7, 1.4, 2.5, 3.6], [-.95, -.75, -.42, -.18, -.35]) - .30 * (rim < .24) + .16 * ((x > .34) & (x < .72)) - .12 * (x < .14)
        return t + .05 * noise(p, 3)
    q = Part((-1.7, -.4, -1.1), (1.7, high - low + .3, .6)).add(PETAL, form, tone)
    q.cell = .15
    return q


def stamens():
    def form(p):
        return np.min([rod(p, (0, -.1, 0), (.42 * np.cos(a), 1.0, .42 * np.sin(a)), .10, .07) for a in np.arange(5) * 1.257] + [np.minimum(9, ball(p, (.42 * np.cos(a), 1.05, .42 * np.sin(a)), .17)) for a in np.arange(5) * 1.257] + [ball(p, (0, 0, 0), .42)], 0)
    q = Part((-.9, -.5, -.9), (.9, 1.4, .9)).add(WRAP, form, -.1)
    q.cell = .12
    return q


def sculpt():
    trunk = {'body': hips(), 'torso': torso(), 'neck': neck(), 'head': head(), 'jaw': bigger(fb.jaw()), 'teeth': bigger(fb.teeth(True)), 'teeth_low': bigger(fb.teeth(False))}
    trunk['jaw'].forms = [(c, f, t) for c, f, t in trunk['jaw'].forms if c != PINK]
    s, face = on_head(SOCKET), []
    for n, m in (('bough_left', 1), ('bough_right', -1)):
        b = bough(m > 0)
        face.append((n, 'head', s * (m, 1, 1), b if m > 0 else fb._mirror(b)))
    hang = [('wrap_shoulder', 'torso', (1.5, 27, .4), fb._moved(shawl(), np.array([-1.5, -27, -.4]))), ('cloth', 'body', (-.3, 19.0, -2.75), tail(3.6, False, False)), ('cloth_tip', 'cloth', (-.3, 15.4, -2.75), tail(3.4, True, False)), ('sash', 'body', (-.9, 19.0, -2.7), fb.slim(tail(4.6, True, False), .8))]
    limbs = dict(arm=limb(fb.upper, 1.42, .7), forearm=limb(fb.fore, 1.45, 2.9), hand=lambda: fist(), big=1.34, leg=lambda: trousers(fb.slim(fb.thigh(), 1.06, 1.08), .55), shin=shin, foot=lambda: fb.slim(fb.foot(), 1.12))
    bones, parts = D.sculpt(AT, D.REST, trunk, limbs, hang, face)
    # The arm it keeps under that cloth is the other way about: black, from the shoulder to the ends of its claws, and what is drawn on it is white.
    for i, n in enumerate(('arm_left', 'forearm_left', 'hand_left')):
        q = parts[n][0]
        flesh = next(f for c, f, t in q.forms if c == SKIN)
        q.forms = [(INK, flesh, lambda p: .16 - .22 * groove(np.arctan2(p[:, 0], p[:, 2]) * 1.3 + .35 * np.sin(p[:, 1] * 1.1), .62, .2) + .05 * noise(p, 3))]
        q.add(WRAP, veins(flesh, 4.0 + 1.7 * i, n != 'hand_left'), .05)
    for n in bones:
        if n.endswith(tuple('123456')) and '_left_' in n:
            q = parts[n][0]
            q.forms = [(INK, f, t) for c, f, t in q.forms]
    for n, to, low in (('arm_left', 'forearm_left', False), ('forearm_left', 'hand_left', True)):
        a = np.array(AT[n])
        bones['wrap_' + n[:-5]] = (tuple(a), (0, 0, 0), n)
        parts['wrap_' + n[:-5]] = (wrap(float(np.linalg.norm(np.array(AT[to]) - a)), low), parts[n][1], a)
    # And what stands on that shoulder: shut, until it has been given something.
    at = np.array(BUD)
    bones['bud'] = (tuple(at), (0, 0, 0), 'torso')
    parts['bud'] = (cup(), np.eye(3), at)
    c = at + (0, .5, 0)
    bones['flower'] = (tuple(c), (0, 0, 0), 'bud')
    parts['flower'] = (stamens(), np.eye(3), c)
    for i in range(4):
        up = 'flower'
        for j, n in enumerate(('', '_mid', '_tip')):
            o = c + (0, PETAL_AT[j], 0)
            bones['petal_%d%s' % (i + 1, n)] = (tuple(o), (0, 45 + 90 * i, 0) if j == 0 else (0, 0, 0), up)
            parts['petal_%d%s' % (i + 1, n)] = (petal(j), np.eye(3), o)
            up = 'petal_%d%s' % (i + 1, n)
    return bones, parts


if __name__ == '__main__':
    D.main(NAME, sculpt)
