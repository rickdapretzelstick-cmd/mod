#!/usr/bin/env python3
"""Jogo sculpted in small cubes (docs/DISASTERS.md): a short old man with a volcano for a crown and one eye, in a cloak the colour of sulphur.

As the show has him: skin like ice with a shadow on it; the crater burnt brown, ribbed under its rim and run down over his brow; corks for ears;
the one eye as wide as a fist, in folds, a small red ring in all that white; black teeth from ear to ear; a fleece round his neck; a lime cloak with
black spots burnt in it.
Run: python3 -B tools/voxel_jogo.py
     python3 -B tools/voxel_jogo.py --sheet OUT.png [clip times] [yaws] [--face y zoom]
"""
import numpy as np
from scipy.interpolate import PchipInterpolator

import disaster_body as D
import voxel_finger_bearer as fb
from disaster_body import grown
from voxel_finger_bearer import BLOOD, CLOTH, FLESH, GUM, IRIS, NAVY, OLIVE, PINK, SKIN, TOOTH, VOID, WHITE, ink, noise, over, sym
from voxel_rika import Part, ball, curve, groove, join, rod, step

NAME = 'jogo_voxel'
SKINS = '364a60 53708a 7c9bb2 a2bfd0 bdd3df d0e1e9 e2edf1 f4fafb'
ROCK, RIM, CLOAK, WOOL, LAVA = NAVY, FLESH, OLIVE, PINK, IRIS
D.ramps(SKIN=SKINS, BLOOD=SKINS, NAVY='120806 200e0a 33170f 472014 5a2a19 6e3721 86482c a3603d', FLESH='2c140c 4a2415 6a3720 87492b 9c5a37 b06c45 c48560 dba685',
        OLIVE='2e3008 50540f 747a18 969c24 b0b52f c4c63c d6d657 e9e785', PINK='6f6858 948c78 b5ad97 cfc8b2 e0dbc8 ebe7d8 f4f2e7 fdfcf6', CLOTH='060608 0c0c10 131318 1b1b22 25252d 30303a 3f3f4a 54545f',
        TOOTH='050507 0b0c10 14161c 1f232b 2d333d 3e4653 566070 7c8898', GUM='16060a 2b0d12 47171c 652428 823436 9a4745 b25f5a c98077', VOID='040204 070406 0b0609 0f090c 140c10 1a1015 22151b 2c1c24',
        WHITE='8f9fac b0bec8 cbd6dc dfe7ea ecf1f2 f5f8f8 fbfdfd ffffff', IRIS='2a0402 5a0c04 941c06 c8380a f0620f ff9322 ffc64c fff0a8')

# His head is made as large as the Finger Bearer's, with that one's mouth, and then grown.
BIG, CHIN, NECK = 1.75, 28.38, 26.7
fb.HIGH = np.array([28.38, 28.62, 29.02, 29.6, 30.2, 30.9, 31.6, 32.3, 32.8, 33.2, 33.45, 33.56])
fb.WIDE = PchipInterpolator(fb.HIGH, [.34, .74, 1.02, 1.28, 1.42, 1.49, 1.50, 1.42, 1.2, .9, .6, .22])
fb.FORE = PchipInterpolator(fb.HIGH, [.95, 1.18, 1.36, 1.50, 1.56, 1.56, 1.50, 1.38, 1.2, .9, .6, .2])
fb.BACK = PchipInterpolator(fb.HIGH, [.15, .35, .70, 1.10, 1.36, 1.50, 1.52, 1.42, 1.2, .9, .6, .2])
fb.CORNER, fb.GRIN = 1.52, 29.62
EYE = np.array([0, 30.42, -1.42])


def up(y):
    """A height on his face, as it is in the end."""
    return NECK + (y - CHIN) * BIG


def brow(p):
    """How far down over his brow that has run, here: in drops."""
    a = np.arctan2(p[:, 0], -(p[:, 2] + .1))
    front = np.cos(a)
    drop = np.maximum(0, np.sin(a * 11 + 1.1 * np.sin(a * 3))) ** 2 * (.20 + .12 * np.sin(a * 5 + 2)) + .05 * np.sin(a * 23)
    return 31.22 + .10 * front - .18 * (1 - front) * .5 - drop


def crater(p):
    """The mountain: drawn in toward the top, hollow, its rim turned out."""
    y, r, a = p[:, 1], np.hypot(p[:, 0], p[:, 2] + .03), np.arctan2(p[:, 0], -p[:, 2])
    k = np.clip((y - 30.9) / 2.55, 0, 1)
    out = 1.64 - .50 * k ** .8 + .10 * step(.86, .98, k)
    rib = groove(a * 11 / (2 * np.pi), 1, .36) * step(.42, .56, k) * step(.88, .82, k)
    return out + .05 * np.sin(a * 7 + y * 2) * (1 - k) - .17 * rib, r, k, rib, a


def head():
    def whole(p):
        low = np.minimum(fb.parting(fb.round_it(p)) - p[:, 1], -p[:, 2] + .12)
        return np.max([fb.skull(p), low, -fb.hole(p), ball(p, EYE + (0, 0, -.10), .70) * -1, p[:, 1] - brow(p) - .06], 0)

    def lining(p):
        return np.max([fb.skull(p) + .22, -fb.hole(p) - .16, 28.9 - p[:, 1], p[:, 2] - .3, p[:, 1] - 30.0], 0)

    def lines(p):
        """Folds under and over his eye, the two beside his mouth, and the cracks down his cheeks."""
        u, y, front = fb.round_it(p), p[:, 1], p[:, 2] < -.1
        at = np.hypot(p[:, 0], (y - EYE[1]) * 1.12)
        rings = sum(w * step(.045, .015, np.abs(at - r)) * (np.abs(np.arctan2(y - EYE[1], np.abs(p[:, 0]))) > lo) for r, w, lo in ((.93, .8, .25), (1.06, .5, .7)))
        edge = step(.09, .04, np.abs(fb.mouth(p) - .03)) * (u < fb.CORNER + .05)
        fold = step(.05, .025, fb.seg(u, y, [(fb.CORNER + .02, 29.95), (fb.CORNER + .16, 29.5), (fb.CORNER - .05, 29.05), (1.05, 28.75)]))
        nick = sum(step(.035, .015, fb.seg(u, y, s)) for s in ([(1.35, 30.9), (1.5, 30.6)], [(1.62, 30.45), (1.45, 30.25)], [(.95, 28.95), (.82, 28.72)]))
        return front * np.clip(rings + edge + .8 * fold + .6 * nick, 0, 1)

    def stone(p):
        out, r, k, rib, a = crater(p)
        return np.max([r - out, brow(p) - p[:, 1], p[:, 1] - 33.45 - .05 * np.sin(a * 9), np.where(p[:, 1] > 32.3, (out - .40) - r, -9)], 0)

    def rim(p):
        out, r, k, rib, a = crater(p)
        # (Lighter above, where the ribs are and the edge.)
        top = 32.95 + .06 * np.sin(a * 5) - p[:, 1]
        bars = np.max([31.95 + .18 * np.sin(a * 7 + 1) - p[:, 1], .55 * (rib - .25) + .08 * np.sin(a * 17 + p[:, 1] * 3)], 0)
        return np.maximum(stone(p) - .012, np.minimum(top, bars))

    def fire(p):
        out, r, k, rib, a = crater(p)
        return np.maximum(r - out + .36, np.abs(p[:, 1] - 32.4) - .22)

    def cork(p):
        q = sym(p)
        return np.maximum(np.hypot(q[:, 1] - 30.72, q[:, 2] - .02) - .30 - .02 * np.sin(np.arctan2(q[:, 1] - 30.72, q[:, 2]) * 5), np.abs(q[:, 0] - 1.62) - .34)
    q = Part((-2.3, 28.2, -2.3), (2.3, 34.1, 2.1)).add(VOID, lining, -.2).add(SKIN, whole, lambda p: .02 - .66 * lines(p))
    q.add(ROCK, stone, lambda p: -.12 + .10 * noise(p, 3.1) - .34 * crater(p)[3]).add(RIM, rim, lambda p: -.08 + .08 * noise(p, 2.7)).add(LAVA, fire, lambda p: .12 + .35 * noise(p, 4.2))
    q.add(RIM, cork, lambda p: -.03 - .32 * step(.24, .28, np.hypot(p[:, 1] - 30.72, p[:, 2] - .02)) * (np.abs(p[:, 0]) > 1.9) - .2 * step(.25, .7, noise(p, 6)))
    q.cell = fb.HEADS
    return grown(q, BIG, (0, CHIN, -.1), (0, NECK, -.35))


def eyeball():
    """All that white, a few veins coming in from the edge, and the one small ring."""
    r = 1.30
    at = lambda p: np.hypot(p[:, 0], p[:, 1])  # noqa: E731

    def vein(p):
        a = np.arctan2(p[:, 1], p[:, 0])
        return groove(a + .25 * np.sin(at(p) * 7), np.pi / 5, .12) * step(.66, .95, at(p) / r)
    front = lambda k: (lambda p: np.max([at(p) - r * k, ball(p, (0, 0, 0), r) - .035, p[:, 2]], 0))  # noqa: E731
    q = Part((-1.5,) * 3, (1.5,) * 3).add(WHITE, lambda p: ball(p, (0, 0, 0), r), lambda p: .16 - .22 * vein(p)).add(GUM, front(.31), -.12).add(GUM, front(.22), .12).add(VOID, front(.115), -.5)
    q.cell = .085
    return q


def lid(upper):
    """A fold of skin that goes round that eye with it: out of the way at rest, and over it when he shuts it."""
    m = 1 if upper else -1

    def shell(p):
        r = np.linalg.norm(p, axis=1)
        a = np.degrees(np.arctan2(p[:, 1] * m, -p[:, 2]))
        return np.max([np.abs(r - 1.43) - .11, (44 if upper else 40) - a + 9 * np.abs(p[:, 0]), a - 105, np.abs(p[:, 0]) - 1.38], 0)
    q = Part((-1.7,) * 3, (1.7,) * 3).add(SKIN, shell, lambda p: .04 - .62 * step(9, 4, np.degrees(np.arctan2(p[:, 1] * m, -p[:, 2])) - (44 if upper else 40)) - .2 * step(.09, .03, np.abs(np.degrees(np.arctan2(p[:, 1] * m, -p[:, 2])) - 66) / 30))
    q.cell = .12
    return q


def spots(p, f=.40, much=.42):
    """Burnt in it: black, no two alike, above 0 where there is one."""
    c = np.floor(p * f)
    best = np.full(len(p), -9.0)
    for ox in (-1, 0, 1):
        for oy in (-1, 0, 1):
            g = c + (ox, oy, 0)
            h = np.abs(np.sin(g @ np.array([12.99, 78.23, 37.72])) * 43758.5) % 1
            h2, h3 = (h * 57.3) % 1, (h * 131.7) % 1
            at = (g + np.stack([.2 + .6 * h, .2 + .6 * h2, 0 * h + .5], 1)) / f
            d = np.hypot((p[:, 0] - at[:, 0]) * (.8 + .5 * h3), p[:, 1] - at[:, 1])
            best = np.maximum(best, np.where(h3 > .25, (.12 + much * h2 ** 1.6) / f ** .5 - d - .05 * np.sin(np.arctan2(p[:, 1] - at[:, 1], p[:, 0] - at[:, 0]) * 3 + 9 * h), -9))
    return best


def around(p):
    """The cloth laid flat: how far round him, and how far down."""
    return np.stack([np.arctan2(p[:, 0], -p[:, 2]) * 3.4, p[:, 1], 0 * p[:, 0]], 1)


def torso():
    HI = np.array([18.0, 19.6, 21.5, 23.3, 24.6, 25.5, 26.3, 26.9])
    W = PchipInterpolator(HI, [3.25, 3.1, 3.3, 3.55, 3.5, 2.95, 2.0, 1.3])
    Z = PchipInterpolator(HI, [2.7, 2.45, 2.45, 2.5, 2.35, 2.05, 1.6, 1.2])

    def form(p):
        y = np.clip(p[:, 1], HI[0], HI[-1])
        a = np.arctan2(p[:, 0], -p[:, 2])
        r = np.sqrt((p[:, 0] / W(y)) ** 2 + ((p[:, 2] - .25) / Z(y)) ** 2)
        fold = .10 * np.sin(a * 6 + .25 * y + 1.2 * np.sin(a * 2)) * step(25.5, 21, y)
        return np.maximum((r - 1) * np.minimum(W(y), Z(y)) + fold, np.where(y == p[:, 1], -9, np.abs(p[:, 1] - y)))

    def cloak(p):
        return np.maximum(form(p), 18.05 - p[:, 1])

    def spot(p):
        return np.maximum(cloak(p) - .02, -spots(around(p)) * .6)

    def seam(p):
        return np.max([cloak(p) - .05, np.abs(p[:, 0] - .12 * np.sin(p[:, 1])) - .09, p[:, 2], p[:, 1] - 25.2], 0)
    q = Part((-5, 17.5, -3.6), (5, 27.6, 3.9)).add(CLOAK, cloak, lambda p: .02 - .30 * step(.35, .9, np.sin(np.arctan2(p[:, 0], -p[:, 2]) * 6 + .25 * p[:, 1] + 1.2 * np.sin(np.arctan2(p[:, 0], -p[:, 2]) * 2))) * step(25.5, 22, p[:, 1]))
    q.add(CLOTH, spot, -.45).add(CLOTH, seam, -.3)
    return q


def fleece():
    """Round his neck and up behind his head: curled, heavy, and its two ends lying on his chest."""
    def form(p):
        q = sym(p)
        a = np.arctan2(q[:, 0], -(q[:, 2] - .1))
        k = a / np.pi            # 0 before him, 1 behind
        mid = np.stack([np.sin(a) * (2.35 + .25 * np.sin(k * np.pi)), 25.55 + 1.9 * k ** 1.3, .1 - np.cos(a) * (1.9 + .25 * k)], 1)
        d = np.linalg.norm((q - mid) * (1, .82, 1), axis=1) - (1.05 + .38 * k)
        d = join(d, curve(q, [(1.0, 25.3, -2.0), (1.5, 23.8, -2.75), (1.25, 22.6, -2.9)], [.95, .8, .45]), k=.4)
        curl = np.sin(q[:, 0] * 3.1 + 2 * np.sin(q[:, 1] * 2.1)) * np.sin(q[:, 1] * 3.3 + q[:, 2] * 1.3) * np.sin(q[:, 2] * 3.0 + 1)
        return d - .16 * curl

    def line(p):
        q = sym(p)
        return groove(q[:, 1] * 1.1 + .6 * np.sin(q[:, 0] * 1.9 + q[:, 2] * 2.3), .95, .16)
    q = Part((-4.6, 21.6, -4.6), (4.6, 30, 4.2)).add(WOOL, form, lambda p: .05 - .36 * line(p) + .05 * noise(p, 2))
    q.cell = .20
    return q


def neck():
    """Short, with a row of stitches down it."""
    def flesh(p):
        return np.maximum(rod(p, (0, 25.0, .3), (0, 28.2, .1), 1.15, 1.2), p[:, 1] - 28)
    q = Part((-1.8, 24.6, -1.6), (1.8, 28.4, 2)).add(SKIN, flesh, lambda p: -.1 - .7 * (np.abs(p[:, 0]) < .30) * step(.12, .05, np.abs((p[:, 1] * 2.1) % 1 - .5)) * (p[:, 2] < 0))
    q.cell = .14
    return q


def hips():
    def form(p):
        return join(ball(p, (0, 17.9, .3), (2.5, 2.2, 1.9)), rod(p, (0, 17, .3), (0, 20, .3), 2.0), k=.6)
    return Part((-3.4, 14.8, -2.6), (3.4, 21, 3)).add(CLOTH, form, lambda p: -.1 + .05 * noise(p, 1.5))


def skirt(front, last):
    """What hangs of his cloak from his hips, before him and behind: half of a bell, with the folds of it, hung at its top."""
    m = -1 if front else 1
    L = 5.0
    top = 0.0 if not last else L

    def form(p):
        y = p[:, 1] - top
        down = np.clip(-y, -.6, 11)
        a = np.arctan2(p[:, 0], m * (p[:, 2]) + 1.6)
        fold = .17 * np.sin(a * 9 + .22 * down + (1 if front else 3)) * step(.5, 4, down)
        W, Z = 3.25 + .17 * down, 2.35 + .13 * down
        zz = (p[:, 2] * m + 2.35) / Z if False else (p[:, 2] * m + 2.45) / Z
        r = np.sqrt((p[:, 0] / W) ** 2 + np.maximum(zz, 0) ** 2)
        d = np.abs((r - 1) * np.minimum(W, Z) + fold + .1) - .15
        hem = .30 * np.sin(a * 4 + 1) + .22 * np.sin(a * 11)
        return np.max([d, -zz - .10, y - .3 if not last else p[:, 1] - .08, (-L - .05) - p[:, 1] if not last else (-L + .2 + hem) - p[:, 1]], 0)

    def spot(p):
        q = np.stack([np.arctan2(p[:, 0], m * p[:, 2] + 2.45) * 3.6 + 20 * front, p[:, 1] - top + 18, 0 * p[:, 0]], 1)
        return np.maximum(form(p) - .02, -spots(q) * .6)
    tone = lambda p: .02 - .30 * step(.35, .9, np.sin(np.arctan2(p[:, 0], m * p[:, 2] + 1.6) * 9 + .22 * np.clip(-(p[:, 1] - top), 0, 11) + (1 if front else 3)))  # noqa: E731
    return Part((-5.6, -L - .9, -2.9 if front else -3), (5.6, .6, 2.9 if front else 3)).add(CLOAK, form, tone).add(CLOTH, spot, -.45)


def sleeve(L, last):
    """Wide, and wider toward his hand; his arm in it."""
    end = .80 if last else 1.03

    def form(p):
        y, a = p[:, 1], np.arctan2(p[:, 0], p[:, 2])
        k = np.clip(-y / L, 0, 1.1)
        r0 = (1.18 + .58 * k ** 1.5) if last else (1.34 - .10 * k)
        d = np.hypot(p[:, 0], p[:, 2]) - r0 - .09 * np.sin(a * 5 + y * .5) * (.3 + k)
        if last:
            d = np.maximum(d, np.where(k > .35, -(np.hypot(p[:, 0], p[:, 2]) - r0 + .30), -9))
            return np.max([np.minimum(np.maximum(d, -y - L * end), ball(p, (0, 0, 0), 1.16)), -y - L * end], 0)
        return np.minimum(np.maximum(d, np.maximum(-y - L * end, y - .1)), ball(p, (.0, -.05, 0), (1.42, 1.5, 1.42)))

    def spot(p):
        q = np.stack([np.arctan2(p[:, 0], -p[:, 2]) * 1.5 + 40 + 9 * last, p[:, 1] + 50, 0 * p[:, 0]], 1)
        return np.maximum(form(p) - .02, -spots(q, .5, .36) * .6)
    q = Part((-2.5, -L - 1.3, -2.5), (2.5, 2, 2.5))
    if last:
        q.add(SKIN, lambda p: curve(p, [(0, 0, 0), (.1, -L * .5, .05), (0, -L, 0)], [.62, .58, .44]), lambda p: -.08 + .05 * noise(p, 1.3))
    return q.add(CLOAK, form, lambda p: .0 - .28 * step(.4, .9, np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1] * .5)) - (.35 if last else 0) * (np.hypot(p[:, 0], p[:, 2]) < 1.1) * (p[:, 1] < -L * .4)).add(CLOTH, spot, -.45)


def trousers(part):
    part.forms = [(CLOTH, f, lambda p: -.06 + .05 * noise(p, 1.2)) for _, f, _ in part.forms]
    return part


def foot():
    """Bare on a wooden sole, a strap over it."""
    q = fb.foot()
    sole = lambda p: np.maximum(np.abs(p[:, 1] + 1.08) - .14, np.hypot((p[:, 0] - .16) / .98, (p[:, 2] + 1.15) / 2.55) - 1)  # noqa: E731
    strap = lambda p: np.maximum(q.forms[0][1](p) - .10, np.abs(p[:, 2] + 1.5 + .5 * np.abs(p[:, 0] - .1)) - .16)  # noqa: E731
    q.forms = q.forms + [(RIM, sole, -.12), (CLOTH, strap, -.2)]
    return q


AT = dict(D.LEGS) | {'torso': (0, 20.2, .4), 'neck': (0, 25.6, .3), 'head': (0, 27.1, .1), 'jaw': (0, 29.6, -.1), 'arm_left': (3.05, 24.6, .3), 'forearm_left': (3.95, 19.6, .5), 'hand_left': (4.4, 15.0, -.1)}


def sculpt():
    big = lambda q: grown(q, BIG, (0, CHIN, -.1), (0, NECK, -.35))  # noqa: E731
    at = np.array([0, up(EYE[1]), (EYE[2] + .1) * BIG - .35 + .52])
    trunk = {'body': hips(), 'torso': torso(), 'neck': neck(), 'head': head(), 'jaw': big(fb.jaw()), 'teeth': big(fb.teeth(True)), 'teeth_low': big(fb.teeth(False))}
    hang = [('fleece', 'torso', (0, 25.6, .3), fb._moved(fleece(), np.array([0, -25.6, -.3])))]
    for front, n, z in ((True, 'cloth', -2.15), (False, 'cloth_back', 2.75)):
        hang += [(n, 'body', (0, 18.6, z), skirt(front, False)), (n + '_tip', n, (0, 13.6, z), skirt(front, True))]
    face = [('eye', 'head', at, eyeball()), ('lid', 'head', at, lid(True)), ('lid_low', 'head', at, lid(False))]
    limbs = dict(arm=lambda L: sleeve(L, False), forearm=lambda L: sleeve(L, True), hand=lambda: grown(fb.palm(), 1.0), big=.84, leg=lambda: trousers(fb.slim(fb.thigh(), .80, 1.08)),
                 shin=lambda: trousers(fb.slim(fb.shin(), .80, 1.03)), foot=foot)
    return D.sculpt(AT, D.REST, trunk, limbs, hang, face)


if __name__ == '__main__':
    D.main(NAME, sculpt)
