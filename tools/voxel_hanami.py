#!/usr/bin/env python3
"""Hanami sculpted in small cubes (docs/DISASTERS.md): a forest that stood up, as white as a stripped branch.

As the show has it: enormous, every muscle with an edge; ink run into the white; no eyes, but two boughs growing out of where they would be; bare
teeth in a square jaw; a white cloth over its left shoulder, and under that the arm it keeps covered, which is wood with a bud in it; black trousers,
a sash, bare feet.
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
fb.CORNER, fb.GRIN = 1.22, 29.92
BIG, CHIN, NECK = 1.18, 28.38, 27.9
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
    """One of the two out of its eyes: grey-brown, up and out and then up again, forked like a deer's."""
    lines = [([(0, 0, .5), (.25, .2, -.7), (.9, .75, -1.5), (1.25, 1.75, -1.9), (1.1, 2.9, -1.85), (1.35, 3.8, -2.1)], [.34, .36, .32, .26, .17, .05]),
             ([(.95, .85, -1.55), (1.75, 1.15, -1.9), (2.1, 1.85, -2.2), (2.0, 2.6, -2.2)], [.24, .20, .14, .04]),
             ([(1.2, 1.9, -1.9), (.6, 2.55, -2.3), (.55, 3.25, -2.45)], [.18, .13, .04])]
    if fork:
        lines.append(([(1.72, 1.1, -1.9), (2.5, 1.0, -2.3), (2.9, 1.5, -2.5)], [.14, .1, .03]))

    def form(p):
        return np.min([curve(p, a, r) for a, r in lines], 0) + .035 * np.sin(p[:, 1] * 9 + p[:, 0] * 5)
    q = Part((-.6, -.6, -3), (3.3, 4.2, 1.1)).add(WOOD, form, lambda p: .22 + .12 * noise(p, 4) - .3 * groove(p[:, 1] * 2 + p[:, 0], .6, .18))
    q.cell = .105
    return q


def torso():
    q = Part((-6, 16.5, -4), (6, 32, 4.8)).add(SKIN, D.chest, lambda p: -.04 + ink(D.chest, 1.0)(p) + .04 * noise(p, 1.1))
    return D.strokes(q, INK, .52, .55, 1.3)


def hips():
    def form(p):
        q = sym(p)
        return join(ball(p, (0, 18.0, .3), (3.0, 1.9, 2.1)), ball(q, (1.3, 17.2, 1.2), (1.5, 1.7, 1.3)), k=.5)

    def sash(p):
        y = p[:, 1] - 19.3 + .12 * p[:, 2] + .1 * np.sin(p[:, 0] * 1.7)
        return np.max([np.hypot(p[:, 0] / 2.95, (p[:, 2] - .35) / 2.25) - 1 - .05 * np.sin(y * 7 + p[:, 0]), np.abs(y) - .85], 0)
    q = Part((-4, 14.6, -3), (4, 21.2, 3.4)).add(CLOTH, form, lambda p: -.05 + .06 * noise(p, 1.5)).add(SASH, sash, lambda p: -.1 - .4 * groove(p[:, 1] * 1.6 + .5 * np.sin(p[:, 0] * 1.2 + p[:, 2]), .9, .2))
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


def shawl():
    """White, thrown over its left shoulder and across: heavy folds from the neck down to its elbow."""
    def form(p):
        # Over the slope of its shoulder; open below.
        y = p[:, 1]
        k = np.clip((27.6 - y) / 7.5, 0, 1)
        a = np.arctan2(p[:, 2] - .3, p[:, 0] - 2.0)
        W = 1.5 + 3.3 * np.sqrt(k) + .2 * k
        r = np.hypot((p[:, 0] - 1.9) / (W * .98), (p[:, 2] - .3) / (W * .82 + .5))
        fold = .22 * np.sin(a * 7 + k * 3) * k + .1 * np.sin(y * 2.2 + a * 3)
        d = np.abs((r - 1) * W + fold) - .2
        hem = 20.4 - 1.0 * np.cos(a) + .3 * np.sin(a * 5)
        cap = np.maximum(y - 27.9, hem - y)
        # (Across its chest to the other side, and gone behind its neck.)
        side = -1.6 - p[:, 0] + .25 * (27 - y)
        return np.max([d, cap, side], 0)

    def roll(p):
        return curve(p, [(-2.3, 26.2, 1.6), (-1.0, 27.6, 1.9), (1.2, 28.2, 1.3), (2.0, 27.9, -.4), (.9, 26.9, -2.1), (-1.0, 25.2, -2.6), (-2.3, 23.6, -2.5)], [.4, .62, .7, .68, .62, .5, .25]) - .09 * np.sin(p[:, 0] * 5 + p[:, 1] * 3)
    fold = lambda p: -.42 * groove(np.arctan2(p[:, 2] - .3, p[:, 0] - 2.0) * 1.15 + np.clip((27.6 - p[:, 1]) / 15, 0, 1), .9, .2) + .04 * noise(p, 2)  # noqa: E731
    q = Part((-4.2, 18.4, -5.4), (7.6, 29.4, 6.2)).add(WRAP, form, fold).add(WRAP, roll, lambda p: .02 - .4 * groove(p[:, 0] * 1.1 + p[:, 1] * .8 + .3 * np.sin(p[:, 2] * 3), .8, .2))
    return q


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
        return D.strokes(q, INK, much, .7, seed)
    return go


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
    wide = lambda p: np.maximum(bare(p) - .42 * (1 + .35 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .4)) * step(-5.9, -5.2, p[:, 1]), -5.9 - p[:, 1])  # noqa: E731
    q.lo, q.hi = q.lo - .7, q.hi + .7
    D.strokes(q, INK, .5, .8, 2.2)
    return q.add(CLOTH, wide, lambda p: -.02 + .22 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .4))


AT = dict(D.LEGS) | {'torso': (0, 20.2, .4), 'neck': (0, 27.4, .4), 'head': (0, 29.3, .0), 'jaw': (0, 30.5, -.9), 'arm_left': (4.45, 26.6, .4), 'forearm_left': (5.5, 20.6, .6), 'hand_left': (6.05, 14.6, -.1)}


def sculpt():
    trunk = {'body': hips(), 'torso': torso(), 'neck': neck(), 'head': head(), 'jaw': bigger(fb.jaw()), 'teeth': bigger(fb.teeth(True)), 'teeth_low': bigger(fb.teeth(False))}
    trunk['jaw'].forms = [(c, f, t) for c, f, t in trunk['jaw'].forms if c != PINK]
    s, face = on_head(SOCKET), []
    for n, m in (('bough_left', 1), ('bough_right', -1)):
        b = bough(m > 0)
        face.append((n, 'head', s * (m, 1, 1), b if m > 0 else fb._mirror(b)))
    hang = [('shawl', 'torso', (1.5, 27, .4), fb._moved(shawl(), np.array([-1.5, -27, -.4]))), ('cloth', 'body', (.2, 18.9, -2.3), tail(3.4, False, False)), ('cloth_tip', 'cloth', (.2, 15.5, -2.3), tail(3.0, True, False))]
    limbs = dict(arm=limb(fb.upper, 1.42, .7), forearm=limb(fb.fore, 1.45, 2.9), hand=lambda: grown(fb.palm(), 1.32), big=1.22, leg=lambda: trousers(fb.slim(fb.thigh(), 1.06, 1.08), .28), shin=shin, foot=lambda: fb.slim(fb.foot(), 1.12))
    bones, parts = D.sculpt(AT, D.REST, trunk, limbs, hang, face)
    # The arm it keeps under that cloth is wood from the shoulder down, and there is a bud in the back of it.
    for n in ('arm_left', 'forearm_left', 'hand_left'):
        q = parts[n][0]
        bark = lambda p: .10 - .45 * groove(np.arctan2(p[:, 0], p[:, 2]) * 1.3 + .35 * np.sin(p[:, 1] * 1.1), .62, .2) + .08 * noise(p, 3)  # noqa: E731
        q.forms = [(WOOD, f, bark) for c, f, t in q.forms if c == SKIN]
    for n in bones:
        if n.endswith(tuple('123456')) and '_left_' in n:
            q = parts[n][0]
            q.forms = [(WOOD, f, t) for c, f, t in q.forms]
    at = np.array(AT['hand_left']) + (.5, 1.1, .5)
    petal = lambda p: np.min([ball(p - .34 * np.array([np.sin(i * 1.257), np.cos(i * 1.257), 0]), (0, 0, .1), (.30, .30, .20)) for i in range(5)], 0)  # noqa: E731
    bud = Part((-.9, -.9, -.6), (.9, .9, .7)).add(OLIVE, lambda p: ball(p, (0, 0, 0), (.62, .62, .25))).add(PETAL, petal, .12).add(WRAP, lambda p: ball(p, (0, 0, .24), .18), .1)
    bud.cell = .10
    bones['flower'] = (tuple(at), (0, 0, 0), 'forearm_left')
    parts['flower'] = (bud, np.eye(3), at)
    return bones, parts


if __name__ == '__main__':
    D.main(NAME, sculpt)
