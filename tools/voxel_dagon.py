#!/usr/bin/env python3
"""Dagon sculpted in small cubes (docs/DISASTERS.md), as he is once he has a name to tell you: the sea, grown up.

As the show has him: an octopus the colour of wine for a head, tall as a dome, black blotches over its crown, running wet; eyes small, sunk and cold,
fold round fold about them; five thick arms for a beard, rolled outward so that the suckers show; shoulders like boulders that go straight up to it;
breast and shoulders plated in cream with stitches in it, black between; fins at his back; great fists.
Run: python3 -B tools/voxel_dagon.py [--sheet OUT.png [clip times] [yaws] [--face y zoom]]
"""
import numpy as np

import disaster_body as D
import voxel_finger_bearer as fb
from disaster_body import grown
from voxel_finger_bearer import BLOOD, CLOTH, FLESH, IRIS, NAVY, OLIVE, PINK, SKIN, TOOTH, VOID, WHITE, ink, noise, over, sym
from voxel_rika import Part, ball, curve, groove, join, rod, step

NAME = 'dagon_voxel'
REDS = '1c030a 340711 500c1c 701427 8a1f34 a13043 bb515d e29c9a'
RED, CREAM, INK = SKIN, PINK, CLOTH
D.ramps(SKIN=REDS, BLOOD=REDS, NAVY='160409 2a0810 400d18 5a1422 741d2e 8c2b3c a34252 bb626e', FLESH='3a1014 5f1d20 87302f ae4a43 cc6a5b de8c78 edb09a f9d6c4',
        OLIVE='2a2a06 4c4a0c 767214 a19c22 c8c238 e2dd62 f2ee9a fffcd8', PINK='6b4e3a 957557 b99a76 d3b892 e3cdab eedcc0 f6ead5 fdf7ea', CLOTH='050407 0a080d 110e15 19151e 221e29 2e2937 3d3748 524b5e',
        TOOTH='4e4a48 7d7872 a8a299 c9c4ba dedad0 ece9e0 f6f4ee ffffff', GUM='16040a 2a0810 420e18 5c1621 75222b 8d353a a5504f bd706a', VOID='030203 060405 0a0608 0f090b 150d10 1c1216 25181d 2f2026',
        WHITE='7d6a50 a8906c c7b28c dccba8 eaddc0 f3ead4 faf4e6 fffcf4', IRIS='050302 0b0604 150c07 24150c 352013 4a2e1c 664229 8a5f3f')
EYE = np.array([1.62, 31.15, -2.30])
MOUTH = np.array([0, 29.55, -2.35])


def sunk(p):
    """A head like a bag of water: a high broad dome, leaned back a little, heavy over the eyes."""
    q = sym(p)
    d = join(ball(p, (0, 33.4, .55), (3.05, 3.35, 3.15)), ball(p, (0, 31.0, -.9), (2.55, 2.2, 2.05)), k=1.2)
    d = over(d, curve(q, [(.35, 33.0, -2.35), (1.35, 32.35, -2.65), (2.35, 31.75, -1.85)], [.55, .58, .46]))         # its brow, over each eye
    d = over(d, curve(q, [(.30, 34.1, -2.25), (1.4, 33.7, -2.25), (2.5, 32.9, -1.4)], [.42, .46, .36]))           # and another fold over that
    d = over(d, curve(q, [(2.4, 30.9, -1.75), (1.65, 30.35, -2.55), (.6, 30.5, -2.85)], [.44, .48, .42]))         # and under
    d = over(d, curve(q, [(2.55, 30.2, -1.3), (1.7, 29.7, -2.1), (.7, 29.8, -2.6)], [.42, .44, .40]))
    return over(d, curve(q, [(2.3, 33.6, -.4), (2.95, 32.0, .5), (3.0, 29.4, 1.1)], [.6, .75, .9]))


def wetness(p, f=3.3):
    """What is running down him: thin and white."""
    a = np.arctan2(p[:, 0], -p[:, 2]) * f + .22 * np.sin(p[:, 1] * 1.6) + .1 * np.sin(p[:, 1] * 4.1)
    return step(.055, .02, np.abs(a % 1.25 - .6)) * (np.sin(p[:, 1] * 1.15 + 7 * np.floor(a / 1.25)) > .30)


def head():
    def blots(p):
        """Black on his crown and down the back of it, each its own shape."""
        w = p * 1.05 + .7 * np.sin(p[:, [1, 2, 0]] * 1.15)
        a = np.sin(w[:, 0] * 1.9 + .6) * np.sin(w[:, 2] * 1.6 + 1) + .55 * np.sin(w[:, 0] * 2.7 + w[:, 1] * 2.0)
        return np.max([sunk(p) - .03, .44 - a + np.maximum(0, 34.3 - p[:, 1] - .8 * np.maximum(0, p[:, 2])) * .55], 0)

    def folds(p):
        """Ring in ring round each of his eyes, drawn in as a whorl; furrows across his brow; and his gills."""
        q = sym(p)
        x, y = q[:, 0] - EYE[0], q[:, 1] - EYE[1]
        r, a = np.hypot(x * .86, y * 1.25), np.arctan2(y, x)
        rings = groove(r - .075 * a, .30, .10) * step(.60, .68, r) * step(1.9, 1.6, r) * (p[:, 2] < -.6)
        brow = groove(q[:, 1] + .30 * np.cos(q[:, 0] * 1.1), .62, .07) * step(33.2, 33.5, q[:, 1]) * step(35.6, 35.2, q[:, 1]) * (p[:, 2] < -.5) * (np.sin(q[:, 0] * 2.2 + 3 * np.round(q[:, 1] * 1.6)) > -.5)
        gill = groove(q[:, 1] * .9 + q[:, 2] * .55, .80, .13) * step(2.1, 2.5, q[:, 0]) * step(32.0, 31.2, q[:, 1]) * step(-.6, .0, q[:, 2])
        return np.clip(1.35 * rings + .8 * brow + gill, 0, 1)
    whole = lambda p: np.maximum(sunk(p), -ball(sym(p), EYE, (.80, .50, .7)))  # noqa: E731
    q = Part((-4.1, 27.8, -3.8), (4.1, 37.3, 4.4)).add(RED, whole, lambda p: .0 + .9 * ink(sunk, .8, .16)(p) - .5 * folds(p) + .55 * wetness(p)).add(INK, blots, lambda p: -.15 + .5 * wetness(p))
    q.add(VOID, lambda p: np.maximum(ball(p, MOUTH + (0, 0, .5), (1.25, .7, .8)), -9), -.3)
    q.cell = .125
    return q


def eye():
    r = .56
    q = Part((-.75,) * 3, (.75,) * 3).add(WHITE, lambda p: ball(p, (0, 0, 0), r), .0)
    q.add(OLIVE, lambda p: np.max([np.hypot(p[:, 0], p[:, 1]) - r * .74, ball(p, (0, 0, 0), r) - .03, p[:, 2]], 0), .1).add(VOID, lambda p: np.max([np.abs(p[:, 0]) - r * .52, np.abs(p[:, 1]) - r * .15, ball(p, (0, 0, 0), r) - .05, p[:, 2]], 0), -.5)
    q.cell = .06
    return q


def arm_of_beard(L, r0, r1, last):
    """A length of one: fat, tapering, folds across it in front, and two rows of suckers behind."""
    form = lambda p: np.minimum(rod(p, (0, 0, 0), (0, -L, 0), r0, r1), ball(p, (0, 0, 0), r0)) if not last else curve(p, [(0, 0, 0), (0, -L * .6, 0), (0, -L, -.18)], [r0, r0 * .72, r1])  # noqa: E731
    suck = lambda p: np.min([np.maximum(ball(p, (s * r0 * .42, -L * k, r0 * (.84 - .4 * k * last)), (r0 * .36, r0 * .36, r0 * .34)), 0 * p[:, 0] - 9) for s in (-1, 1) for k in (.15, .4, .65, .88)], 0)  # noqa: E731
    q = Part((-1.3, -L - .9, -1.3), (1.3, 1.2, 1.4)).add(RED, form, lambda p: .04 - .30 * groove(p[:, 1], .50, .11) * (p[:, 2] < .1) + .05 * noise(p, 3) + .5 * step(.07, .03, np.abs(p[:, 0] + r0 * .38)) * (p[:, 2] < 0) * (np.sin(p[:, 1] * 2.4 + L * 5) > .1)).add(CREAM, suck, lambda p: -.05 - .4 * step(.16, .08, np.hypot(np.abs(p[:, 0]) - r0 * .42, (p[:, 1] / L * 4 + .6) % 1 - .5)))
    q.cell = .125
    return q


def plates(p):
    """Where he is cream: across his breast, cut straight like armour, and his shoulder."""
    q = sym(p)
    x, y = q[:, 0], q[:, 1]
    breast = np.max([1.35 - x - .35 * (y - 24.5), 23.3 + .22 * x - y, y - 26.5 + .18 * x, p[:, 2] + .3], 0)
    return np.minimum(breast, ball(q, (4.6, 25.0, .2), (1.6, 2.0, 2.6)))


def stitched(p):
    q = sym(p)
    at = np.abs((q[:, 1] * 1.0 - .22 * q[:, 0]) % 1.05 - .5)
    return -.55 * step(.09, .03, at) * (np.sin(q[:, 0] * 9 + q[:, 2] * 7) > -.2) * (q[:, 0] > 2.0)


def torso():
    def form(p):
        q = sym(p)
        # His shoulders go straight up to his head.
        return over(D.chest(p, .78), curve(q, [(1.5, 31.4, 1.3), (2.9, 29.6, 1.0), (4.7, 27.5, .6)], [1.7, 2.05, 1.85]), ball(q, (4.9, 26.9, .5), (2.2, 2.0, 2.3)), curve(q, [(.5, 30.5, 2.2), (1.2, 27, 2.6), (1.5, 24, 2.5)], [1.0, 1.1, .8]))

    def black(p):
        """A bib of it, from his throat down to his belt."""
        q = sym(p)
        return np.maximum(form(p) - .015, np.maximum(q[:, 0] - 2.0 - .5 * step(24, 21, p[:, 1]) + .15 * np.sin(p[:, 1] * 2), p[:, 2] + .2))
    q = Part((-7, 16.5, -4.4), (7, 33.4, 5)).add(RED, form, lambda p: -.04 + ink(form, 1.0)(p) + .05 * noise(p, 1.1)).add(INK, black, lambda p: .05 + .6 * ink(form, .9)(p))
    q.add(CREAM, lambda p: np.max([form(p) - .03, plates(p), p[:, 2] - 1.4], 0), lambda p: -.06 + stitched(p) + .5 * ink(form, .8)(p))
    return D.toned(q, lambda p: .5 * wetness(p, 5.5), RED)


def fin(L, big):
    """One of those at his back, black in the web with a red bone down it."""
    def web(p):
        k = np.clip(-p[:, 1] / L, 0, 1)
        return np.max([np.abs(p[:, 0]) - .12, p[:, 2] - (.3 + big * np.sin(np.pi * np.clip(k * .8 + .1, 0, 1)) + .22 * np.sin(k * 16)), -.1 - p[:, 2], p[:, 1], -L - p[:, 1]], 0)
    bone = lambda p: curve(p, [(0, .1, 0), (0, -L * .5, -.1), (0, -L, .15)], [.34, .24, .05])  # noqa: E731
    q = Part((-.7, -L - .4, -.7), (.7, .6, big + .9)).add(INK, web, lambda p: .1 + .25 * groove(p[:, 1] + .5 * p[:, 2], .8, .2)).add(RED, bone, -.05)
    q.cell = .15
    return q


def hips():
    def form(p):
        q = sym(p)
        return over(join(ball(p, (0, 18.0, .3), (2.9, 2.0, 2.0)), ball(q, (1.3, 17.2, 1.2), (1.5, 1.7, 1.3)), k=.5), curve(q, [(2.0, 19.8, -1.0), (1.1, 18.4, -1.7), (.3, 16.8, -1.6)], [.5, .6, .4]))
    q = Part((-4, 14.6, -3), (4, 21.2, 3.4)).add(INK, form, lambda p: .0 + .6 * ink(form, .9)(p))
    return q.add(CREAM, lambda p: np.maximum(form(p) - .03, np.maximum(np.abs(p[:, 1] - 18.4) - 1.5, 2.15 - np.abs(p[:, 0]))), lambda p: .5 * ink(form, .8)(p))


def neck():
    q = Part((-2.4, 25.6, -2), (2.4, 31, 3)).add(RED, lambda p: rod(p, (0, 26.4, .7), (0, 30.6, .6), 2.0, 1.9), -.15)
    q.cell = .2
    return q


def patched(make, k, where, tone=None):
    """A limb of his, red, with cream where {where} says (by how far down it is)."""
    def go(*a):
        q = fb.slim(make(*a), k)
        red = q.forms[0][1]
        return q.add(CREAM, lambda p: np.maximum(red(p) - .03, where(p)), lambda p: .0 - .5 * step(.09, .03, np.abs((p[:, 1] * .9 + .12 * np.sin(p[:, 0] * 3)) % 1.05 - .5)) * (np.sin(p[:, 0] * 9 + p[:, 2] * 7) > -.2) + .5 * ink(red, .8)(p))
    return go


def hand():
    """Webbed, his palm pale."""
    q = grown(fb.palm(), 1.62)
    flesh = q.forms[0][1]
    return q.add(CREAM, lambda p: np.maximum(flesh(p) - .02, p[:, 2] + .12), -.02)


AT = dict(D.LEGS) | {'torso': (0, 20.2, .4), 'neck': (0, 27.6, .6), 'head': (0, 29.6, .5), 'jaw': tuple(MOUTH), 'arm_left': (4.75, 26.6, .5), 'forearm_left': (5.8, 20.6, .7), 'hand_left': (6.35, 14.6, 0)}


def sculpt():
    trunk = {'body': hips(), 'torso': torso(), 'neck': neck(), 'head': head()}
    face = [('eye' if m > 0 else 'eye_2', 'head', EYE * (m, 1, 1) + (0, 0, .12), eye()) for m in (1, -1)]
    # (Half down, always: that is what he thinks of you.)
    face += [(n + ('' if m > 0 else '_2'), 'head', EYE * (m, 1, 1) + (0, 0, .12), D.lid(.58, n == 'lid', RED, 20 if n == 'lid' else 28, .06)) for m in (1, -1) for n in ('lid', 'lid_low')]
    limbs = dict(arm=patched(fb.upper, 1.66, lambda p: np.maximum(-2.9 - p[:, 1] + .25 * np.sin(p[:, 0] * 2), -p[:, 0] - .6)), forearm=lambda L: D.toned(fb.slim(fb.fore(L), 1.72), lambda p: .5 * wetness(p, 2.2)), hand=hand, big=1.5,
                 leg=patched(fb.thigh, 1.08, lambda p: np.max([-5.0 - p[:, 1] + .3 * np.sin(p[:, 0] * 2), .55 - p[:, 0] - .10 * p[:, 1], p[:, 1] + 1.2], 0)), shin=lambda: fb.slim(fb.shin(), 1.1, 1.03), foot=lambda: fb.slim(fb.foot(), 1.15))
    # Five, hung round his mouth, in front of three lesser: each in three lengths, its own.
    loose = []
    for i in range(8):
        front = i < 5
        k = (i - 2) / 2 if front else (i - 6) * .55
        a = np.array([1.75 * k, 29.75 + .25 * (1 - k * k), -2.75 + 1.05 * k * k]) if front else np.array([1.6 * k, 29.4, -1.9])
        Ls = np.array([1.75, 1.75, 1.95]) * ((1.06 - .16 * abs(k) + .07 * (i % 2)) if front else .8)
        r, up = .80 - .10 * abs(k) if front else .5, 'jaw'
        for j, L in enumerate(Ls):
            b = a + np.array([(.20, .16, .42)[j] * k + (.10, -.05, .16)[j] * (1 if i % 2 else -1), -1, (-.20, .0, -.22)[j]]) * L
            loose.append(('beard_%d_%d' % (i + 1, j + 1), up, a, arm_of_beard(float(np.linalg.norm(b - a)), r, r * .82 if j < 2 else .09, j == 2), b))
            up, a, r = loose[-1][0], b, r * .82
    hang = []
    for m, s in ((1, 'left'), (-1, 'right')):
        for j, (y, L, big) in enumerate(((24.5, 4.6, 1.5), (21.8, 3.8, 1.2))):
            hang.append(('fin_%s_%d' % (s, j + 1), 'torso', (m * (2.3 - .4 * j), y, 2.5), fin(L, big)))
    return D.sculpt(AT, D.REST, trunk, limbs, hang, face, loose=loose)


if __name__ == '__main__':
    D.main(NAME, sculpt)
