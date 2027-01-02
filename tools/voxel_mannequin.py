#!/usr/bin/env python3
"""The Mannequin, the curse Nobara nails in the abandoned building (season 1, episode 3), and the dummies it stands among. Sculpted with the
Finger Bearer's tools, in bigger cubes.

From the anime: grey shop dummies, jointed, a seam under the chest and round the waist, balls for knees and elbows; a head like a flattened egg
with no face on it at all; each on a plate, with a rod up the back of one leg. In the one there is a curse, and when it is hurt its head has eyes.
What is under the shell of its head, here, is nothing but those: the show only lets one see that they open.
Run: python3 -B tools/voxel_mannequin.py
     python3 -B tools/voxel_mannequin.py --sheet OUT.png [yaws]      (to look at it without the game; writes nothing else)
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
from voxel_finger_bearer import noise, sym  # noqa: E402
from voxel_fly_head import ramp  # noqa: E402
from voxel_rika import Part, ball, curve, join, rod, step  # noqa: E402

NAME, SIZE, CUBE = 'mannequin', 512, .5
SHELL, SEAM, METAL, FLESH, EYE, IRIS, PUPIL = range(7)
RAMPS = {SHELL: ramp('2c2d31', '94959a', 'c9cacc'), SEAM: ramp('0c0c0e', '35363a', '55565a'), METAL: ramp('1c1e22', '5c6068', '9aa0a8'), FLESH: ramp('0c0410', '34142e', '5c2a4a'),
         EYE: ramp('7a6a50', 'e6dcc0', 'fffaf0'), IRIS: ramp('2a0408', '9a1a1e', 'd84a3c'), PUPIL: ramp('040204', '0e080c', '1c1218')}
# (Where each joint is: from the floor up, out to its left, and back.)
AT = dict(hips=(0, 15.6, 0), waist=(0, 17.6, 0), chest=(0, 20.0, 0), head=(0, 26.6, 0), arm=(3.55, 24.4, .1), forearm=(3.95, 19.3, .15), hand=(4.1, 14.9, -.05),
          thigh=(1.55, 15.0, 0), shin=(1.65, 8.4, 0), foot=(1.7, 1.9, .1))
# (All over it, looking out: which way, and how big.)
EYES = [(np.array(d, float) / np.linalg.norm(d), r) for d, r in (((-.42, .18, -1), .80), ((.50, -.02, -1), .62), ((.02, -.52, -1), .50), ((.34, .62, -1), .56), ((-.40, .85, -.8), .42), ((-1, -.30, -.75), .44), ((1, .42, -.55), .46),
         ((-1, .45, -.1), .42), ((1, -.45, -.3), .36), ((.05, 1, -.25), .40), ((-.5, -.9, -.9), .34))]
EYES = [(0 + 1.38 * x, 2.4 + 2.05 * y, 1.42 * z, r) for (x, y, z), r in EYES]


def old(much=.05):
    """It has stood there for years: blotches, and a crack or two."""
    return lambda p: much * noise(p, .55) + .5 * much * noise(p, 1.7, 2) - .22 * step(.05, .0, np.abs(noise(p, .33, 5))) * (noise(p, .5, 9) > .25)


def shell(form, lo, hi, *seams):
    q = Part(lo, hi).add(SHELL, form, old())
    for s in seams:
        q.add(SEAM, lambda p, s=s: np.maximum(form(p), s(p)))
    return q


def hips():
    def form(p):
        q = sym(p)
        d = join(ball(p, (0, .5, 0), (2.55, 1.6, 1.7)), ball(q, (1.35, -.7, .15), (1.35, 1.5, 1.55)), k=.6)
        return np.maximum(d, p[:, 1] - 1.6)
    # (Cut high on the leg, the way they are.)
    return shell(form, (-3, -3, -3), (3, 2, 3), lambda p: np.abs(p[:, 1] + 1.55 - .95 * np.abs(p[:, 0])) - .2)


def waist():
    form = lambda p: np.maximum(np.sqrt((p[:, 0] / 2.1) ** 2 + (p[:, 2] / 1.4) ** 2) * 1.4 - 1.4, np.abs(p[:, 1] - 1.0) - 1.6)  # noqa: E731
    return shell(form, (-3, -1, -2), (3, 3, 2), lambda p: np.abs(p[:, 1] - 2.2) - .22, lambda p: p[:, 1] + .1)


def chest():
    def form(p):
        q = sym(p)
        d = join(ball(p, (0, 2.6, .05), (3.0, 2.9, 1.75)), ball(q, (1.35, 2.9, -.55), (1.6, 1.25, 1.35)), rod(q, (0, 4.3, .1), (2.7, 4.4, .1), 1.05, .95), k=.7)
        d = join(d, rod(p, (0, 4.5, .1), (0, 6.3, 0), 1.0, .85), k=.5)
        return np.max([d, -p[:, 1] + .15], 0)
    return shell(form, (-5, -1, -3), (5, 7, 3), lambda p: np.abs(p[:, 1] - 5.55) - .2, lambda p: np.abs(p[:, 1] - 1.55 - .10 * p[:, 0] ** 2 * .6) - .2)


def egg(p):
    """A flattened egg: the front of it nearly a plane, with a ridge down the middle, and nothing else."""
    d = ball(p, (0, 2.5, 0), (2.05, 2.85, 2.25))
    return np.max([d, ball(p, (0, 2.2, .4), (2.6, 3.4, 2.35)) + 0, -p[:, 2] - 2.1 + .22 * np.abs(p[:, 0]), -p[:, 1] - .1], 0)


def half(m):
    return shell(lambda p: np.max([egg(p), -ball(p, (0, 2.45, 0), (1.5, 2.2, 1.55)), -m * p[:, 0]], 0), (-3, -1, -3), (3, 6, 3))


def inside():
    d = lambda p: ball(p, (0, 2.4, 0), (1.5, 2.2, 1.55)) + .12 * np.sin(p[:, 0] * 3.1) * np.sin(p[:, 1] * 2.7)  # noqa: E731
    return Part((-3, -1, -3), (3, 6, 3)).add(FLESH, d, lambda p: .12 * np.sin(p[:, 1] * 3 + p[:, 0] * 2))


def eye(r):
    b = lambda p: ball(p, (0, 0, 0), r)  # noqa: E731
    ring = lambda k: (lambda p: np.max([b(p), np.hypot(p[:, 0] + .125, p[:, 1] + .125) - k, p[:, 2] + r * .3], 0))  # noqa: E731
    return Part((-2,) * 3, (2,) * 3).add(EYE, b, .1).add(IRIS, ring(r * .62)).add(PUPIL, ring(max(.2, r * .3)))


def upper(L, r0, r1, ball_at=True):
    """A piece of a limb: a ball to turn on, and a tapering shaft."""
    def form(p):
        d = rod(p, (0, -.7, 0), (0, -L + .8, 0), r0, r1)
        return np.minimum(d, ball(p, (0, 0, 0), r0 * .98)) if ball_at else d
    return shell(form, (-2, -L - .5, -2), (2, 2, 2), lambda p: np.abs(p[:, 1] + .62) - .2)


def calf(L):
    def form(p):
        return np.minimum(join(rod(p, (0, -.7, 0), (0, -L + .6, .05), 1.1, .62), ball(p, (0, -2.2, .4), (1.05, 1.9, 1.05)), k=.5), ball(p, (0, 0, -.05), 1.08))
    return shell(form, (-2, -L - .5, -2), (2, 2, 2), lambda p: np.abs(p[:, 1] + .9) - .2)


def hand():
    """A hand of theirs: four fingers that are one piece, hardly bent, and a thumb."""
    def form(p):
        palm = rod(p, (0, 0, 0), (0, -1.3, -.15), .55, .72, ((1, 0, 0), .62))
        return np.min([palm, *(rod(p, (.05 * z, -1.4, z), (-.1, -3.3 + .35 * abs(z + .1), z * 1.05 - .35), .27, .2) for z in (-.68, -.22, .24, .68)), rod(p, (-.1, -.6, -.6), (-.3, -1.9, -1.15), .28, .2)], 0)
    return shell(form, (-2, -4, -2), (2, 1, 2), lambda p: np.abs(p[:, 1] + .1) - .2)


def foot():
    form = lambda p: np.maximum(join(rod(p, (0, 0, 0), (0, -1.0, 0), .62, .7), rod(p, (0, -1.05, .5), (0, -1.25, -2.3), .72, .55, ((0, 1, 0), .75)), k=.5), -p[:, 1] - 1.55)  # noqa: E731
    return shell(form, (-2, -2, -4), (2, 1, 2), lambda p: np.abs(p[:, 1] - .05) - .2)


def stand():
    plate = lambda p: np.max([np.abs(p[:, 0]) - 4.2, np.abs(p[:, 2] + .2) - 3.4, np.abs(p[:, 1] - .15) - .2], 0)  # noqa: E731
    return Part((-5, -.5, -4), (5, 9, 4)).add(METAL, plate).add(METAL, lambda p: curve(p, [(-1.65, .2, 2.2), (-1.65, 7.0, 2.2), (-1.65, 7.2, 1.0)], [.26, .26, .26]), .1)


def sculpt():
    bones, parts = {'root': ((0, 0, 0), (0, 0, 0), None)}, {}

    def bone(n, at, up, part=None):
        bones[n] = (tuple(float(v) for v in at), (0, 0, 0), up)
        if part is not None:
            part.cell = .25 if n.startswith('eye') else CUBE
            parts[n] = (part, np.eye(3), np.array(at, float))
    bone('stand', (0, 0, 0), 'root', stand())
    bone('hips', AT['hips'], 'root', hips())
    bone('waist', AT['waist'], 'hips', waist())
    bone('chest', AT['chest'], 'waist', chest())
    h = np.array(AT['head'])
    bone('head', h, 'chest', inside())
    bone('mask_left', h, 'head', half(1))
    bone('mask_right', h, 'head', half(-1))
    for i, (x, y, z, r) in enumerate(EYES):
        bone('eye_%d' % (i + 1), h + (x, y, z), 'head', eye(r))
    for s, m in (('left', 1), ('right', -1)):
        put = (lambda q: q) if m > 0 else FB._mirror
        at = {k: np.array(v) * (m, 1, 1) for k, v in AT.items()}
        L = lambda a, b: AT[a][1] - AT[b][1]  # noqa: E731
        bone('arm_' + s, at['arm'], 'chest', put(upper(L('arm', 'forearm'), 1.0, .72)))
        bone('forearm_' + s, at['forearm'], 'arm_' + s, put(upper(L('forearm', 'hand'), .82, .52)))
        bone('hand_' + s, at['hand'], 'forearm_' + s, put(hand()))
        bone('thigh_' + s, at['thigh'], 'hips', put(upper(L('thigh', 'shin'), 1.42, .98)))
        bone('shin_' + s, at['shin'], 'thigh_' + s, put(calf(L('shin', 'foot'))))
        bone('foot_' + s, at['foot'], 'shin_' + s, put(foot()))
    return bones, parts


def model():
    R.RAMPS = RAMPS
    FB.sculpt, FB.SIZE, FB.NAME, FB.CELL = sculpt, SIZE, NAME, CUBE
    return FB.model()


if __name__ == '__main__':
    m, rgb, used, count = model()
    print(len(m['elements']), 'faces', used, 'rows used', count)
    if len(sys.argv) > 1 and sys.argv[1] == '--sheet':
        none = {'scale': (.001,) * 3}
        bare = {'head': {'scale': (1.25,) * 3}, 'mask_left': none, 'mask_right': none, 'stand': none, 'chest': {'rot': (12, 0, 0)}, 'arm_left': {'rot': (-80, 0, 0)}, 'arm_right': {'rot': (-35, 0, 20)}, 'forearm_right': {'rot': (-60, 0, 0)}}
        FB.CELL = .36
        FB.picture(m, rgb, sys.argv[2], [{}, bare], [int(v) for v in sys.argv[3].split(',')] if len(sys.argv) > 3 else (0, -40, -90, 180), zoom=38.0, cell=560)
    else:
        f = os.path.join(ASSETS, 'models/bb/%s.bbmodel' % NAME)
        json.dump(m, open(f, 'w'), separators=(',', ':'))
        rgb.save(os.path.join(ASSETS, 'textures/entity/%s.png' % NAME), optimize=True)
        print(os.path.getsize(f), 'bytes')
