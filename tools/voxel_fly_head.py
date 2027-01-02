#!/usr/bin/env python3
"""The Fly Heads, the smallest curses there are, no two kinds alike. Sculpted with the Finger Bearer's tools, in far bigger cubes, because
they come by the dozen.

Five kinds, all to be seen where Toji lets a swarm of them go at Gojo (season 2, episode 3), the first also in the cage in chapter 21 and in
its official colours:
  frog     salmon; a head with a lobe out to each side and a blank round eye on each; three square teeth; thin arms and legs; a bird's wings
  waist    brown; green eyes at the sides of a small head, a neck, a pinched waist, and a fat spotted abdomen; brown wings in fingers
  grub     ochre, in rings with dark lines between; next to no face; wings that are only rags going too fast to see
  balloon  a pink ball with one eye, a thin tail that curls, and a bat's wings much too small for it
  hog      mauve, on four legs it doesn't walk on; round black eyes, its mouth hanging open; a bird's wings
Run: python3 -B tools/voxel_fly_head.py
     python3 -B tools/voxel_fly_head.py --sheet OUT.png [yaws]      (to look at them without the game; writes nothing else)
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

KINDS, SIZE, CUBE = ('frog', 'waist', 'grub', 'balloon', 'hog'), 256, .4
SKIN, PALE, LINE, EYE, PUPIL, TOOTH, VOID, WING, QUILL = range(9)


def ramp(dark, mid, light):
    """Eight steps through three colours; what the light falls on evenly comes out as the middle one."""
    c = [np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float) for h in (dark, mid, light)]
    return np.array([[np.interp(i, (0, 4.9, 7), [v[k] for v in c]) for k in range(3)] for i in range(8)])


WHITE, BLACK, MOUTH, TEETH = ramp('7c8088', 'f4f4f0', 'ffffff'), ramp('050406', '151014', '2a2228'), ramp('0c0407', '2e1118', '4a1e28'), ramp('6a6250', 'eae6d2', 'ffffff')
COLOURS = {
    'frog': (ramp('5e2c26', 'e6a597', 'f8d2c6'), ramp('6e3830', 'efb9ab', 'fbded4'), ramp('32120e', '8c4a40', 'b06a5c'), WHITE, BLACK, TEETH, MOUTH, ramp('5c7684', 'dfe9ee', 'ffffff'), ramp('3c5260', '9fb8c6', 'c8d8e0')),
    'waist': (ramp('2e1b1b', '94706b', 'b8958e'), ramp('4c302d', 'c79e96', 'e0bdb4'), ramp('1a0d0d', '46302e', '64484a'), ramp('3c6458', 'a8d8c4', 'd8f4e8'), BLACK, TEETH, MOUTH, ramp('2a1a1a', '755652', '967470'), ramp('170c0c', '4a3432', '644a48')),
    'grub': (ramp('3a2410', 'ad8a54', 'd0b07a'), ramp('4c3218', 'c6a46a', 'e2c793'), ramp('1a0e06', '4a3119', '684a2a'), BLACK, BLACK, TEETH, MOUTH, ramp('6a4420', 'd09a5c', 'eec48c'), ramp('4a2e14', 'a87840', 'c89858')),
    'balloon': (ramp('5c3444', 'e8a6b2', 'fad2d8'), ramp('6a3e4c', 'f0b8c0', 'fce0e4'), ramp('2c1018', '84505c', 'a87080'), WHITE, BLACK, TEETH, MOUTH, ramp('1c080e', '66323e', '8a4c58'), ramp('10040a', '3c1a24', '582c36')),
    'hog': (ramp('3c2638', 'c094aa', 'dcb8c8'), ramp('4c3246', 'd2a8ba', 'eacad6'), ramp('1e1020', '644660', '846280'), WHITE, BLACK, TEETH, MOUTH, ramp('2c1c30', '846480', 'a888a2'), ramp('1a0e1e', '543c54', '705470'))}
MID = np.array((0, 8.0, 0))


def limb(pts, rs, tone=-.06, what=SKIN):
    p = np.array(pts, float)
    lo, hi = p.min(0) - 1, p.max(0) + 1
    return Part(lo, hi).add(what, lambda q: curve(q, pts, rs), tone)


def eye(r, pupil, off=0.0):
    b = lambda p: ball(p, (0, 0, 0), r)  # noqa: E731
    q = Part((-r - .5,) * 3, (r + .5,) * 3).add(EYE, b, .12)
    return q.add(PUPIL, lambda p: np.max([b(p), np.hypot(p[:, 0] - off, p[:, 1] - off) - pupil, p[:, 2] + r * .35], 0))


def blob(form, size, what=SKIN, tone=None):
    return Part((-size,) * 3, (size,) * 3).add(what, form, tone)


def wing(L, n, notch, lo, hi, short, seed=0, quills=True):
    """One cube thick, out to its side and facing forward: {n} feathers fanned from where it turns, the first along its front edge. {notch}: how
    deep it is cut between them; {short}: how much of the last is left."""
    def polar(p):
        a = (math.radians(hi) - np.arctan2(p[:, 1], p[:, 0])) / math.radians(hi - lo)
        return np.hypot(p[:, 0], p[:, 1]), a

    def sheet(p):
        r, a = polar(p)
        k = np.clip(np.floor(a * n), 0, n - 1)
        f = np.abs(a * n - k - .5) * 2
        h = np.random.RandomState(seed + 5).rand(n)[k.astype(int)]
        far = L * (1 - (1 - short) * (k + .5) / n) * (1 - notch * f ** (1.3 if notch < .5 else .8)) * (1 - .22 * h * (notch > .5))
        return np.max([r - far, -a * 4, (a - 1) * 4, np.abs(p[:, 2] - .2) - .2, -p[:, 0]], 0)

    def lines(p):
        r, a = polar(p)
        k = a * n
        return np.where((a < .55 / n) | (np.abs(k - np.round(k)) < .17) & (r < L * .7) & (r > 1), sheet(p), 9.0)
    q = Part((-.4, -L, -.4), (L + .4, L, .8)).add(WING, sheet, lambda p: .10 * np.sin(np.hypot(p[:, 0], p[:, 1]) * 1.6))
    return q.add(QUILL, lines) if quills else q


class Body:
    def __init__(self):
        self.bones, self.parts = {'root': ((0, 0, 0), (0, 0, 0), None)}, {}

    def bone(self, n, at, up, part=None, rest=(0, 0, 0)):
        """{at} from the middle of it."""
        at = MID + at
        self.bones[n] = (tuple(float(v) for v in at), tuple(rest), up)
        if part is not None:
            part.cell = CUBE
            self.parts[n] = (part, np.eye(3), at)

    def both(self, n, at, up, part, rest=(0, 0, 0)):
        for s, m in (('left', 1), ('right', -1)):
            self.bone(n.replace('#', s), np.array(at) * (m, 1, 1), up, part() if m > 0 else FB._mirror(part()), (rest[0], rest[1] * m, rest[2] * m))


def frog():
    b = Body()
    b.bone('body', (0, 0, 0), 'root', Part((-3, -5, -3), (3, 1, 3)).add(SKIN, lambda p: join(ball(p, (0, -2.2, .1), (1.5, 1.8, 1.35)), rod(p, (0, -1, .1), (0, 0, .1), 1.25), k=.8), lambda p: -.03)
           .add(PALE, lambda p: np.max([ball(p, (0, -2.3, .1), (1.78, 1.9, 1.5)), ball(p, (0, -2.5, -1.6), (1.2, 1.4, 1.0))], 0), .03))

    def skull(p):
        q = sym(p)
        return join(ball(p, (0, 2.7, .1), (2.1, 1.9, 1.85)), ball(q, (2.35, 1.05, 0), (1.85, 1.6, 1.7)), ball(p, (0, .7, -.1), (1.9, 1.2, 1.7)), k=.7)

    def gape(p):
        return np.max([np.abs(p[:, 0]) - 1.45, np.abs(p[:, 1] - .18 + .10 * np.abs(p[:, 0])) - .62, p[:, 2] + .7], 0)
    hollow = lambda p: np.maximum(skull(p), -np.maximum(gape(p), -1.05 - p[:, 2]))  # noqa: E731
    b.bone('head', (0, .2, 0), 'body', Part((-5, -2, -3), (5, 5, 3)).add(SKIN, hollow, lambda p: .03 * np.sin(p[:, 0] * 1.7 + 2)).add(VOID, lambda p: np.maximum(hollow(p), gape(p) - .05), -.1)
           .add(TOOTH, lambda p: np.where(np.abs((np.abs(p[:, 0]) + .6) % 1.2 - .6) < .42, np.max([np.abs(p[:, 0]) - 1.7, np.abs(p[:, 1] - .6) - .6, np.abs(p[:, 2] + 1.5) - .36], 0), 9.)))
    b.bone('jaw', (0, .1, -.5), 'head', Part((-3, -2, -3), (3, 1, 2)).add(SKIN, lambda p: np.max([ball(p, (0, -.35, -.35), (1.8, .75, 1.35)), p[:, 1] + .05], 0), .02))
    b.both('eye_#', (2.5, 1.55, -1.35), 'head', lambda: eye(.95, .25, -.2))
    b.both('leg_#_1', (1.35, -1.0, -.2), 'body', lambda: limb([(.2, .2, 0), (1.3, -1.3, -.3), (.6, -2.0, -1.5), (.2, -1.7, -1.7)], [.42, .36, .36, .5]))
    b.both('leg_#_2', (1.0, -3.2, 0), 'body', lambda: limb([(.2, .2, 0), (1.9, .1, -.9), (1.2, -1.9, -.2), (1.6, -2.1, -1.1)], [.6, .5, .36, .42]))
    b.both('wing_#', (1.0, -.4, 1.2), 'body', lambda: wing(7.0, 5, .16, -38, 48, .52), (0, -18, 8))
    return b


def waist():
    b = Body()
    b.bone('body', (0, .6, 0), 'root', Part((-3, -2, -3), (3, 4, 3)).add(SKIN, lambda p: join(ball(p, (0, .5, 0), (1.35, 1.3, 1.25)), rod(p, (0, .8, 0), (0, 2.2, -.3), .95, .8), k=.5))
           .add(LINE, lambda p: np.max([rod(p, (0, -1.5, 0), (0, 3, -.3), 1.2, .95), np.abs(p[:, 1] - 1.55) - .16], 0), .1))

    def skull(p):
        q = sym(p)
        return join(ball(p, (0, .5, -.1), (1.55, 1.05, 1.35)), ball(p, (0, 0, -1.1), (.95, .75, .9)), ball(q, (.8, 1.0, .1), (.75, .6, .7)), k=.4)
    b.bone('head', (0, 2.9, -.3), 'body', Part((-3, -2, -3), (3, 3, 3)).add(SKIN, skull, .02).add(LINE, lambda p: np.max([skull(p), np.abs(p[:, 0]) - .75, np.abs(p[:, 1] + .32) - .17, p[:, 2] + 1.2], 0))
           .add(LINE, lambda p: np.max([skull(p), np.abs(np.abs(p[:, 0]) - .4) - .2, -p[:, 1] + .9, np.abs(p[:, 2] - .1) - .6], 0), .15))
    b.both('eye_#', (1.45, 3.45, -.75), 'head', lambda: eye(1.0, .42), (0, -24, 0))

    def belly(p):
        return join(ball(p, (0, -2.3, .7), (2.3, 2.6, 2.2)), ball(p, (0, -3.9, 1.0), (1.0, .8, .9)), k=.5)

    def spots(p):
        q = sym(p)
        return np.maximum(belly(p), np.min([np.hypot(q[:, 0] - .62, p[:, 1] + y) for y in (1.3, 2.1, 2.9)], 0) - .24)
    b.bone('tail_1', (0, .2, .1), 'body', Part((-3, -6, -3), (3, 1, 4)).add(SKIN, belly, -.04).add(PALE, lambda p: np.maximum(belly(p), ball(p, (0, -2.2, -.9), (1.7, 2.0, 2.0)))).add(LINE, spots).add(LINE, lambda p: np.maximum(belly(p), -p[:, 1] - .5), .1), (-8, 0, 0))
    b.both('leg_#_1', (1.0, .9, -.5), 'body', lambda: limb([(.1, .1, 0), (1.4, -.5, -.9), (1.1, -2.2, -1.1), (1.4, -2.4, -1.5)], [.34, .30, .28, .36], -.12))
    b.both('leg_#_2', (1.1, .4, .2), 'body', lambda: limb([(.1, .1, 0), (1.9, -.9, 0), (1.5, -2.9, -.1), (1.9, -3.1, -.5)], [.34, .30, .28, .36], -.12))
    b.both('wing_#', (.8, 1.4, .9), 'body', lambda: wing(7.2, 4, .42, -34, 40, .55), (0, -18, 10))
    return b


def grub():
    b = Body()

    def rings(a, c, n, r0, r1):
        """Fat rings from {a} to {c}."""
        a, c = np.array(a, float), np.array(c, float)
        at = [a + (c - a) * (i + .5) / n for i in range(n)]
        rs = [r0 + (r1 - r0) * i / max(1, n - 1) for i in range(n)]
        d = (c - a) / np.linalg.norm(c - a)

        def form(p):
            return np.min([ball(p, m, r) for m, r in zip(at, rs)] + [rod(p, a, c, r0 * .86, r1 * .86)], 0)

        def line(p):
            t = (p - a) @ d / (np.linalg.norm(c - a) / n)
            return np.where(np.abs(t - np.round(t)) < .17, form(p) - .25, 9.0)
        return form, line

    def piece(a, c, n, r0, r1, more=None):
        form, line = rings(a, c, n, r0, r1)
        lo, hi = np.minimum(a, c) - 2.6, np.maximum(a, c) + 2.6
        return Part(lo, hi).add(SKIN, form, .0).add(PALE, lambda p: np.maximum(form(p), p[:, 2] + .6), .0).add(LINE, lambda p: np.maximum(line(p), form(p)))
    b.bone('body', (0, 0, 0), 'root', piece((0, 2.2, -.5), (0, -1.0, 0), 2, 1.5, 1.75))
    b.bone('tail_1', (0, -1.0, 0), 'body', piece((0, .1, 0), (0, -2.6, .7), 2, 1.75, 1.6), (-6, 0, 0))
    b.bone('tail_2', (0, -3.5, .6), 'tail_1', piece((0, .1, 0), (0, -2.0, .9), 2, 1.45, .95), (-10, 0, 0))

    def skull(p):
        return ball(p, (0, .7, -.2), (1.45, 1.35, 1.35))
    b.bone('head', (0, 2.3, -.5), 'body', Part((-3, -2, -3), (3, 4, 3)).add(SKIN, skull, .04).add(LINE, lambda p: np.maximum(skull(p), p[:, 1] + .1), .1)
           .add(VOID, lambda p: np.max([skull(p), np.abs(p[:, 0]) - 1.0, np.abs(p[:, 1] - .42) - .42, p[:, 2] + .6], 0))
           .add(TOOTH, lambda p: np.where((np.abs(p[:, 0]) + .0) % .8 < .5, np.max([skull(p), np.abs(p[:, 0]) - 1.0, np.abs(p[:, 1] - .4) - .25, p[:, 2] + .6], 0), 9.)))
    b.both('eye_#', (.8, 3.9, -1.35), 'head', lambda: eye(.42, .3))
    b.both('feeler_#', (.5, 4.1, -.6), 'head', lambda: limb([(0, 0, 0), (.4, 1.0, -.2), (1.0, 1.4, -.5)], [.3, .26, .3], .05, LINE))
    for i, (y, z) in enumerate(((1.5, -1.3), (.2, -1.1), (-1.2, -.9))):
        b.both('leg_#_%d' % (i + 1), (1.0, y, z), 'body', lambda: limb([(.1, .1, 0), (1.1, -.5, -.6), (.8, -1.5, -.8)], [.3, .26, .24], 0, LINE))
    b.both('wing_#', (1.1, 1.5, .8), 'body', lambda: wing(5.6, 4, .72, -40, 58, .7, 3, False), (0, -14, 0))
    for k, (seed, rest) in enumerate(((11, (0, 16, 14)), (23, (0, -38, -12)))):
        b.both('blur%d_#' % k, (1.1, 1.5, .8), 'body', lambda: wing(6.0, 5, .80, -44, 62, .7, seed, False), rest)
    return b


def balloon():
    b = Body()
    form = lambda p: ball(p, (0, 0, 0), (2.9, 2.85, 2.8))  # noqa: E731
    lips = lambda p: np.hypot(p[:, 0], p[:, 1] + .2)  # noqa: E731
    b.bone('body', (0, 0, 0), 'root', blob(form, 3.5).add(LINE, lambda p: np.max([form(p), lips(p) - 1.25, p[:, 2] + 1], 0), .2).add(PALE, lambda p: np.max([form(p), ball(p, (-1.3, 1.6, -1.6), (.8, .55, .9))], 0), .2))
    b.bone('eye_left', (0, -.2, -2.15), 'body', eye(.95, .34))
    b.bone('tail_1', (0, -2.5, .6), 'body', limb([(0, .2, 0), (.1, -1.2, .5), (.3, -2.3, .4)], [.62, .36, .3], -.08))
    b.bone('tail_2', (.3, -4.7, 1.0), 'tail_1', limb([(0, .1, 0), (.5, -1.0, -.1), (1.3, -1.3, -.3), (1.7, -.7, -.5)], [.3, .28, .26, .24], -.12))
    b.both('wing_#', (2.4, .9, .7), 'body', lambda: wing(4.0, 3, .5, -48, 44, .7), (0, -14, 12))
    return b


def hog():
    b = Body()
    b.bone('body', (0, 0, .6), 'root', Part((-3, -3, -4), (3, 3, 4)).add(SKIN, lambda p: join(ball(p, (0, 0, .5), (1.9, 1.8, 2.3)), ball(p, (0, .2, -1.1), (1.6, 1.5, 1.4)), k=.7)).add(PALE, lambda p: np.max([ball(p, (0, 0, .4), (1.95, 1.85, 2.4)), p[:, 1] + .9], 0), .02))

    def skull(p):
        q = sym(p)
        return over(join(ball(p, (0, .3, -.5), (1.75, 1.55, 1.5)), ball(p, (0, -.35, -1.5), (1.15, .95, .9)), k=.4), curve(q, [(1.0, 1.4, 0), (1.5, 2.3, .1)], [.6, .25]))

    def gape(p):
        return np.max([skull(p) - .1, np.hypot(p[:, 0] * .75, p[:, 1] + .75) - .68, p[:, 2] + 1.3], 0)
    b.bone('head', (0, .9, -1.2), 'body', Part((-3, -3, -4), (3, 4, 2)).add(SKIN, skull, .02).add(LINE, lambda p: np.maximum(skull(p), np.hypot(sym(p)[:, 0] - .85, p[:, 1] - .65) - .78 + 9 * (p[:, 2] > -.6)), .12).add(VOID, gape))
    b.both('eye_#', (.9, 1.55, -2.75), 'head', lambda: eye(.55, .40))
    b.both('leg_#_1', (1.0, -1.1, -.6), 'body', lambda: limb([(.1, .2, 0), (.35, -1.5, -.2), (.35, -2.6, .1)], [.62, .40, .44]))
    b.both('leg_#_2', (1.1, -1.1, 1.8), 'body', lambda: limb([(.1, .2, 0), (.35, -1.5, .3), (.35, -2.7, 0)], [.70, .40, .44]))
    b.bone('tail_1', (0, .5, 3.2), 'body', limb([(0, 0, 0), (.3, .7, .7), (-.2, 1.1, .9)], [.26, .24, .24]))
    b.both('wing_#', (.8, 1.5, .8), 'body', lambda: wing(5.8, 4, .22, -22, 56, .5), (0, -24, 14))
    return b


def model(kind):
    R.RAMPS = dict(enumerate(COLOURS[kind]))
    b = globals()[kind]()
    FB.sculpt, FB.SIZE, FB.NAME, FB.CELL = (lambda: (b.bones, b.parts)), SIZE, 'fly_head_' + kind, CUBE
    return FB.model()


if __name__ == '__main__':
    from PIL import Image
    sheets, out = [], sys.argv[2] if len(sys.argv) > 1 and sys.argv[1] == '--sheet' else None
    for kind in KINDS:
        m, rgb, used, count = model(kind)
        print(kind, len(m['elements']), 'faces', used, 'rows used')
        if out:
            FB.CELL = .30
            FB.picture(m, rgb, out, [{}], [int(v) for v in sys.argv[3].split(',')] if len(sys.argv) > 3 else (0, -40, -90, 180), zoom=20.0, cell=440)
            sheets.append(Image.open(out).convert('RGB'))
        else:
            f = os.path.join(ASSETS, 'models/bb/fly_head_%s.bbmodel' % kind)
            json.dump(m, open(f, 'w'), separators=(',', ':'))
            rgb.save(os.path.join(ASSETS, 'textures/entity/fly_head_%s.png' % kind), optimize=True)
    if out:
        page = Image.new('RGB', (sheets[0].width, sum(s.height for s in sheets)))
        for i, s in enumerate(sheets):
            page.paste(s, (0, i * s.height))
        page.save(out)
