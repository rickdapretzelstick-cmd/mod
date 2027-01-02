#!/usr/bin/env python3
"""Jogo sculpted in small cubes (docs/DISASTERS.md): an old man with a volcano for a crown and one eye.

As the show has him: a face like a wedge, broad above and next to nothing at the chin, blue in the shadow and white in the light; the crater squat, its rim
turned out, tan ribs running down from it over black hollows, and all of that run down over his brow in drips; corks for ears; the one eye in its folds right
under that; a mouth that goes up at its corners to the eye and down to a point, black teeth in it; a white roll of fleece from ear to ear, laced under his
chin; a cape the colour of sulphur with holes burnt black in it, over a black robe; bare arms and large old hands; wide trousers with flames up them; boots.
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
SKINS = '24465a 3d6a84 6596b2 92bdd3 b4d6e6 cfe6f0 e6f3f8 f8fdff'
ROCK, RIM, CLOAK, WOOL, LAVA = NAVY, FLESH, OLIVE, PINK, IRIS
D.ramps(SKIN=SKINS, BLOOD=SKINS, NAVY='0c0504 180a07 28110b 3a1a10 4c2416 5e2f1d 723c27 8a4e35', FLESH='2e180e 4d2a18 70401f 93582e b0713f c98a54 dca36d eec193',
        OLIVE='3a3d08 5e6410 858e1a a8b325 c3cf33 d5df49 e3ea6c f2f5a0', PINK='6d7480 949ba6 bcc2c8 d8dcde e9ebea f3f4f1 fafaf7 ffffff', CLOTH='060608 0c0c10 131318 1b1b22 25252d 30303a 3f3f4a 54545f',
        TOOTH='060608 0d0d12 17181e 22242c 2f323c 3f4450 566070 7c8898', GUM='2a0a10 4a141c 7a2630 a83c44 cc5a5c e07a76 ee9c94 f8c4ba', VOID='040204 070406 0b0609 0f090c 140c10 1a1015 22151b 2c1c24',
        WHITE='7f95a6 a6b9c6 c8d6de dfe9ee eef4f6 f7fafb fdfeff ffffff', IRIS='2a0402 5a0c04 941c06 c8380a f0620f ff9322 ffc64c fff0a8')

# His head is made as large as the Finger Bearer's, and then grown.
BIG, CHIN, NECK = 2.0, 28.38, 26.3
fb.HIGH = np.array([28.38, 28.55, 28.9, 29.4, 30.0, 30.6, 31.2, 31.8, 32.4, 32.9, 33.3, 33.56])
fb.WIDE = PchipInterpolator(fb.HIGH, [.26, .46, .74, 1.05, 1.34, 1.50, 1.54, 1.46, 1.2, .9, .6, .22])
fb.FORE = PchipInterpolator(fb.HIGH, [1.06, 1.24, 1.36, 1.46, 1.54, 1.56, 1.52, 1.40, 1.2, .9, .6, .2])
fb.BACK = PchipInterpolator(fb.HIGH, [.10, .30, .66, 1.08, 1.38, 1.54, 1.56, 1.46, 1.2, .9, .6, .2])
fb.CORNER, fb.GRIN = 1.36, 30.20
EYE = np.array([0, 30.72, -1.38])
SKULL = fb.skull


def parting(u):
    """Where his teeth meet: low before, and up with the corners."""
    return 29.44 + (fb.GRIN - 29.44) * np.minimum(1, np.abs(u) / fb.CORNER) ** 1.9


def mouth(p):
    """Its edge: it hangs under his eye, goes up at both ends, and below it runs nearly to the point of his chin."""
    u, y = fb.round_it(p), p[:, 1]
    e = np.minimum(1, u / fb.CORNER)
    upper = 29.84 + .40 * e ** 2.4
    lower = 28.98 + (fb.GRIN - 28.98) * e ** 1.45
    return np.max([(y - upper) * .9, (lower - y) * .72, (u - fb.CORNER) * .5], 0)


fb.parting, fb.mouth = parting, mouth


def dice(i, s=0):
    return np.abs(np.sin(i * 12.9898 + s * 78.233) * 43758.5453) % 1


def brow(p):
    """How far down over his brow that has run, here: drip by drip, and no two alike."""
    a = np.arctan2(p[:, 0], -(p[:, 2] + .1)) / (2 * np.pi)
    out = np.full(len(p), 99.0)
    for n, much, s in ((29, .34, 1), (47, .20, 2)):
        i = np.floor(a * n)
        for o in (-1, 0, 1):
            c = (i + o + .5 + .3 * (dice(i + o, s + 5) - .5)) / n
            wide = (.30 + .24 * dice(i + o, s + 3)) / n
            out = np.minimum(out, 31.52 - much * dice((i + o) % n, s) - .07 * np.sqrt(np.clip(1 - ((a - c) / wide) ** 2, 0, 1)) + 4 * (np.abs(a - c) > wide))
    return np.minimum(out, 31.52) - .10 * step(.25, .35, np.abs(a))


RIBS = 9
OUT = PchipInterpolator([31.0, 31.5, 32.0, 32.5, 32.95, 33.2, 33.42, 33.62], [1.56, 1.52, 1.35, 1.15, 1.04, 1.03, 1.12, 1.20])


def crater(p):
    """The mountain: how far out it goes here, how far this is from its middle, and how deep in a rib (above 0) or between two."""
    y, r, a = p[:, 1], np.hypot(p[:, 0], p[:, 2] + .03), np.arctan2(p[:, 0], -p[:, 2]) / (2 * np.pi)
    i = np.floor(a * RIBS)
    f = a * RIBS - i - .5
    ends = 31.98 + .42 * dice(i % RIBS, 4)                                # (each runs down as far as it likes, and ends in a drop)
    wide = .19 + .06 * dice(i % RIBS, 7) + .05 * step(ends + .34, ends + .1, y) + .32 * step(32.95, 33.22, y)
    wide = wide * np.sqrt(np.clip((y - ends) / .2, 0, 1))
    rib = np.minimum(wide - np.abs(f), (y - ends) * .9)
    return OUT(np.clip(y, 31.0, 33.62)), r, rib, y, a


def head():
    def flesh(p):
        d = fb.skull(p)
        q = sym(p)
        # Cheekbones, a pouch under that eye, and the folds his mouth pushes up.
        d = join(d, ball(p, EYE + (0, -.06, .18), (.98, .74, .66)), k=.22)
        d = join(d, curve(q, [(1.34, 30.42, -.72), (1.20, 29.9, -.98), (.86, 29.25, -1.14)], [.12, .16, .09]), k=.16)
        return d

    def whole(p):
        low = np.minimum(fb.parting(fb.round_it(p)) - p[:, 1], -p[:, 2] + .12)
        return np.max([flesh(p), low, -fb.hole(p), -ball(p, EYE + (0, 0, -.16), .69), p[:, 1] - 31.7], 0)

    def drips(p):
        return np.max([flesh(p) - .07, brow(p) - p[:, 1], p[:, 1] - 31.75], 0)

    def lining(p):
        return np.max([fb.skull(p) + .2, -fb.hole(p) - .16, 28.8 - p[:, 1], p[:, 2] - .3, p[:, 1] - 30.2], 0)

    def lines(p):
        """Two folds over his eye, three under it, the ones beside his mouth, and the strokes on his temples and cheeks that are just age."""
        x, y, front = np.abs(p[:, 0]), p[:, 1], p[:, 2] < -.1
        u = fb.round_it(p)
        a = np.arctan2(y - EYE[1], x)
        at = np.hypot(x * .88, (y - EYE[1]) * 1.16)
        rings = sum(w * step(.040, .012, np.abs(at - r)) * (a > lo) * (a < hi) for r, w, lo, hi in ((.80, .9, -2, 2), (.97, .7, .2, 1.1), (.97, .6, -1.5, -.5)))
        edge = step(.085, .03, np.abs(fb.mouth(p) - .025)) * (u < fb.CORNER + .06)
        runs = [([(fb.CORNER + .05, 30.34), (fb.CORNER + .20, 30.05), (fb.CORNER + .10, 29.6), (1.02, 29.05)], .8), ([(fb.CORNER - .06, 30.42), (fb.CORNER + .1, 30.48)], .7),
                ([(.30, 28.86), (0, 28.80)], .6), ([(.52, 28.72), (.34, 28.6)], .5)]
        runs += [([(1.72 + .13 * i, 31.15 - .1 * i), (1.60 + .13 * i, 30.72 - .16 * i)], .55) for i in range(4)] + [([(2.5 + .2 * i, 30.3), (2.42 + .2 * i, 29.9 - .1 * (i % 2))], .45) for i in range(4)]
        runs += [([(1.58 + .12 * i, 29.72 - .12 * i), (1.40 + .12 * i, 29.38 - .1 * i)], .5) for i in range(3)]
        fold = sum(w * step(.038, .014, fb.seg(u, y, s)) for s, w in runs)
        return front * np.clip(rings, 0, 1) + np.clip(edge * front + fold, 0, 1)

    def stone(p):
        out, r, rib, y, a = crater(p)
        body = r - out + .10 * step(.02, -.05, rib) * step(32.0, 32.25, y)
        return np.max([body, brow(p) - y, y - 33.62 + .05 * np.sin(a * 2 * np.pi * 5) * 1.0, np.where(y > 32.2, (out - .36) - r, -9)], 0)

    def ribs(p):
        out, r, rib, y, a = crater(p)
        return np.max([r - out - .05 * step(0, .12, rib), -rib, (out - .36) - r, y - 33.62 + .05 * np.sin(a * 2 * np.pi * 5)], 0)

    def rib_tone(p):
        out, r, rib, y, a = crater(p)
        return .05 - .32 * step(.06, .01, rib) * (y < 33.1) - .28 * step(.03, .0, np.abs(y - 33.12)) + .06 * noise(p, 3.1) + .1 * step(33.5, 33.6, y)

    def fire(p):
        out, r, rib, y, a = crater(p)
        return np.maximum(r - out + .33, np.abs(y - 32.5) - .24)

    def cork(p):
        q = sym(p)
        return np.maximum(np.hypot(q[:, 1] - 30.86, q[:, 2] - .05) - .36 + .04 * step(1.9, 2.1, q[:, 0]), np.abs(q[:, 0] - 1.72) - .42)

    def cork_tone(p):
        q = sym(p)
        return -.05 - .34 * (np.sin(p[:, 1] * 23 + 3 * np.sin(p[:, 2] * 9)) * np.sin(q[:, 0] * 19 + p[:, 2] * 15) > .55) - .3 * step(.26, .31, np.hypot(q[:, 1] - 30.86, q[:, 2] - .05)) * (q[:, 0] > 2.06) - .2 * (q[:, 2] > .15)

    def shade(p):
        # (In the shadow of his own brow, and under his cheek, he is blue.)
        return -.22 * step(.36, .05, brow(p) - p[:, 1]) - .12 * step(.7, 1.5, p[:, 2])
    q = Part((-2.5, 28.2, -2.5), (2.5, 34.1, 2.3)).add(VOID, lining, -.2).add(SKIN, whole, lambda p: .06 - .62 * np.clip(lines(p), 0, 1) + shade(p))
    q.add(ROCK, stone, lambda p: -.02 + .16 * noise(p, 3.4) - .55 * step(.0, -.06, crater(p)[2]) * step(32.02, 32.3, p[:, 1]) * step(33.15, 33.05, p[:, 1]))
    q.add(ROCK, drips, lambda p: .06 + .16 * noise(p, 3.4) - .3 * step(.07, .0, p[:, 1] - brow(p)))
    q.add(RIM, ribs, rib_tone).add(LAVA, fire, lambda p: .12 + .35 * noise(p, 4.2)).add(RIM, cork, cork_tone)
    q.cell = .068
    return grown(q, BIG, (0, CHIN, -.1), (0, NECK, -.35))


def eyeball():
    """All that white, a few veins coming in from the edge, and the one small red ring with the dot in it."""
    r = 1.46
    at = lambda p: np.hypot(p[:, 0], p[:, 1])  # noqa: E731

    def vein(p):
        a = np.arctan2(p[:, 1], p[:, 0])
        return groove(a + .25 * np.sin(at(p) * 7), np.pi / 5, .09) * step(.72, .95, at(p) / r)
    front = lambda k: (lambda p: np.max([at(p) - r * k, ball(p, (0, 0, 0), r) - .035, p[:, 2]], 0))  # noqa: E731
    q = Part((-1.6,) * 3, (1.6,) * 3).add(WHITE, lambda p: ball(p, (0, 0, 0), r), lambda p: .16 - .3 * vein(p) - .22 * step(.35, 1.0, p[:, 1]))
    q.add(GUM, front(.265), -.28).add(GUM, front(.20), .0).add(VOID, front(.095), -.5).add(WHITE, lambda p: np.max([np.hypot(p[:, 0] - .17, p[:, 1] - .19) - .085, ball(p, (0, 0, 0), r) - .06, p[:, 2]], 0), .4)
    q.cell = .075
    return q


def lid(upper):
    """A fold of skin that goes round that eye with it: at rest it makes the corners of it, and it comes over when he shuts it."""
    m = 1 if upper else -1

    def edge(p):
        return (37 if upper else 31) * np.sqrt(np.clip(1 - (np.abs(p[:, 0]) / 1.36) ** 2, 0, 1)) - 2

    def angle(p):
        return np.degrees(np.arctan2(p[:, 1] * m, -p[:, 2]))

    def shell(p):
        r = np.linalg.norm(p, axis=1)
        return np.max([np.abs(r - 1.58) - .10, (edge(p) - angle(p)) / 40, (angle(p) - 100) / 40, np.abs(p[:, 0]) - 1.46], 0)
    q = Part((-1.8,) * 3, (1.8,) * 3).add(SKIN, shell, lambda p: .06 - .75 * step(7, 2.5, angle(p) - edge(p)) - .3 * step(5, 2, np.abs(angle(p) - edge(p) - 17)))
    q.cell = .105
    return q


# ---- What he has on. The cape is one bell about him, and is cut up into what hangs by itself. ----

HI = np.array([14.0, 16.0, 18.0, 20.0, 22.0, 23.6, 24.8, 25.6, 26.4])
WIDE = PchipInterpolator(HI, [5.9, 5.65, 5.4, 5.15, 4.95, 4.75, 4.3, 3.4, 2.1])
DEEP = PchipInterpolator(HI, [4.5, 4.3, 4.1, 3.9, 3.7, 3.5, 3.1, 2.5, 1.7])


def about(p):
    return np.arctan2(p[:, 0], -(p[:, 2] - .2))


def fold(p, a):
    return step(25.4, 20, p[:, 1]) * (.17 * np.sin(a * 9 + 1.3 * np.sin(a * 2.3)) + .07 * np.sin(a * 21 + 2))


def bell(p):
    """How far outside it a place is."""
    y, a = np.clip(p[:, 1], HI[0], HI[-1]), about(p)
    W, Z = WIDE(y), DEEP(y)
    return (np.sqrt((p[:, 0] / W) ** 2 + ((p[:, 2] - .2) / Z) ** 2) - 1) * np.minimum(W, Z) + fold(p, a)


def spots(u, v, seed=0.0, cell=2.9):
    """Burnt in it: black, rounded, great ones and crumbs; above 0 where there is one."""
    best = np.full(len(u), -9.0)
    for size, k in ((cell, 1.0), (cell * .7, .34)):
        c = np.stack([np.floor(u / size), np.floor(v / size)], 1)
        for ox in (-1, 0, 1):
            for oy in (-1, 0, 1):
                g = c + (ox, oy)
                h = [np.abs(np.sin(g @ np.array([12.99 + 3 * s, 78.23 - 5 * s]) + seed + s) * 43758.5) % 1 for s in range(4)]
                x, y = u - (g[:, 0] + .22 + .56 * h[0]) * size, v - (g[:, 1] + .22 + .56 * h[1]) * size
                t = np.arctan2(y, x)
                R = k * (.42 + .62 * h[2] ** 1.5) * (1 + .16 * np.sin(2 * t + 9 * h[0]) + .10 * np.sin(3 * t + 9 * h[1]))
                best = np.maximum(best, np.where(h[3] > (.34 if k == 1 else .62), R - np.hypot(x, y * .86), -9))
    return best


def cape_tone(p):
    a = about(p)
    return .03 - .36 * step(.35, .95, np.sin(a * 9 + 1.3 * np.sin(a * 2.3))) * step(25, 21.5, p[:, 1]) - .2 * step(1.2, 2.4, np.abs(a) * step(26, 24, p[:, 1]))


def caped(part, form, seam=True):
    part.add(CLOAK, form, cape_tone).add(CLOTH, lambda p: np.maximum(form(p) - .02, -spots(about(p) * 4.6, p[:, 1]) * .6), -.5)
    return part


def torso():
    def robe(p):
        y = np.clip(p[:, 1], 17.5, 26)
        W, Z = 2.9 + .07 * (y - 18), 2.15 + .04 * (y - 18)
        a = np.arctan2(p[:, 0], -p[:, 2])
        return np.maximum((np.sqrt((p[:, 0] / W) ** 2 + ((p[:, 2] - .25) / Z) ** 2) - 1) * Z + .07 * np.sin(a * 7 + y * .3), np.abs(p[:, 1] - 21.6) - 4.3)

    def lapel(p):
        x = np.abs(p[:, 0]) - .15 * np.maximum(0, p[:, 1] - 17.5)
        return np.max([robe(p) - .06, np.abs(x) - .12, p[:, 2]], 0)

    def yoke(p):
        gap = np.maximum(.20 + .075 * (25.2 - p[:, 1]), (p[:, 1] - 23.6) * 1.6) - np.abs(p[:, 0])
        return np.max([np.abs(bell(p) + .15) - .17, 22.0 - p[:, 1], np.where(p[:, 2] < 0, gap, -9), p[:, 1] - 26.4,
                       np.where(np.abs(p[:, 0]) > 3.4, (22.9 + .55 * (np.abs(p[:, 0]) - 3.4)) - p[:, 1], -9)], 0)
    q = Part((-5.6, 17.2, -4.4), (5.6, 26.8, 4.6)).add(CLOTH, robe, lambda p: -.02 + .22 * np.sin(np.arctan2(p[:, 0], -p[:, 2]) * 7 + p[:, 1] * .3)).add(RIM, lapel, .05)
    q = caped(q, yoke)
    q.cell = .185
    return q


def panel(a0, a1, top, end, last):
    """Some of the cape, from one side of that to the other, hung at its top. Where the whole of him stands; to be moved."""
    def form(p):
        a = np.degrees(about(p)) % 360 if a0 > 90 else np.degrees(about(p))
        hem = end - ((.28 * np.sin(np.radians(a) * 5 + 1) + .14 * np.sin(np.radians(a) * 13)) if last else 0)
        part_ = (4 + 2.6 * np.maximum(0, 23 - p[:, 1])) if abs(a0) < 90 else 0            # (open before, and the more so the lower)
        return np.max([np.abs(bell(p) + .15) - .17, hem - p[:, 1], p[:, 1] - top, np.where(a0 > -3, np.maximum(a0, part_) - a, a0 - a) * .07, np.where(a1 < 3, a - np.minimum(a1, -part_), a - a1) * .07], 0)
    q = caped(Part((-6.4, end - .8, -5.4), (6.4, top + .1, 5.6)), form)
    q.cell = .185
    return q


def over_arm(L):
    """The cape's side, which goes with his arm; the black sleeve under that, and the arm."""
    def form(p):
        y, a = p[:, 1], np.arctan2(p[:, 0], -p[:, 2])
        k = np.clip((1.2 - y) / (L + 1.2), 0, 1.3)
        r0 = 1.15 + 1.05 * k ** .8
        d = np.sqrt((p[:, 0] / 1.0) ** 2 + (p[:, 2] / 1.22) ** 2) - r0 + .13 * k * np.sin(a * 7 + y * .4)
        cap = ball(p, (0, -.1, 0), (1.5, 1.35, 1.75))
        hem = -L * .98 + .22 * np.sin(a * 4 + 1) + .1 * np.sin(a * 9)
        return np.maximum(np.minimum(np.max([np.abs(d + .14) - .16, y - .1], 0), np.maximum(cap, -y)), hem - y)

    def sleeve(p):
        d = np.hypot(p[:, 0], p[:, 2]) - 1.02 - .05 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1])
        return np.max([d, p[:, 1] - .3, -L * .80 - p[:, 1]], 0)
    q = Part((-3, -L - 1.3, -3.2), (3, 1.7, 3.2)).add(SKIN, lambda p: curve(p, [(0, 0, 0), (.05, -L * .5, .1), (0, -L, 0)], [.95, 1.0, .9]), -.02)
    q.add(CLOTH, sleeve, lambda p: -.02 + .2 * np.sin(np.arctan2(p[:, 0], p[:, 2]) * 5 + p[:, 1]))
    q.add(CLOAK, form, lambda p: .03 - .34 * step(.4, .9, np.sin(np.arctan2(p[:, 0], -p[:, 2]) * 7 + p[:, 1] * .4))).add(CLOTH, lambda p: np.maximum(form(p) - .02, -spots(np.arctan2(p[:, 0], -p[:, 2]) * 1.9 + 40, p[:, 1] + 50, 2) * .6), -.5)
    q.cell = .185
    return q


def forearm(L):
    """An old man's, and a strong one's: cords down it, and the skin in folds at the elbow and the wrist."""
    def flesh(p):
        d = curve(p, [(0, 0, 0), (.05, -L * .28, .08), (0, -L * .72, .02), (0, -L, 0)], [.92, 1.12, .78, .62])
        d = over(d, curve(p, [(.45, -.2, -.3), (.55, -L * .32, -.32), (.22, -L * .85, -.2)], [.46, .62, .28]))
        d = over(d, curve(p, [(-.35, -.3, .35), (-.42, -L * .35, .42), (-.12, -L * .85, .25)], [.42, .58, .26]))
        return over(d, ball(p, (0, .1, .45), (.52, .5, .42)))

    def old(p):
        y, a = p[:, 1], np.arctan2(p[:, 0], -p[:, 2])
        rings = groove(y + .12 * np.sin(a * 2), .42, .12) * (step(-.9, -.4, y) + step(-L * .80, -L * .9, y))
        strokes = (np.abs(np.sin(a * 5 + y * .35)) < .12) * (np.sin(y * 3.1 + 5 * np.round(a * 5 / np.pi)) > .35)
        return -.38 * rings - .3 * strokes
    q = Part((-2.0, -L - .8, -2.0), (2.0, 1.2, 2.0)).add(SKIN, flesh, lambda p: .0 + .8 * ink(flesh, .8, .12)(p) + old(p))
    q.cell = .12
    return q


def palm():
    q = fb.palm()
    flesh = q.forms[0][1]
    lines = lambda p: -.30 * ((np.abs(np.sin(p[:, 0] * 6.5 + .8)) < .13) * (p[:, 2] > .1) * (p[:, 1] < -.3)) - .34 * (p[:, 2] < -.12) * step(.05, .02, np.abs(p[:, 1] + .75 + .45 * p[:, 0] ** 2))  # noqa: E731
    q.forms = [(SKIN, flesh, lambda p: .02 + .9 * ink(flesh, .6, .1)(p) + lines(p))]
    q.cell = .085
    return q


def digit(L, r, last):
    """Knuckles, and the skin over them in creases; a pale nail."""
    r = r * 1.16
    if last:
        form = lambda p: curve(p, [(0, .03, 0), (0, -L * .45, .0), (0, -L * .84, -.02)], [r, r * .95, r * .62])  # noqa: E731
        nail = lambda p: np.max([form(p) - .035, ball(p, (0, -L * .72, r * .85), (r * .62, L * .22, r * .6))], 0)  # noqa: E731
        q = Part((-.5, -L - .4, -.5), (.5, .5, .5)).add(SKIN, form, lambda p: .0 - .32 * step(.05, .02, np.abs(p[:, 1] + .1)) * (p[:, 2] > 0)).add(WHITE, nail, .05)
    else:
        form = lambda p: np.minimum(rod(p, (0, 0, 0), (0, -L, 0), r * .92, r * .84), ball(p, (0, -L, .02), (r * 1.12,) * 3))  # noqa: E731
        q = Part((-.5, -L - .4, -.5), (.5, .5, .5)).add(SKIN, form, lambda p: .02 - .34 * (p[:, 2] > 0) * step(.05, .02, np.abs(np.abs(p[:, 1] + L) - .11)))
    q.cell = .075
    return q


def fleece():
    """A roll as thick as his leg, up behind his ears and round and down to where it is laced: smooth, with a stroke of shadow here and there."""
    path = [(0, 28.6, 2.75), (1.9, 28.5, 2.35), (3.45, 28.0, .9), (3.75, 27.0, -.8), (2.9, 25.9, -2.3), (1.5, 24.85, -3.15), (.62, 24.3, -3.45)]
    thick = [1.55, 1.55, 1.42, 1.34, 1.20, .92, .50]

    def form(p):
        q = sym(p)
        d = curve(q, path, thick)
        d = join(d, curve(q, [(0, 26.6, 2.6), (2.6, 26.2, 1.9), (3.6, 25.6, .2), (2.6, 24.9, -1.9)], [1.3, 1.3, 1.15, .8]), k=.5)
        a = np.arctan2(q[:, 0], -q[:, 2])
        return d - .07 * np.sin(a * 11 + q[:, 1] * 1.6) - .04 * np.sin(a * 23 - q[:, 1] * 2)

    def line(p):
        q = sym(p)
        a = np.arctan2(q[:, 0], -q[:, 2])
        f = q[:, 1] * 1.25 - a * 1.7 + .5 * np.sin(a * 3)
        return groove(f, 1.0, .10) * (np.sin(a * 13 + 4 * np.round(f)) > .15)
    q = Part((-5.6, 22.6, -4.6), (5.6, 30.6, 4.6)).add(WOOL, form, lambda p: .10 - .34 * line(p) - .26 * step(25.6, 24.6, p[:, 1]) * (np.abs(p[:, 0]) > 1.6) - .16 * step(0, 2, p[:, 2]))
    # What holds it together: cord, crossed over and over, black.
    lace = lambda p: np.min([curve(p, [(-.66 * s, 25.75 - .56 * i, -3.45 - .22 * min(i, 2)), (0, 25.45 - .56 * i, -3.85 - .22 * min(i, 2)), (.66 * s, 25.15 - .56 * i, -3.45 - .22 * min(i, 2))], [.16, .19, .16]) for i in range(4) for s in (1, -1)], 0)  # noqa: E731
    q.add(CLOTH, lace, lambda p: -.3 + .55 * step(-.06, .06, np.sin(p[:, 1] * 11.2 + np.abs(p[:, 0]) * 3)))
    q.cell = .19
    return q


def neck():
    q = Part((-1.9, 22.0, -7.4), (1.9, 27.0, 2)).add(SKIN, lambda p: curve(p, [(0, 23.6, -1.0), (0, 24.4, -3.0), (0, 25.6, -4.8)], [1.6, 1.5, 1.3]), -.25)
    q.cell = .16
    return q


def hips():
    def form(p):
        q = sym(p)
        return join(ball(p, (0, 17.7, .3), (2.7, 2.2, 2.1)), ball(q, (1.5, 16.4, .3), (1.55, 1.8, 1.7)), k=.6)

    def sash(p):
        return np.max([np.hypot(p[:, 0] / 2.85, (p[:, 2] - .3) / 2.3) - 1, np.abs(p[:, 1] - 18.9) - .5], 0)
    q = Part((-4.2, 14.2, -3), (4.2, 21, 3.4)).add(CLOTH, form, lambda p: -.02 + .1 * noise(p, 1.2))
    q.add(FLESH, sash, lambda p: -.1 - .3 * groove(p[:, 1], .34, .12))
    q.cell = .17
    return q


def flames(p, top, high, seed):
    """Above 0 where the black has burnt up into it in tongues, as high as that."""
    a = np.arctan2(p[:, 0], -p[:, 2])
    t = a * 3 + seed + .5 * np.sin(p[:, 1] * 1.3 + seed)
    return top + high * (.5 + .5 * np.sin(t)) ** 1.6 + .5 * np.sin(a * 7 + seed) - p[:, 1]


def leg(part, puff, seed, shin):
    """Wide trousers, gathered over his boot; flames up from the knee and down from the hip."""
    bare = part.forms[0][1]
    L = 8.3 if shin else 8.1

    def form(p):
        a, k = np.arctan2(p[:, 0], p[:, 2]), np.clip(-p[:, 1] / L, 0, 1)
        loose = puff * (1.1 - .5 * k if not shin else (1 - k) * .55 + 1.15 * np.sin(np.pi * np.clip(k * 1.25, 0, 1)) ** .8)
        return np.maximum(bare(p) - loose + .10 * np.sin(a * 6 + p[:, 1] * .5), (-6.5 - p[:, 1]) if shin else -99 + 0 * a)
    q = Part(part.lo - 1.4, part.hi + 1.4).add(CLOTH, form, lambda p: .06 - .3 * step(.3, .9, np.sin(np.arctan2(p[:, 0], p[:, 2]) * 6 + p[:, 1] * .5)))
    low, high = (-5.9, 4.6) if shin else (-8.4, 3.0)
    q.add(LAVA, lambda p: np.maximum(form(p) - .02, -flames(p, low, high, seed)), -.12).add(CLOAK, lambda p: np.maximum(form(p) - .03, -flames(p, low - .35, high - .2, seed)), -.02)
    if shin:
        # His boot: high, turned over at the top.
        boot = lambda p: np.maximum(curve(p, [(.05, -5.6, .2), (.15, -8.6, .35)], [1.02, .82]), p[:, 1] + 6.1)  # noqa: E731
        cuff = lambda p: np.max([curve(p, [(.05, -5.6, .2), (.15, -8.6, .35)], [1.24, 1.0]), np.abs(p[:, 1] + 6.55) - .42], 0)  # noqa: E731
        q.add(FLESH, boot, -.2).add(FLESH, cuff, lambda p: .0 - .3 * step(-6.8, -6.95, p[:, 1]))
    q.cell = .19
    return q


def foot():
    """In a boot: a sole, a heel, a strap, and a toe that turns up."""
    def boot(p):
        d = join(ball(p, (0, -.1, .1), (.84, .9, .88)), ball(p, (.05, -.62, .55), (.72, .62, .82)), k=.4)
        d = join(d, curve(p, [(0, -.35, -.3), (.08, -.58, -1.5), (.12, -.62, -2.6), (.12, -.36, -3.2)], [.72, .66, .60, .30]), k=.4)
        return np.maximum(d, -1.08 - p[:, 1])
    sole = lambda p: np.max([np.hypot((p[:, 0] - .08) / (.80 - .04 * p[:, 2]), (p[:, 2] + 1.0) / 2.55) - 1, np.abs(p[:, 1] + 1.08) - .15], 0)  # noqa: E731
    strap = lambda p: np.maximum(boot(p) - .08, np.abs(p[:, 2] + .95 + .5 * (p[:, 1] + .3)) - .17)  # noqa: E731
    q = Part((-1.3, -1.5, -3.8), (1.5, 1.1, 1.7)).add(FLESH, boot, lambda p: -.16 + .06 * noise(p, 2)).add(CLOTH, sole, -.1).add(CLOTH, strap, .1)
    q.cell = .11
    return q


# ---- How he stands: his shoulders rolled, his neck pushed out before him, his chin up. It is no cringe: he is having a closer look at you. ----
HEAD = np.array([0, -1.7, -4.4])


def stoop(y):
    """How far forward his back has got, at that height."""
    k = np.clip(np.asarray(y, float) - 18.5, 0, 7)
    return -.046 * k ** 2 - .25 * np.clip(np.asarray(y, float) - 25.5, 0, 9)


def stooped(part):
    out = Part(part.lo + (0, 0, float(stoop(part.hi[1]))), part.hi)
    back = lambda f: (lambda p: f(p - np.stack([0 * p[:, 1], 0 * p[:, 1], stoop(p[:, 1])], 1)))  # noqa: E731
    out.forms = [(c, back(f), back(t) if callable(t) else t) for c, f, t in part.forms]
    out.cell = part.cell
    return out


AT = dict(D.LEGS) | {'torso': (0, 20.2, .4), 'neck': (0, 24.4, -1.5), 'head': (0, 25.2, -4.3), 'jaw': (0, 28.2, -4.5), 'arm_left': (3.55, 24.0, -1.1), 'forearm_left': (4.6, 19.3, -1.0), 'hand_left': (5.1, 14.5, -1.7)}


def sculpt():
    big = lambda q: grown(q, BIG, (0, CHIN, -.1), np.array((0, NECK, -.35)) + HEAD)  # noqa: E731
    jaw, teeth, low = fb.jaw(), fb.teeth(True), fb.teeth(False)
    jaw.forms = jaw.forms[:-1]                                                          # (no tongue: nobody has seen one)
    jaw.cell, teeth.cell, low.cell = .068, .055, .055
    at = np.array([0, NECK + (EYE[1] - CHIN) * BIG, (EYE[2] + .1) * BIG - .35 + .62]) + HEAD
    trunk = {'body': hips(), 'torso': stooped(torso()), 'neck': neck(), 'head': fb._moved(head(), HEAD), 'jaw': big(jaw), 'teeth': big(teeth), 'teeth_low': big(low)}
    put = lambda q, w: fb._moved(q, -np.array(w, float))  # noqa: E731
    hang = [('fleece', 'torso', (0, 25.6, .3), put(stooped(fleece()), (0, 25.6, .3)))]
    for n, a0, a1, w in (('cape_left', 2, 72, (2.0, 22.1, -2.9)), ('cape_right', -72, -2, (-2.0, 22.1, -2.9)), ('cape_back', 104, 256, (0, 22.1, 3.9))):
        bow = float(stoop(w[1])) * (1.35 if n == 'cape_back' else 1)
        end = np.array(w) * (1.06, 1, 1.06) - (0, 3.6, 0)
        hang += [(n, 'torso', (w[0], w[1], w[2] + bow), put(panel(a0, a1, 22.1, 18.4, False), w)), (n + '_tip', n, tuple(end + (0, 0, bow)), put(panel(a0, a1, 18.5, 14.6, True), end))]
    face = [('eye', 'head', at, eyeball()), ('lid', 'head', at, lid(True)), ('lid_low', 'head', at, lid(False))]
    limbs = dict(arm=over_arm, forearm=forearm, hand=lambda: grown(palm(), 1.46), big=1.44, leg=lambda: leg(fb.slim(fb.thigh(), .70, 1.08), .38, .4, False), shin=lambda: leg(fb.slim(fb.shin(), .82, 1.03), .48, 1.9, True), foot=foot)
    return D.sculpt(AT, D.REST, trunk, limbs, hang, face, digits=digit)


if __name__ == '__main__':
    D.main(NAME, sculpt)
