#!/usr/bin/env python3
"""Dagon as he is at first, before he has told anybody his name (docs/DISASTERS.md): something that was never finished, floating, under a sheet.

As the show has him: a small red octopus of a face looking out from under white cloth, two great round eyes that do not go together, lips like a ring, arms
that hang from it with black stripes to their black tips; a pale, lumpy sack of a body with dimples in it; two thin red arms with claws.
The same bones as tools/voxel_dagon.py, so that whatever he does then he can do now.
Run: python3 -B tools/voxel_dagon_husk.py [--sheet OUT.png [clip times] [yaws] [--face y zoom]]
"""
import numpy as np

import disaster_body as D
import voxel_dagon as big
import voxel_finger_bearer as fb
from disaster_body import grown
from voxel_finger_bearer import CLOTH, PINK, SKIN, VOID, WHITE, ink, noise, over, sym
from voxel_rika import Part, ball, curve, groove, join, rod, step

NAME = 'dagon_husk'
RED, PALE, INK, SHEET = SKIN, PINK, CLOTH, WHITE
REDS = '33060f 520c19 761524 9c2230 b73537 cb4d44 df7560 f3b498'
D.ramps(SKIN=REDS, BLOOD=REDS, PINK='5c544c 837a6e aaa091 c6bdad d8d0c0 e6dfd1 f1ece1 fbf8f0', CLOTH='050407 0a080d 110e15 19151e 221e29 2e2937 3d3748 524b5e', VOID='030203 060405 0a0608 0f090b 150d10 1c1216 25181d 2f2026',
        WHITE='8a8f98 aab0b8 c7ccd2 dde1e5 ebedf0 f4f5f7 fafbfc ffffff', NAVY='160409 2a0810 400d18 5a1422 741d2e 8c2b3c a34252 bb626e', FLESH='3a1014 5f1d20 87302f ae4a43 cc6a5b de8c78 edb09a f9d6c4', GUM='16040a 2a0810 420e18 5c1621 75222b 8d353a a5504f bd706a',
        OLIVE='4c4a0c 767214 a19c22 c8c238 e2dd62 f2ee9a fffcd8 ffffff', TOOTH='4e4a48 7d7872 a8a299 c9c4ba dedad0 ece9e0 f6f4ee ffffff', IRIS='050302 0b0604 150c07 24150c 352013 4a2e1c 664229 8a5f3f')
FACE = np.array([0, 29.2, -1.9])
EYES = [((1.55, 30.7, -3.35), 1.12), ((-1.50, 30.95, -3.30), 1.24)]


def lump(p):
    """What he has for a body."""
    q = sym(p)
    d = join(ball(p, (0, 21.2, .6), (4.3, 4.6, 3.9)), ball(p, (0, 17.0, .4), (3.7, 3.6, 3.4)), k=1.4)
    d = join(d, ball(p, (0, 25.4, .6), (3.4, 2.8, 3.0)), k=1.0)
    # (What he has in front is folds, each over the next, and none of them in pairs.)
    for a, b, r in (((-3.4, 23.4, -1.6), (3.0, 24.2, -1.5), 1.5), ((-3.0, 20.6, -2.2), (3.6, 21.5, -1.7), 1.7), ((-3.5, 18.0, -1.5), (2.6, 18.4, -2.1), 1.6), ((-2.6, 15.3, -1.2), (2.9, 15.0, -1.0), 1.5)):
        d = over(d, curve(p, [a, (0, (a[1] + b[1]) / 2 - .5, -2.9 if a[1] > 16 else -2.2), b], [r * .8, r, r * .8]))
    for y, r in ((23.2, 1.7), (20.2, 1.8), (17.2, 1.7), (14.9, 1.5)):
        d = over(d, curve(p, [(-3.2, y + .3, 1.6), (.2, y - .3, 2.7), (3.3, y + .1, 1.5)], [r * .8, r, r * .8]))
    for x, y, z, r in ((3.5, 21.6, 1.9, 1.9), (3.1, 16.6, .6, 1.6)):
        d = over(d, ball(q, (x, y, z), (r, r * .95, r)))
    return d


def dimples(p):
    """Navels, as it were: a dark dot with a ring of shadow, wherever he feels like it."""
    spots = np.array([(.9, 19.6, -4.2), (-3.9, 21.8, -2.4), (3.6, 19.6, -2.5), (-4.9, 19.4, -.7), (5.1, 21.3, .6), (1.4, 15.2, -3.2), (-3.0, 16.6, -2.7), (0, 22.2, 4.6), (-2.6, 18.0, 4.0), (2.8, 24, 4.2)])
    d = np.min(np.linalg.norm(p[:, None] - spots[None], axis=2), 1)
    return -.55 * step(.34, .22, d) - .20 * step(.14, .05, np.abs(d - .62))


def belly(lo, hi):
    form = lambda p: np.maximum(lump(p), np.maximum(lo - p[:, 1], p[:, 1] - hi))  # noqa: E731
    # (Worn through where he sits: his own colour shows below.)
    q = Part((-6, lo - .2, -5.4), (6, hi + .2, 5.8)).add(PALE, form, lambda p: -.02 + .9 * ink(lump, .9, .22)(p) + dimples(p) + .05 * noise(p, 1.4) - .22 * (np.abs(np.sin(p[:, 0] * 2.1 + 1.4 * np.sin(p[:, 1] * 1.3))) < .07))
    return q.add(RED, lambda p: np.maximum(form(p) - .03, p[:, 1] - 14.4 - .5 * np.sin(p[:, 0] * 2.3) - .3 * np.sin(p[:, 2] * 3)), -.1)


def skull(p):
    q = sym(p)
    d = join(ball(p, (0, 31.4, .2), (3.5, 3.5, 3.5)), ball(p, FACE + (0, -.1, .2), (2.3, 2.0, 1.9)), k=1.0)
    d = over(d, curve(q, [(.4, 32.3, -3.3), (1.6, 32.5, -3.2), (2.8, 31.6, -2.2)], [.5, .62, .5]))
    return over(d, curve(q, [(2.8, 30.0, -2.0), (1.7, 29.4, -3.2), (.9, 29.6, -3.7)], [.5, .55, .5]))


def lips(p):
    """A ring of them, pushed out."""
    a = p - (FACE + (0, -.55, -1.95))
    r = np.hypot(a[:, 0], a[:, 1] * 1.05)
    return np.hypot(r - .78, a[:, 2] * .8) - .46 - .06 * np.sin(np.arctan2(a[:, 1], a[:, 0]) * 9)


def head():
    flesh = lambda p: np.minimum(skull(p), 9)  # noqa: E731
    whole = lambda p: np.max([flesh(p)] + [-ball(p, e, (r * 1.02,) * 3) for e, r in EYES], 0)  # noqa: E731
    q = Part((-4.2, 26.6, -6), (4.2, 35.6, 4.2)).add(RED, whole, lambda p: .02 + .9 * ink(skull, .9, .2)(p) + .1 * noise(p, 1.8) - .28 * sum(groove(np.hypot((p[:, 0] - e[0]) * .9, p[:, 1] - e[1]), .34, .07) * step(1.2, 1.3, np.hypot(p[:, 0] - e[0], p[:, 1] - e[1])) * step(2.1, 1.8, np.hypot(p[:, 0] - e[0], p[:, 1] - e[1])) for e, _ in EYES))
    a = FACE + (0, -.55, -1.95)
    q.add(VOID, lambda p: ball(p, a + (0, 0, .25), (.72, .7, .5)), -.3)
    q.cell = .15
    return q


def ring():
    q = Part((-1.6, 27.0, -4.9), (1.6, 30.2, -2.9)).add(RED, lips, lambda p: .18 - .2 * (np.sin(np.arctan2(p[:, 1] - FACE[1] + .55, p[:, 0]) * 9) < -.5))
    q.cell = .12
    return q


def eye(r, off):
    """All white, and a dot somewhere in it."""
    at = lambda p, k: np.max([np.hypot(p[:, 0] - off[0], p[:, 1] - off[1]) - r * k, ball(p, (0, 0, 0), r) - .035, p[:, 2]], 0)  # noqa: E731
    q = Part((-r - .1,) * 3, (r + .1,) * 3).add(SHEET, lambda p: ball(p, (0, 0, 0), r), lambda p: .12 - .3 * step(.3, 1.1, p[:, 1]) - .25 * step(.7, .85, np.hypot(p[:, 0], p[:, 1]) / r))
    q.add(INK, lambda p: at(p, .30), -.3).add(SHEET, lambda p: np.max([np.hypot(p[:, 0] - off[0] - .12, p[:, 1] - off[1] - .14) - .08, ball(p, (0, 0, 0), r) - .06, p[:, 2]], 0), .3)
    q.cell = .09
    return q


def hood(p):
    """Over his head like a child's ghost, held off it by what is under it, its edge above his eyes."""
    a = np.arctan2(p[:, 0], -(p[:, 2] - .2))
    y = p[:, 1]
    k = np.clip((34.8 - y) / 8, 0, 1)
    R = 3.85 * np.sqrt(np.clip(1 - ((y - 31.3) / 4.05) ** 2, 0, 1))
    R = np.where(y < 31.3, 3.85 + .55 * (31.3 - y) * .55, R)
    fold = (.05 + .30 * k) * np.sin(a * 6 + .8 * np.sin(a * 2)) + .10 * k * np.sin(a * 13 + y)
    r = np.hypot(p[:, 0], (p[:, 2] - .2) * .98)
    return np.minimum(np.where(y > 31.3, ball(p, (0, 31.3, .2), (3.85, 4.05, 3.92)) + fold, r - R + fold), 9), a


def sheet():
    def form(p):
        d, a = hood(p)
        # Open before, like curtains.
        front = 32.35 - 3.9 * np.clip((np.abs(a) - .62) / .5, 0, 1) ** 1.2 - .25 * np.sin(a * 5)
        return np.max([np.abs(d - .02) - .17, front - p[:, 1], 27.6 - p[:, 1]], 0)
    q = Part((-6, 27.2, -5), (6, 36, 6)).add(SHEET, form, lambda p: .06 - .34 * step(.35, .9, np.sin(hood(p)[1] * 6 + .8 * np.sin(hood(p)[1] * 2))) * step(34.4, 32.5, p[:, 1]))
    q.cell = .18
    return q


def fall(a0, a1, top, end, last):
    """What of it hangs down behind him and at his sides."""
    def form(p):
        d, a = hood(p)
        a = np.degrees(a) % 360
        hem = end + ((.5 * np.sin(np.radians(a) * 4) + .25 * np.sin(np.radians(a) * 11)) if last else 0)
        return np.max([np.abs(d - .02) - .17, hem - p[:, 1], p[:, 1] - top, (a0 - a) * .08, (a - a1) * .08], 0)
    q = Part((-7.6, end - .9, -6.6), (7.6, top + .1, 7.6)).add(SHEET, form, lambda p: .04 - .36 * step(.35, .9, np.sin(hood(p)[1] * 6 + .8 * np.sin(hood(p)[1] * 2))) - (.12 * step(end + 1.0, end, p[:, 1]) if last else 0))
    q.cell = .2
    return q


def striped(L, r0, r1, last, black):
    """A length of one of his arms; the further down the more of it is black."""
    q = big.arm_of_beard(L, r0, r1, last)
    form = q.forms[0][1]
    q.forms = [(RED if c != big.CREAM else PALE, f, t) for c, f, t in q.forms]
    return q.add(INK, lambda p: np.maximum(form(p) - .02, .5 * (1 - .62 * black) - np.abs((p[:, 1] / .95) % 1 - .5)) if black < 1 else form(p) - .02, -.1)


def legs():
    """Two more of them, for what would be his legs."""
    return striped(8.1, 1.25, .90, False, .25)


def shins():
    return striped(7.0, .90, .10, True, .75)


AT = dict(D.LEGS) | {'leg_left': (1.5, 15.2, .6), 'shin_left': (1.75, 7.9, .9), 'torso': (0, 20.2, .4), 'neck': (0, 26.6, .5), 'head': (0, 28.0, .4), 'jaw': tuple(FACE), 'arm_left': (3.5, 24.4, -.9), 'forearm_left': (4.9, 20.9, -1.6), 'hand_left': (5.2, 17.6, -2.9)}


def sculpt():
    trunk = {'body': belly(12, 20.2), 'torso': belly(20.0, 28.6), 'neck': Part((-1, 27, -1), (1, 28, 1)).add(RED, lambda p: ball(p, (0, 27.5, 0), .4)), 'head': head(), 'teeth': ring()}
    face = [('eye' if i == 0 else 'eye_2', 'head', e, eye(r, ((-.20, -.12), (.30, .10))[i])) for i, (e, r) in enumerate(EYES)]
    face += [(n + ('' if i == 0 else '_2'), 'head', e, D.lid(r, n == 'lid', RED, 46, .09)) for i, (e, r) in enumerate(EYES) for n in ('lid', 'lid_low')]
    put = lambda q, w: fb._moved(q, -np.array(w, float))  # noqa: E731
    hang = [('sheet', 'head', (0, 32, .2), put(sheet(), (0, 32, .2)))]
    for n, a0, a1, w in (('cloth', 62, 128, (5.0, 27.8, -.2)), ('cloth_back', 128, 232, (0, 27.8, 5.2)), ('cloth_side', 232, 298, (-5.0, 27.8, -.2))):
        end = np.array(w) * (1.12, 1, 1.12) - (0, 4.6, 0)
        hang += [(n, 'sheet', w, put(fall(a0, a1, 28.3, 23.2, False), w)), (n + '_tip', n, tuple(end), put(fall(a0, a1, 23.3, 18.6, True), end))]
    thin = lambda make, k: (lambda L: fb.slim(make(L), k))  # noqa: E731
    limbs = dict(arm=thin(fb.upper, .62), forearm=thin(fb.fore, .66), hand=lambda: grown(fb.palm(), .92), big=.95, leg=legs, shin=shins, foot=lambda: Part((-.2,) * 3, (.2,) * 3).add(INK, lambda p: ball(p, (0, 0, 0), .05)))
    loose = []
    for i in range(8):
        k = (i - 3.5) / 3.5
        a = np.array([2.2 * k, 28.0 + .1 * (i % 2), -3.1 + 1.3 * k * k + .5 * (i % 2)])
        Ls, r, up = np.array([1.8, 1.8, 2.0]) * (1.1 - .2 * (i % 2) + .15 * np.sin(i * 2.4)), .52, 'jaw'
        for j, L in enumerate(Ls):
            b = a + np.array([.16 * k + .12 * np.sin(i * 2 + j * 2), -1, (-.30, -.1, .1)[j]]) * L
            loose.append(('beard_%d_%d' % (i + 1, j + 1), up, a, striped(float(np.linalg.norm(b - a)), r, r * .8 if j < 2 else .07, j == 2, (.1, .5, 1)[j]), b))
            up, a, r = loose[-1][0], b, r * .8
    return D.sculpt(AT, {k: v for k, v in D.REST.items() if 'leg' not in k and 'shin' not in k} | {'leg_left': (0, 0, 0), 'shin_left': (0, 0, 0)}, trunk, limbs, hang, face, loose=loose)


if __name__ == '__main__':
    D.main(NAME, sculpt)
