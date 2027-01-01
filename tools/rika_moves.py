#!/usr/bin/env python3
"""Rika's attacks, and what she does when she is bored of waiting, each thrown and paid for with her whole body.

    python3 -B tools/rika_moves.py                          # writes animations/rika/<her attacks, her restless moments>.json
    python3 -B tools/rika_moves.py --sheet OUT.png CLIP [t,t,..]   # draws one over time, with who she hits, without the game

Each clip is a few whole poses with a time each. A blow starts in her hips and runs out through chest and arm to the fist, which
lands exactly on the server's hit (the times are RikaSmashAbility's and its fellows'); her hair and tail hear of it later. Where a
hand has to be somewhere (on the ground, round a leg, in a face) the pose says where, and the arm is worked out from there.
"""
import json
import math
import os
import sys

import numpy as np
from scipy.optimize import least_squares

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rika_motion as motion  # noqa: E402
from gen_rika_anims import LOOP, P, ROOT, alive, ease, stance  # noqa: E402

WHO = 'tools/rika_moves.py'
ASSETS = os.path.join(ROOT, '..', '..')
SRC = json.load(open(os.path.join(ASSETS, 'models', 'bb', 'rika.bbmodel')))
BONES = {}      # name: (pivot, the bone it hangs on), parents first


def _bones(g, up=None):
    BONES[g['name']] = (np.array(g['origin'], float), up)
    for c in g['children']:
        if isinstance(c, dict):
            _bones(c, g['name'])


for _g in SRC['outliner']:
    _bones(_g)


def rotation(r):
    # (An animation's x and y turn the other way round from the model's: client/model/BbModel.)
    x, y, z = math.radians(-r[0]), math.radians(-r[1]), math.radians(r[2])
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cy * cz, sx * sy * cz - cx * sz, cx * sy * cz + sx * sz], [cy * sz, sx * sy * sz + cx * cz, cx * sy * sz - sx * cz], [-sy, sx * cy, cx * cy]])


def joint(pose, b):
    """(client/render/RikaRenderer.joint: the ends of her fingers close with the rest of them.)"""
    s, i = b.split('_')[0], b[-1]
    if '_knuckle_' in b or '_claw_' in b:
        x = pose.get('%s_finger_%s' % (s, i), {}).get('rot', (0, 0, 0))[0]
        return {'rot': (max(-14, x * (.8 if 'knuckle' in b else .45)), 0, 0)}
    if b.endswith('_thumb_claw'):
        return {'rot': (max(-10, pose.get(s + '_thumb', {}).get('rot', (0, 0, 0))[0] * .6), 0, 0)}
    return {}


def stand(pose, only=None):
    """{bone: (turn and size, shift)}: where each point of the model at rest is in this pose."""
    out = {}
    for b, (o, up) in BONES.items():
        if only and b not in only:
            continue
        c = pose.get(b) or joint(pose, b)
        M = rotation(c['rot']) if 'rot' in c else np.eye(3)
        if 'scale' in c:
            M = M * np.array(c['scale'])
        q = np.array(c.get('pos', (0, 0, 0)), float) * (-1, 1, 1)
        t = o + q - M @ o
        if up:
            U, u = out[up]
            M, t = U @ M, U @ t + u
        out[b] = (M, t)
    return out


def chain(b):
    out = []
    while b:
        out.append(b)
        b = BONES[b][1]
    return set(out)


HAND = np.array([0, .4, -3.0])      # the middle of her fist, from the wrist
CHAINS = {s: chain(s + '_hand') for s in ('right', 'left')}


def reach(pose, side, to, elbow=0, keep=.012, on=False):
    """Turns that arm until the fist is at {to}, bending the pose it already has as little as it can
    ({on}: and going on from it, never round some other way)."""
    names = [side + '_shoulder', side + '_upper_arm', side + '_forearm']
    was = np.concatenate([np.array(pose.get(n, {}).get('rot', (0, 0, 0)), float) for n in names])
    at = BONES[side + '_hand'][0] + HAND
    to = np.array(to, float)
    m = 1 if side == 'right' else -1

    def put(v):
        q = dict(pose)
        for i, n in enumerate(names):
            q[n] = dict(pose.get(n, {}), rot=tuple(v[i * 3:i * 3 + 3]))
        return q

    def off(v):
        M, t = stand(put(v), CHAINS[side])[side + '_hand']
        # (The elbow is a hinge, and the shoulder gives only a little.)
        return np.concatenate([(M @ at + t - to), (v - was) * keep * np.array([5, 5, 5, 1, 1.5, 1.5, 1, 6, 6])])
    lim = np.array([22, 22, 22, 200, 110, 110, 150, 12, 12.])
    best = None
    for x, z, f in ((None, 0, 0),) if on else ((None, 0, 0), (-60, -20, 0), (-100, -20, 40), (-160, -20, 0), (30, -20, 30)):
        v = was.copy()
        if x is not None:
            v[3], v[5], v[6] = x, z * m, f
        got = least_squares(off, np.clip(v, -lim + .1, lim - .1), bounds=(-lim, lim), max_nfev=40)
        if best is None or got.cost < best.cost * .7:
            best = got
    q = put(best.x)
    M, t = stand(q, CHAINS[side])[side + '_hand']
    miss = np.linalg.norm(M @ at + t - to)
    return q, miss


# How much sooner (more than 0) or later than the pose's own time each part gets there, ms.
def lead(b):
    for k, v in (('body', 62), ('spine', 50), ('chest', 38), ('neck', 6), ('head', -6), ('jaw', 0), ('shoulder', 30), ('upper_arm', 20), ('forearm', 6), ('hand', 0), ('finger', -4), ('thumb', -4)):
        if k in b:
            return v
    if 'crest' in b:
        return -70 - 10 * int(b[-1])
    if 'strand' in b:
        return -95 - 34 * int(b[-1]) - 6 * int(b[-3])
    if b.startswith('tail_'):
        return -10 - 24 * int(b[5:])
    return 0


def pose(right=None, left=None, big=None, name='', after=None, **k):
    p = P(**k)
    if after:
        # Her right arm goes on from where that pose had it.
        for b in ('right_shoulder', 'right_upper_arm', 'right_forearm'):
            p.setdefault(b, {})['rot'] = after[b]['rot']
    for s, to in (('right', right), ('left', left)):
        if to is not None:
            p, miss = reach(p, s, to, on=after is not None and s == 'right')
            if miss > 1.5:
                print('   %s: her %s hand falls %.1f px short of %s' % (name, s, miss, to))
    for s, v in (big or {}).items():
        p.setdefault(s + '_hand', {})['scale'] = (v, v, v)
    return p


DONE = {}
CALM = 60       # ms round a blow in which everything that lands it is where it was put


def whole(name):
    """The clip worked out from end to end: {bone: {channel: value at each STEP}}."""
    if name in DONE:
        return DONE[name]
    duration, keys, marks, shake, _ = BUILT[name]
    t = np.arange(0, duration + motion.STEP, motion.STEP, float)
    t[-1] = duration
    hits = [m for m, v in marks.items() if v in ('contact', 'blow', 'second impact', 'reach') or v.startswith('slam')]
    far = np.min([np.abs(t - m) for m in hits] or [t * 0 + 1e4], 0)
    loose = motion.smooth(CALM * .4, 190, far)
    ends = motion.smooth(0, 160, t) * motion.smooth(0, 260, duration - t)
    chans = {}
    for _, p, _ in keys:
        for b, c in p.items():
            chans.setdefault(b, set()).update(c)
    for b in BONES:
        if motion.give(b) and '_hand' in b:
            chans.setdefault(b, set()).add('rot')
    out = {}
    for b, chs in chans.items():
        for ch in chs:
            zero = (1, 1, 1) if ch == 'scale' else (0, 0, 0)
            # The hips go first and the fist last; nearer a blow they close up, and all of it is in that.
            when = np.clip(t + lead(b) * (.9 + 1.0 * loose) * ends, 0, duration)
            out.setdefault(b, {})[ch] = motion.curve([(k, p.get(b, {}).get(ch, zero), e) for k, p, e in keys], when)
    for a, z, much in shake:
        k = np.where((t > a) & (t < z), np.sin(np.pi * np.clip((t - a) / (z - a), 0, 1)) ** .5, 0) * much
        for b, m, f in (('head', 1, .19), ('chest', .4, .15), ('right_upper_arm', .5, .163), ('left_upper_arm', .5, .177), ('jaw', .6, .23)):
            r = out.setdefault(b, {}).setdefault('rot', np.zeros((len(t), 3)))
            r[:, 0] += k * m * np.sin(t * f)
            r[:, 1] += k * m * .6 * np.sin(t * f * .7 + 1)
    if name in WAITING:
        still = stance()
        # (Taken up from a different part of the idle for each: it only has to go on, not to match.)
        for i, w in enumerate(t):
            for b, c in alive((w + 3000) % LOOP).items():
                for ch, v in c.items():
                    r = out.setdefault(b, {}).setdefault(ch, np.zeros((len(t), 3)))
                    r[i] += .6 * (np.array(v) - still.get(b, {}).get(ch, (0, 0, 0)))
    pinned = [at_step(out, i) for i in range(len(t))] if name == 'rika_beam' else None
    rot = {b: c['rot'] for b, c in out.items() if 'rot' in c}
    free = {None: ends}
    for b in rot:
        if 'arm' in b or '_hand' in b:
            # (Hands that are on the ground or round something stay there.)
            free[b] = ends * loose * (.35 if name in ('rika_beam', 'rika_idle_peer', 'rika_idle_stretch') else .8)
    motion.loosen(rot, {b: u for b, (_, u) in BONES.items()}, t, free)
    for b, r in rot.items():
        out[b]['rot'] = r
    if '_air' not in name:
        for side in ('right', 'left'):
            off_floor(out, keys, side, t)
    if name == 'rika_beam':
        # Her mouth is where the beam comes from, whatever the rest of her does.
        k = motion.smooth(900, 1100, t) * (1 - motion.smooth(4500, 4700, t))
        for i in np.flatnonzero(k > 0):
            d = (mouth(pinned[i]) - mouth(at_step(out, i))) * k[i]
            out['body']['pos'][i] += (-d[0], d[1], d[2])
    elif name not in WAITING:
        give_way(out, t, hits, ends)
    DONE[name] = (t, out)
    return DONE[name]


def off_floor(out, keys, side, t):
    """A hand that swings through the floor is lifted over it; one that is meant to hit it, still does."""
    floor = min([-3] + [hand_height(p, side) - 1 for _, p, _ in keys])
    for _ in range(4):
        deep = np.array([max(0, floor - hand_height(at_step(out, i), side)) for i in range(len(t))])
        if deep.max() < .5:
            return
        # (Bent at the elbow, and taken up and put down again gently.)
        w = np.hanning(19)
        bump = np.array([max(deep[max(0, i - 7):i + 8]) for i in range(len(t))])
        bump = np.convolve(np.pad(bump, 9, 'edge'), w / w.sum(), 'valid')
        out[side + '_forearm']['rot'][:, 0] -= np.minimum(40, 2.6 * bump)


def hand_height(p, side):
    M, o = stand(p, CHAINS[side])[side + '_hand']
    return min((M @ (BONES[side + '_hand'][0] + HAND + (0, 0, z)) + o)[1] for z in (0, -5))


def at_step(out, i):
    return {b: {ch: tuple(v[i]) for ch, v in c.items()} for b, c in out.items()}


def give_way(out, t, hits, ends):
    """Arms drawn long behind fast fists; and all of her pressed down by what she hits, and up again."""
    for s in ('right', 'left'):
        at = []
        for i in range(len(t)):
            M, o = stand(at_step(out, i), CHAINS[s])[s + '_hand']
            at.append(M @ (BONES[s + '_hand'][0] + HAND) + o)
        v = np.linalg.norm(np.gradient(np.array(at), t, axis=0), axis=1)
        v = np.convolve(np.pad(v, 3, 'edge'), np.ones(7) / 7, 'valid')
        k = .20 * np.tanh(v / .9) * ends
        for h in hits:
            k *= np.where(t >= h, 1 - .8 * np.exp(-(t - h) / 70), 1)
        k = k[:, None]
        for b, e in ((s + '_forearm', np.concatenate([1 - .4 * k, 1 + k, 1 - .4 * k], 1)), (s + '_hand', np.concatenate([1 / (1 - .4 * k), 1 / (1 + k), 1 / (1 - .4 * k)], 1))):
            out.setdefault(b, {})['scale'] = out.get(b, {}).get('scale', 1) * e
    q = np.zeros(len(t))
    for h in hits:
        w = np.maximum(0, t - h)
        q += np.where(t > h, np.sin(np.minimum(w / 45, 1) * np.pi / 2) * np.exp(-w / 110) * np.cos(w / 62), 0) * (.085 if len(hits) < 5 else .05)
    q = (q * ends)[:, None]
    out.setdefault('body', {})['scale'] = out.get('body', {}).get('scale', 1) * np.concatenate([1 + .55 * q, 1 - q, 1 + .55 * q], 1)


BUILT, WAITING = {}, set()


def clip(name, duration, keys, marks, shake=(), **meta):
    BUILT[name] = (duration, keys, marks, shake, meta)


def write(name):
    duration, keys, marks, shake, meta = BUILT[name]
    # Fine round the blows, coarser where she only moves.
    times = {0, duration} | set(marks)
    for t in range(0, duration, 20):
        near = any(-160 <= t - m <= 180 for m in marks)
        if near or t % 40 == 0:
            times.add(t)
    old = json.load(open(os.path.join(ROOT, name + '.json')))
    d = {'name': name, 'rig': 'rika', 'reference': old.get('reference', ''), 'duration': duration, 'blendIn': 60, 'blendOut': 250, 'priority': 'SPECIAL', **meta, 'authored': WHO, 'keys': []}
    for t in sorted(times):
        k = {'t': t}
        if t in marks:
            k['marker'] = marks[t]
        k['bones'] = {b: {**{c: [round(x, 3 if c == 'scale' else 1) for x in v] for c, v in ch.items()}, 'ease': 'LINEAR'} for b, ch in moving(name, t).items()}
        d['keys'].append(k)
    with open(os.path.join(ROOT, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')
    print(name, len(d['keys']), 'keys')


REST = stance()


def curl(root, tip):
    """Her tail bent (x, y) a joint at the hips, changing toward the end."""
    return {'tail_%d' % i: (root[0] + (tip[0] - root[0]) * i / 11, root[1] + (tip[1] - root[1]) * i / 11, 0) for i in range(12)}


def smash(name, air):
    # Over them (in the air, right above); one fist, grown to the size of a man. The hit is at 700 ms.
    hit = (-2, -4, -34) if not air else (-2, -12, -15)
    down = dict(at=(0, -15, -14) if not air else (0, -15, -1), body=(30, -22, 4), spine=(14, -8, 0), chest=(12, -8, 0), neck=(-12, 6, 0), head=(-14, 18, 0))
    coil = pose(name=name, at=(2, -6, 5), body=(15, 14, -4), spine=(8, 6, 0), chest=(6, 6, 0), neck=(-6, -8, 0), head=(-10, -12, 6), jaw=(4, 0, 0), arms=(22, 0, -14), fores=(-26, 0, 0), claws=26, crests=8, **curl((3, 4), (6, 8)))
    up = pose(name=name, at=(3, 9, 9), body=(-24, 30, 6), spine=(-13, 10, 0), chest=(-15, 12, 0), neck=(10, -16, 0), head=(22, -28, 8), jaw=(26, 0, 0), right=(-17, 80, 15), left=(15, 52, -20), claws=44, left_claw=-60, big={'right': 1.6}, crests=-10, **curl((-4, 5), (9, 14)))
    top = pose(name=name, at=(4, 12, 11), body=(-29, 36, 8), spine=(-15, 12, 0), chest=(-18, 14, 0), neck=(12, -18, 0), head=(26, -34, 10), jaw=(38, 0, 0), right=(-15, 82, 24), left=(17, 54, -18), claws=48, left_claw=-66, big={'right': 1.75}, crests=-14, **curl((-6, 6), (12, 18)))
    land = pose(name=name, **down, jaw=(44, 0, 0), right=hit, left_upper_arm=(46, 0, 34), left_forearm=(20, 0, 0), claws=52, left_claw=-80, big={'right': 1.85}, crests=26, **curl((9, -5), (-7, -14)))
    dig = pose(name=name, **{**down, 'body': (36, -28, 5), 'at': tuple(np.add(down['at'], (0, -2.5, -1.5)))}, jaw=(34, 0, 0), right=np.add(hit, (0, -2, -1)), left_upper_arm=(52, 0, 40), left_forearm=(14, 0, 0), claws=52, left_claw=-80, big={'right': 1.8}, crests=34, **curl((13, -7), (-10, -18)))
    kick = pose(name=name, at=(0, -4, -5), body=(16, -16, 3), spine=(6, -6, 0), chest=(4, -5, 0), neck=(-6, 6, 0), head=(-14, 12, -6), jaw=(18, 0, 0), right=(-10, 14, -29), left_upper_arm=(14, 0, 20), left_forearm=(4, 0, 0), claws=30, left_claw=-30, big={'right': 1.4}, crests=12, **curl((2, -3), (4, -6)))
    clip(name, 1300, [(0, REST, 'io'), (170, coil, 'io'), (450, up, 'io'), (560, top, 'out'), (700, land, 'in'), (800, dig, 'out'), (1010, kick, 'io'), (1300, REST, 'io')], {500: 'raised', 700: 'contact'}, shake=[(690, 900, 3)])


def downslam(name, air):
    # Both fists together, from over her head: 500 ms. On the ground she leans on them, then drives them in again at 1000.
    y = -2 if not air else 6
    spot = lambda dy, dz=0: dict(right=(-3.0, y + dy, -32 + dz), left=(3.0, y + dy, -32 + dz))  # noqa: E731
    coil = pose(name=name, at=(0, -7, 3), body=(20, 0, 0), spine=(8, 0, 0), chest=(8, 0, 0), neck=(-8, 0, 0), head=(-14, 0, 0), jaw=(4, 0, 0), arms=(18, 0, -6), fores=(-22, 0, 0), claws=30, crests=10, **curl((4, 0), (7, 0)))
    up = pose(name=name, at=(0, 11, 10), body=(-26, 0, 0), spine=(-14, 0, 0), chest=(-16, 0, 0), neck=(12, 0, 0), head=(26, 0, 0), jaw=(32, 0, 0), right=(-3.2, 82, 14), left=(3.2, 82, 14), claws=46, big={'right': 1.25, 'left': 1.25}, crests=-12, **curl((-5, 0), (12, 0)))
    top = pose(name=name, at=(0, 13, 12), body=(-31, 0, 0), spine=(-16, 0, 0), chest=(-19, 0, 0), neck=(13, 0, 0), head=(30, 0, 0), jaw=(42, 0, 0), right=(-3.2, 81, 24), left=(3.2, 81, 24), claws=48, big={'right': 1.35, 'left': 1.35}, crests=-16, **curl((-7, 0), (15, 0)))
    land = pose(name=name, at=(0, -11, -13), body=(37, 0, 0), spine=(16, 0, 0), chest=(15, 0, 0), neck=(-16, 0, 0), head=(-20, 0, 0), jaw=(40, 0, 0), **spot(0), claws=50, big={'right': 1.4, 'left': 1.4}, crests=28, **curl((10, 0), (-9, 0)))
    dig = pose(name=name, at=(0, -11.5, -11), body=(39, 0, 0), spine=(18, 0, 0), chest=(16, 0, 0), neck=(-18, 0, 0), head=(-20, 0, 0), jaw=(30, 0, 0), **spot(-2), claws=50, big={'right': 1.4, 'left': 1.4}, crests=36, **curl((14, 0), (-12, 0)))
    calm = pose(name=name, at=(0, -3, -4), body=(15, 0, 0), spine=(6, 0, 0), chest=(4, 0, 0), neck=(-6, 0, 0), head=(-12, 0, 8), jaw=(18, 0, 0), right=(-11, 18, -28), left=(11, 18, -28), claws=16, crests=10, **curl((2, 2), (4, 6)))
    if air:
        return clip(name, 1200, [(0, REST, 'io'), (130, coil, 'io'), (330, up, 'io'), (400, top, 'out'), (500, land, 'in'), (610, dig, 'out'), (850, calm, 'io'), (1200, REST, 'io')], {380: 'raised', 500: 'contact'}, shake=[(490, 700, 3)])
    grind = pose(name=name, at=(0, -7, -13), body=(41, 5, 4), spine=(18, 0, 0), chest=(20, 0, 0), neck=(-20, 0, 0), head=(-30, 0, 16), jaw=(12, 0, 0), **spot(-2), claws=50, big={'right': 1.4, 'left': 1.4}, crests=16, **curl((6, 6), (-3, 10)))
    lift = pose(name=name, at=(0, 3, -9), body=(22, -4, -3), spine=(6, 0, 0), chest=(2, 0, 0), neck=(-4, 0, 0), head=(6, 0, -10), jaw=(30, 0, 0), **spot(1), claws=50, big={'right': 1.45, 'left': 1.45}, crests=-6, **curl((-3, -4), (8, -8)))
    drive = pose(name=name, at=(0, -13, -12), body=(43, 0, 0), spine=(20, 0, 0), chest=(18, 0, 0), neck=(-20, 0, 0), head=(-22, 0, 0), jaw=(46, 0, 0), **spot(-4), claws=52, big={'right': 1.55, 'left': 1.55}, crests=40, **curl((14, 0), (-14, 0)))
    clip(name, 1500, [(0, REST, 'io'), (130, coil, 'io'), (330, up, 'io'), (400, top, 'out'), (500, land, 'in'), (590, dig, 'out'), (740, grind, 'io'), (890, lift, 'io'), (1000, drive, 'in'), (1090, drive, 'linear'), (1260, calm, 'io'), (1500, REST, 'io')],
         {380: 'raised', 500: 'contact', 950: 'pressing', 1000: 'second impact'}, shake=[(490, 640, 3), (640, 900, 1.6), (990, 1180, 3.5)])


def haymaker():
    # Everything she has, from a long way back: 1100 ms.
    n = 'rika_haymaker'
    look = pose(name=n, at=(0, -3, 2), body=(8, 18, 0), spine=(4, 6, 0), chest=(2, 6, 0), neck=(0, -8, 0), head=(-4, -18, 10), jaw=(6, 0, 0), arms=(10, 0, -12), fores=(-14, 0, 0), claws=20, crests=6, **curl((2, 6), (5, 10)))
    wind = pose(name=n, at=(3, -8, 8), body=(14, 58, -10), spine=(6, 16, 0), chest=(2, 18, 0), neck=(-2, -26, 0), head=(-2, -58, 6), jaw=(14, 0, 0), right=(-15, 26, 36), left_upper_arm=(-62, 0, 10), left_forearm=(10, 0, 0), claws=48, left_claw=-50, big={'right': 1.4}, crests=-8, **curl((2, -10), (6, -16)))
    full = pose(name=n, at=(5, -11, 12), body=(18, 74, -14), spine=(8, 20, 0), chest=(2, 22, 0), neck=(-2, -30, 0), head=(-4, -72, 8), jaw=(30, 0, 0), right=(-8, 22, 46), left_upper_arm=(-74, 0, 16), left_forearm=(16, 0, 0), claws=52, left_claw=-64, big={'right': 1.65}, crests=-14, **curl((4, -13), (8, -20)))
    land = pose(name=n, at=(-1, -7, -18), body=(17, -52, 8), spine=(6, -14, 0), chest=(6, -16, 0), neck=(-6, 20, 0), head=(-6, 50, 0), jaw=(46, 0, 0), right=(-1, 24, -42), left_upper_arm=(58, 0, 40), left_forearm=(-10, 0, 0), claws=54, left_claw=30, big={'right': 1.9}, crests=26, **curl((7, 12), (-4, 18)))
    push = pose(name=n, at=(-1, -7, -23), body=(19, -62, 9), spine=(7, -16, 0), chest=(7, -18, 0), neck=(-6, 22, 0), head=(-4, 58, 0), jaw=(40, 0, 0), right=(1, 24, -46), left_upper_arm=(64, 0, 46), left_forearm=(-10, 0, 0), claws=54, left_claw=30, big={'right': 1.85}, crests=34, **curl((9, 15), (-6, 24)))
    past = pose(name=n, at=(-4, -9, -13), body=(28, -92, 6), spine=(10, -20, 0), chest=(8, -20, 0), neck=(-6, 26, 0), head=(-10, 70, -6), jaw=(20, 0, 0), right=(26, 16, -22), left_upper_arm=(34, 0, 34), left_forearm=(0, 0, 0), claws=36, left_claw=-20, big={'right': 1.35}, crests=14, **curl((3, 12), (4, 20)))
    clip(n, 1800, [(0, REST, 'io'), (190, look, 'io'), (640, wind, 'io'), (960, full, 'out'), (1100, land, 'in'), (1190, push, 'out'), (1400, past, 'io'), (1800, REST, 'io')], {900: 'wound back', 1100: 'contact'}, shake=[(640, 1010, 2.2), (1090, 1300, 3)])


def launch():
    # Two palms in his back: 250 ms. In the air she has him from below, and throws him up.
    n = 'rika_launch'
    low = pose(name=n, at=(0, -9, 6), body=(26, 0, 0), spine=(8, 0, 0), chest=(4, 0, 0), neck=(-10, 0, 0), head=(-16, 0, 0), jaw=(10, 0, 0), right=(-9, 16, -6), left=(9, 16, -6), hands=(-46, 0, 0), claws=-10, crests=10, **curl((8, 0), (12, 0)))
    out = pose(name=n, at=(0, -4, -13), body=(26, 0, 0), spine=(8, 0, 0), chest=(8, 0, 0), neck=(-12, 0, 0), head=(-20, 0, 0), jaw=(44, 0, 0), right=(-6, 26, -44), left=(6, 26, -44), hands=(-62, 0, 0), claws=-24, crests=22, **curl((-3, 0), (-10, 0)))
    held = pose(name=n, at=(0, 0, -16), body=(18, 0, 0), spine=(4, 0, 0), chest=(2, 0, 0), neck=(-8, 0, 0), head=(-18, 0, 0), jaw=(36, 0, 0), right=(-9, 38, -48), left=(9, 38, -48), hands=(-40, 0, 0), claws=-30, crests=32, **curl((-5, 0), (-12, 0)))
    let = pose(name=n, at=(0, 2, -6), body=(2, 0, 0), spine=(-3, 0, 0), chest=(-6, 0, 0), neck=(0, 0, 0), head=(-10, 0, 10), jaw=(22, 0, 0), arms=(-34, 0, -44), fores=(10, 0, 0), claws=-10, crests=12, **curl((2, 3), (5, 6)))
    clip(n, 790, [(0, REST, 'io'), (145, low, 'out'), (250, out, 'in'), (350, held, 'out'), (530, let, 'io'), (790, REST, 'io')], {192: 'behind him', 250: 'contact'}, blendIn=40)
    n = 'rika_launch_air'
    low = pose(name=n, at=(0, -8, 0), body=(20, 0, 0), spine=(10, 0, 0), chest=(8, 0, 0), neck=(-14, 0, 0), head=(-24, 0, 0), jaw=(8, 0, 0), right=(-6, 26, -20), left=(6, 26, -20), hands=(-30, 0, 0), claws=8, crests=8, **curl((8, 0), (14, 0)))
    out = pose(name=n, at=(0, 10, -2), body=(-14, 0, 0), spine=(-10, 0, 0), chest=(-12, 0, 0), neck=(-6, 0, 0), head=(-24, 0, 0), jaw=(46, 0, 0), right=(-7, 86, -14), left=(7, 86, -14), hands=(-50, 0, 0), claws=-26, crests=24, **curl((-4, 0), (-6, 0)))
    held = pose(name=n, at=(0, 15, 0), body=(-22, 0, 0), spine=(-12, 0, 0), chest=(-14, 0, 0), neck=(-6, 0, 0), head=(-26, 0, 0), jaw=(38, 0, 0), right=(-13, 90, -4), left=(13, 90, -4), hands=(-30, 0, 0), claws=-34, crests=32, **curl((-6, 0), (-9, 0)))
    let = pose(name=n, at=(0, 6, 0), body=(-8, 0, 0), spine=(-4, 0, 0), chest=(-6, 0, 0), neck=(0, 0, 0), head=(-14, 0, 10), jaw=(20, 0, 0), arms=(-40, 0, -58), fores=(6, 0, 0), claws=-12, crests=10, **curl((2, 3), (5, 6)))
    clip(n, 790, [(0, REST, 'io'), (145, low, 'out'), (250, out, 'in'), (350, held, 'out'), (530, let, 'io'), (790, REST, 'io')], {192: 'under him', 250: 'contact'}, blendIn=40)


def throw():
    # He is in her right hand from 150 ms, back over her shoulder by 700, and gone at 900.
    n = 'rika_throw'
    grab = pose(name=n, at=(0, -5, -6), body=(20, -16, 0), spine=(8, -6, 0), chest=(6, -6, 0), neck=(-8, 6, 0), head=(-10, 18, 8), jaw=(10, 0, 0), right=(-1, 25, -26), left=(16, 40, -14), claws=44, left_claw=-20, crests=8, **curl((5, 2), (8, 4)))
    lift = pose(name=n, at=(0, 1, -1), body=(2, 2, 0), spine=(0, 2, 0), chest=(-2, 2, 0), neck=(-4, 0, 0), head=(-12, 0, -10), jaw=(18, 0, 0), right=(-6, 46, -29), left=(15, 40, -20), claws=36, left_claw=-20, crests=4, **curl((1, 4), (4, 8)))
    back = pose(name=n, at=(4, 4, 9), body=(-16, 44, -8), spine=(-8, 14, 0), chest=(-10, 16, 0), neck=(4, -22, 0), head=(6, -44, 6), jaw=(24, 0, 0), right=(-14, 62, 20), left=(16, 54, -20), claws=42, left_claw=-54, crests=-8, **curl((-3, -8), (8, -13)))
    far = pose(name=n, at=(5, 3, 13), body=(-22, 56, -11), spine=(-10, 17, 0), chest=(-12, 19, 0), neck=(6, -26, 0), head=(8, -54, 8), jaw=(36, 0, 0), right=(-6, 58, 30), left=(18, 56, -18), claws=46, left_claw=-60, crests=-12, **curl((-4, -11), (11, -17)))
    go = pose(name=n, at=(-1, -4, -18), body=(24, -42, 6), spine=(8, -13, 0), chest=(8, -14, 0), neck=(-8, 18, 0), head=(-14, 40, 0), jaw=(46, 0, 0), right=(-6, 42, -46), after=far, left_upper_arm=(24, 0, 44), left_forearm=(-20, 0, 0), right_claw=-26, left_claw=24, crests=26, **curl((8, 9), (-5, 14)))
    on = pose(name=n, at=(-2, -8, -20), body=(34, -62, 7), spine=(11, -16, 0), chest=(9, -17, 0), neck=(-12, 22, 0), head=(-20, 52, 0), jaw=(38, 0, 0), right=(6, 26, -43), after=go, left_upper_arm=(30, 0, 52), left_forearm=(-20, 0, 0), right_claw=-40, left_claw=20, crests=34, **curl((11, 12), (-7, 20)))
    past = pose(name=n, at=(-3, -6, -9), body=(24, -58, 5), spine=(8, -14, 0), chest=(6, -12, 0), neck=(-8, 18, 0), head=(-14, 46, 10), jaw=(16, 0, 0), right=(8, 14, -28), after=on, left_upper_arm=(22, 0, 22), left_forearm=(0, 0, 0), right_claw=10, left_claw=10, crests=12, **curl((3, 9), (4, 14)))
    clip(n, 1480, [(0, REST, 'io'), (190, grab, 'out'), (400, lift, 'io'), (660, back, 'io'), (790, far, 'out'), (900, go, 'in'), (990, on, 'out'), (1170, past, 'io'), (1480, REST, 'io')], {342: 'pick up', 832: 'wound back', 900: 'contact'})


def slam():
    # By the leg, over her head and into the floor: 400, 850, 1300, 1750 and, with both hands, 2200 ms.
    n = 'rika_slam'
    keys, marks = [(0, pose(name=n, at=(0, -4, -8), body=(18, -10, 0), spine=(8, -4, 0), chest=(6, -4, 0), neck=(-8, 4, 0), head=(-12, 10, 0), jaw=(24, 0, 0), right=(-3, 9, -40), left=(16, 38, -16), claws=50, left_claw=-20, crests=14, **curl((5, 0), (-3, 0))), 'io')], {}
    for i, t in enumerate((400, 850, 1300, 1750, 2200)):
        s, last = 1 if i % 2 == 0 else -1, i == 4
        k = 0 if last else s
        big = 1 + .06 * i + (.15 if last else 0)
        far = dict(left=(4 + k * 3, 78, 12)) if last else dict(left_upper_arm=(-30, 0, 30), left_forearm=(20, 0, 0))
        up = pose(name=n, at=(2 * k, 8 + (5 if last else 0), 5 + (5 if last else 0)), body=(-20 - (9 if last else 0), 24 * k, 5 * k), spine=(-11, 8 * k, 0), chest=(-13, 8 * k, 0), neck=(8, -10 * k, 0), head=(20, -20 * k, 6 * k), jaw=(28 + (14 if last else 0), 0, 0),
                  right=(-4 - 9 * k, 78, 12), **far, claws=50, left_claw=50 if last else -50, big={'right': big, **({'left': big} if last else {})}, crests=-10, **curl((-4, 5 * k), (10, 11 * k)))
        off = dict(left=(4, 1, -38)) if last else dict(left_upper_arm=(38, 0, 36), left_forearm=(10, 0, 0))
        land = dict(at=(0, -10 - (3 if last else 0), -12), body=(32 + (5 if last else 0), -22 * k, -3 * k), spine=(14, -8 * k, 0), chest=(13, -8 * k, 0), neck=(-14, 8 * k, 0), head=(-18, 16 * k, 0), jaw=(40, 0, 0))
        down = pose(name=n, **land, right=(-3 + 3 * k, 1, -38), **off, claws=52, left_claw=52 if last else -60, big={'right': big, **({'left': big} if last else {})}, crests=28, **curl((10, -5 * k), (-9, -11 * k)))
        keys += [(t - 170, up, 'io'), (t, down, 'in'), (t + 70, down, 'linear')]
        marks[t - 200], marks[t] = 'up %d' % (i + 1), 'contact' if i == 0 else 'slam %d' % (i + 1)
    calm = pose(name=n, at=(0, -4, -5), body=(16, 0, 0), spine=(6, 0, 0), chest=(4, 0, 0), neck=(-8, 0, 0), head=(-14, 0, 10), jaw=(20, 0, 0), right=(-11, 16, -28), left=(11, 18, -27), claws=16, crests=10, **curl((2, 2), (4, 6)))
    keys += [(2440, calm, 'io'), (2700, REST, 'io')]
    clip(n, 2700, keys, marks, shake=[(2190, 2420, 4)], blendIn=30)

    n = 'rika_slam_reach'
    back = pose(name=n, at=(1, -5, 8), body=(10, 26, 0), spine=(4, 8, 0), chest=(2, 8, 0), neck=(-4, -12, 0), head=(-6, -22, 8), jaw=(10, 0, 0), right=(-15, 40, 12), left=(14, 42, -22), claws=-20, crests=-6, **curl((-2, -5), (7, -9)))
    out = pose(name=n, at=(0, -8, -16), body=(34, -24, 0), spine=(12, -8, 0), chest=(10, -8, 0), neck=(-16, 10, 0), head=(-20, 20, 0), jaw=(42, 0, 0), right=(-3, 9, -47), left_upper_arm=(40, 0, 30), left_forearm=(6, 0, 0), right_claw=-46, left_claw=-30, crests=24, **curl((-3, 5), (-8, 8)))
    grope = pose(name=n, at=(0, -8, -18), body=(36, -28, 0), spine=(13, -9, 0), chest=(11, -9, 0), neck=(-17, 11, 0), head=(-22, 24, 6), jaw=(34, 0, 0), right=(-3, 7, -49), left_upper_arm=(44, 0, 34), left_forearm=(6, 0, 0), right_claw=-24, left_claw=-20, crests=30, **curl((2, 6), (-4, 9)))
    clip(n, 800, [(0, REST, 'io'), (170, back, 'out'), (400, out, 'in'), (800, grope, 'out')], {400: 'reach'}, motion='transition')


def barrage():
    # Fists, left and right and never the same place: 100 ms and every 140 after; the last one with all of her behind it.
    n = 'rika_barrage'
    spots = [(0, 32), (3, 22), (-4, 38), (1, 28), (4, 19), (-2, 35), (0, 27)]
    keys, marks = [], {}

    def blow(i, x, y, deep=0):
        s, m = ('right', 1) if i % 2 == 0 else ('left', -1)
        o = 'left' if s == 'right' else 'right'
        last = i == 6
        z = -38 - deep - (4 if last else 0)
        return pose(name=n, at=(0, -7, -13 - deep - (4 if last else 0)), body=(20 + (32 - y) * .4, -(30 + (14 if last else 0)) * m, 4 * m), spine=(6, -9 * m, 0), chest=(5, -10 * m, 0), neck=(-8, 12 * m, 0), head=(-10, 32 * m, 0), jaw=(26 + 6 * (i % 3) + (14 if last else 0), 0, 0),
                    **{s: (x, y, z), o: (-m * -15, 34, 8)}, claws=50, big={s: 1.45 if last else 1.2}, crests=10 + (14 if last else 0), **curl((4, 6 * m), (-3, 11 * m)))
    keys.append((0, pose(name=n, at=(1, -4, 2), body=(12, 30, -3), spine=(4, 9, 0), chest=(4, 10, 0), neck=(-6, -12, 0), head=(-8, -30, 0), jaw=(20, 0, 0), right=(-15, 32, 14), left=(9, 34, -28), claws=48, crests=0, **curl((2, -4), (4, -8))), 'linear'))
    for i, (x, y) in enumerate(spots):
        t = 100 + 140 * i
        keys += [(t, blow(i, x, y), 'in' if i in (0, 6) else 'io'), (t + (28 if i < 6 else 70), blow(i, x, y, 1.5 if i < 6 else 3), 'linear')]
        marks[t] = 'contact' if i == 0 else 'blow'
    keys.append((1150, pose(name=n, at=(0, -4, -5), body=(16, -22, 2), spine=(5, -6, 0), chest=(4, -6, 0), neck=(-6, 8, 0), head=(-12, 18, 8), jaw=(20, 0, 0), right=(0, 22, -30), left=(16, 32, -10), claws=24, crests=10, **curl((3, 4), (4, 8))), 'io'))
    clip(n, 1150, keys, marks, shake=[(930, 1080, 3)], blendIn=40)


MOUTH = np.array([0, 43.5, -14.0])


def mouth(p):
    M, t = stand(p, chain('head'))['head']
    return M @ MOUTH + t


def beam():
    # Down behind him by 1100 with it between her claws; three gulps, each dragging her further back; at 2800 it has all gone in, and at
    # 3000 it comes out of her, and shoves. She leans into it until it stops (about 4500), and there is nothing left in her.
    n = 'rika_beam'
    # (Where the beam leaves her is fixed by the server: her mouth is put there.)
    old = {'body': {'rot': (-11.4, 0, 0), 'pos': (0, 15.2, 7.6)}, 'head': {'rot': (-7.6, 0, 0)}}
    there = mouth(old)

    def held(off=(0, 0, 0), cup=None, **k):
        """That pose with her mouth {off} from where the beam starts, and maybe her hands round what is there ({cup}: how far apart, up)."""
        d = there + np.array(off) - mouth(pose(name=n, **k))
        if cup:
            w, up = cup
            k.update(right=(-w, there[1] + up, there[2] - 9), left=(w, there[1] - up, there[2] - 9))
        # (Offsets are right, up, forward of the model's own: x is the other way about.)
        return pose(name=n, at=(-d[0], d[1], d[2]), **k)
    rise = pose(name=n, at=(0, 14, 5), body=(-10, 0, 0), spine=(-8, 0, 0), chest=(-10, 0, 0), neck=(4, 0, 0), head=(14, 0, 0), jaw=(8, 0, 0), arms=(-20, 0, -78), fores=(14, 0, 0), claws=-24, crests=10, **curl((-4, 4), (7, 6)))
    set_ = held(cup=(17, 5), body=(20, 0, 0), spine=(8, 0, 0), chest=(8, 0, 0), neck=(-8, 0, 0), head=(-16, 0, 0), jaw=(22, 0, 0), claws=10, crests=4, **curl((5, -3), (8, -5)))
    keys = [(0, REST, 'io'), (460, rise, 'out'), (1100, set_, 'io')]
    # Each gulp: out over it, then all of her hauled back with it, the claws closing in and turning round it.
    for i, t in enumerate((1240, 1740, 2240)):
        s, g = 1 if i % 2 == 0 else -1, i + 1
        over = held((0, -1, -2 - g), cup=(17 - 2 * i, 6 * s), body=(22 + 2 * g, 4 * s, 0), spine=(11, 2 * s, 0), chest=(10, 0, 0), neck=(-10, 0, 0), head=(-18, -5 * s, 5 * s), jaw=(24 + 5 * g, 0, 0), claws=4, crests=2, **curl((6, 4 * s), (6, 7 * s)))
        haul = held((0, 1.5 * g, 2 + 2 * g), cup=(14 - 2 * i, -7 * s), body=(8 - 6 * g, -5 * s, 2 * s), spine=(-1 - 3 * g, -2 * s, 0), chest=(-5 - 4 * g, 0, 0), neck=(-2, 0, 0), head=(4 + 3 * g, 5 * s, -5 * s), jaw=(38 + 7 * g, 0, 0), claws=26 + 7 * g, crests=12 + 6 * g, **curl((-1 - g, -5 * s), (7 + 2 * g, -9 * s)))
        keys += [(t, over, 'io'), (t + 230, haul, 'out'), (t + 340, haul, 'linear')]
    # Shut on it, thrown right back, arms torn wide.
    rear = held((0, 5, 15), body=(-24, 0, 0), spine=(-15, 0, 0), chest=(-22, 0, 0), neck=(-8, 0, 0), head=(6, 0, 0), jaw=(-6, 0, 0), arms=(6, 0, -98), fores=(-20, 0, 0), claws=56, crests=-16, **curl((-8, 0), (15, 0)))
    brim = held((0, 6, 17), body=(-27, 0, 0), spine=(-16, 0, 0), chest=(-24, 0, 0), neck=(-9, 0, 0), head=(4, 0, 0), jaw=(-8, 0, 0), arms=(12, 0, -104), fores=(-26, 0, 0), claws=60, crests=-20, **curl((-9, 0), (17, 0)))
    brace = lambda lean, tw, jaw, off=(0, 0, 0), arm=0: held(off, body=(lean, tw, 0), spine=(lean * .45, 0, 0), chest=(lean * .3, 0, 0), neck=(-lean * .5, 0, 0), head=(-lean * 1.1 + 2, -tw, tw), jaw=(jaw, 0, 0), arms=(46 + arm, 0, -58 - arm * .5), fores=(-34 - arm, 0, 0), hands=(24, 0, 0), claws=-34, crests=38 + arm, **curl((lean * .38, 2 * tw), (-lean * .4, 3 * tw)))  # noqa: E731
    fire = brace(27, 0, 60)
    # The first of it all but throws her over backwards; she digs in, and is shoved again and again.
    shoved = brace(2, 2, 66, (0, 1, 2), 26)
    keys += [(2720, rear, 'in'), (2850, brim, 'linear'), (3000, fire, 'in'), (3110, shoved, 'out'), (3420, brace(31, -2, 62, arm=6), 'io')]
    for t, lean, tw in ((3560, 17, 3), (3800, 33, -1), (3940, 18, -4), (4180, 35, 1), (4310, 20, 3), (4460, 34, 0)):
        keys.append((t, brace(lean, tw, 60 + (35 - lean) * .4, (0, 0, (35 - lean) * .06), (35 - lean) * .9), 'out' if lean < 25 else 'io'))
    # It stops, and there is nothing for her to lean on: she pitches forward, hangs there, and heaves.
    pitch = pose(name=n, at=(0, 2, -14), body=(40, 3, 0), spine=(18, 0, 0), chest=(15, 0, 0), neck=(10, 0, 0), head=(20, 0, 8), jaw=(34, 0, 0), arms=(-34, 0, -10), fores=(-4, 0, 0), claws=10, crests=-14, **curl((9, 3), (4, 5)))
    hang = pose(name=n, at=(0, -4, -8), body=(34, 2, 0), spine=(17, 0, 0), chest=(16, 0, 0), neck=(12, 0, 0), head=(20, 0, 10), jaw=(26, 0, 0), arms=(-14, 0, -5), fores=(-2, 0, 0), claws=14, crests=-8, **curl((7, 3), (6, 5)))
    heave = pose(name=n, at=(0, 1, -5), body=(24, 2, 0), spine=(9, 0, 0), chest=(2, 0, 0), neck=(4, 0, 0), head=(10, 0, 8), jaw=(44, 0, 0), arms=(-16, 0, -14), fores=(-4, 0, 0), claws=6, crests=4, **curl((4, 2), (6, 5)))
    keys += [(4640, pitch, 'out'), (4860, hang, 'io'), (5180, heave, 'io'), (5480, hang, 'io'), (5950, REST, 'io')]
    clip(n, 5950, keys, {1100: 'in place', 1470: 'gulp', 1970: 'gulp 2', 2470: 'gulp 3', 2800: 'the eye', 3000: 'contact', 4500: 'spent'},
         shake=[(1300, 2700, 1.8), (2700, 2990, 4), (2995, 4470, 4.4)], blendIn=80)
    return there


def restless():
    """The four things she finds to do, over the breathing and swaying she never stops (tools/gen_rika_anims.py)."""
    idle = dict(priority='IDLE', blendIn=300, blendOut=350)
    fingers = lambda s, *v: {'%s_finger_%d' % (s, i + 1): (x, 0, 0) for i, x in enumerate(v)}  # noqa: E731

    # Down on one hand and right up to it, head on its side like a bird's: the other side, all at once. What are you?
    n = 'rika_idle_peer'
    back = pose(name=n, at=(0, 2, 5), body=(-3, -8, 0), spine=(-3, 0, 0), chest=(-4, 0, 0), neck=(2, 0, 0), head=(4, 10, -8), jaw=(-6, 0, 0), arms=(0, 0, -22), fores=(-16, 0, 0), claws=-14, crests=14, **curl((-2, 0), (5, 6)))
    down = pose(name=n, at=(-3, -15, -15), body=(37, 10, 6), spine=(13, 4, 0), chest=(8, 0, 0), neck=(-12, 0, 0), head=(-34, -8, 34), jaw=(4, 0, 0), right=(-17, 2, -36), left=(13, 27, -44), right_claw=-24, left_claw=14, crests=8, **curl((-6, 8), (-11, 16)))
    near = pose(name=n, at=(-1, -17, -22), body=(41, 4, 2), spine=(14, 2, 0), chest=(9, 0, 0), neck=(-14, 0, 0), head=(-38, -4, 40), jaw=(10, 0, 0), right=(-17, 2, -40), left=(9, 30, -52), right_claw=-28, left_claw=-20, crests=10, **curl((-7, 5), (-13, 20)))
    flip = pose(name=n, at=(1, -16, -21), body=(39, -5, -4), spine=(14, -2, 0), chest=(9, 0, 0), neck=(-14, 0, 0), head=(-36, 8, -42), jaw=(16, 0, 0), right=(-17, 2, -40), left=(12, 33, -46), right_claw=-28, left_claw=22, crests=24, **curl((-7, -6), (-12, -20)))
    grin = pose(name=n, at=(1, -17, -24), body=(41, -5, -4), spine=(14, -2, 0), chest=(9, 0, 0), neck=(-15, 0, 0), head=(-42, 8, -46), jaw=(40, 0, 0), right=(-17, 2, -40), left=(12, 32, -48), right_claw=30, left_claw=36, crests=32, **curl((-8, -8), (-14, -24)))
    clip(n, 3800, [(0, REST, 'io'), (330, back, 'io'), (820, down, 'io'), (1650, near, 'io'), (1790, flip, 'over'), (2250, flip, 'linear'), (2850, grin, 'io'), (3080, grin, 'linear'), (3800, REST, 'io')], {1650: 'tilt'}, shake=[(2500, 3200, 1.6)], **idle)

    # Her own claws held up before her face, shut one at a time, and wrung until it shakes.
    n = 'rika_idle_claws'
    body = dict(at=(1, 0, 1), body=(4, -10, 0), spine=(6, -4, 0), chest=(4, -6, 0), neck=(-2, 0, 0))
    lift = lambda f, **k: pose(name=n, **{**body, **k}, right=(-12, 47, -30), left_upper_arm=(14, 0, 20), left_forearm=(-14, 0, 0), left_claw=20, right_hand=(-38, -20, 0), **fingers('right', *f), right_thumb=(f[0] * .7, 0, 0))  # noqa: E731
    keys = [(0, REST, 'io'), (620, lift((-30, -34, -34, -30), head=(2, -16, -14), jaw=(8, 0, 0), **curl((2, 5), (4, 12))), 'io'), (980, lift((-26, -30, -30, -26), head=(4, -18, -18), jaw=(8, 0, 0), **curl((2, 6), (4, 14))), 'linear')]
    shut = [-26, -30, -30, -26]
    for i in range(4):
        shut[3 - i] = 62
        nod = dict(head=(5 + 2 * i, -18 + i, -18 + 9 * (i % 2)), jaw=(8 + 4 * i, 0, 0), **curl((2, 6 - 3 * i), (4, 14 - 8 * i)))
        keys += [(1090 + 230 * i, lift(shut, **nod), 'over'), (1210 + 230 * i, lift(shut, **nod), 'linear')]
    wring = lift((78, 78, 78, 78), at=(1, -4, -2), body=(15, -16, 0), spine=(10, -4, 0), chest=(9, -6, 0), head=(6, -14, -4), jaw=(30, 0, 0), crests=26, **curl((7, -5), (9, -14)))
    wring['right_hand']['scale'] = (1.15, 1.15, 1.15)
    fling = pose(name=n, at=(0, 2, 2), body=(-4, -22, 0), spine=(-2, -6, 0), chest=(-6, -8, 0), neck=(-4, 0, 0), head=(-12, 10, 12), jaw=(20, 0, 0), right=(-32, 36, -16), left_upper_arm=(-6, 0, 30), left_forearm=(0, 0, 0), claws=-34, crests=16, **curl((-3, 8), (3, 16)))
    keys += [(2180, wring, 'io'), (2700, wring, 'linear'), (2880, fling, 'over'), (3080, fling, 'linear'), (3800, REST, 'io')]
    clip(n, 3800, keys, {1090: 'one', 1320: 'two', 1550: 'three', 1780: 'four', 2880: 'open'}, shake=[(2000, 2790, 3.2)], **idle)

    # Something moved. Her head is there first; then all of her, arms wide, and she tells it so.
    n = 'rika_idle_snarl'
    snap = pose(name=n, at=(0, -3, 2), body=(10, 14, 0), spine=(6, 8, 0), chest=(6, 8, 0), neck=(-8, 14, 0), head=(-12, 34, -12), jaw=(-6, 0, 0), arms=(-6, 0, -24), fores=(-18, 0, 0), claws=26, crests=36, **curl((2, -4), (5, -8)))
    sink = pose(name=n, at=(1, -10, 7), body=(24, 18, 0), spine=(12, 8, 0), chest=(12, 8, 0), neck=(-14, 10, 0), head=(-22, 24, -6), jaw=(6, 0, 0), arms=(26, 0, -30), fores=(-24, 0, 0), claws=40, crests=-6, **curl((8, -6), (12, -14)))
    roar = pose(name=n, at=(0, 3, -12), body=(8, 4, 0), spine=(-8, 2, 0), chest=(-16, 2, 0), neck=(-8, 6, 0), head=(-20, 14, 0), jaw=(58, 0, 0), arms=(-26, 0, -82), fores=(6, 0, 0), hands=(-24, 0, 0), claws=-38, crests=46, **curl((-7, 6), (-10, 12)))
    more = pose(name=n, at=(0, 2, -16), body=(16, 4, 0), spine=(-4, 2, 0), chest=(-12, 2, 0), neck=(-12, 6, 0), head=(-28, 12, 14), jaw=(62, 0, 0), arms=(-12, 0, -88), fores=(10, 0, 0), hands=(-20, 0, 0), claws=-30, crests=50, **curl((-8, 9), (-12, 16)))
    simmer = pose(name=n, at=(0, -5, -5), body=(16, 8, 0), spine=(8, 4, 0), chest=(8, 4, 0), neck=(-12, 8, 0), head=(-16, 20, 8), jaw=(18, 0, 0), arms=(4, 0, -26), fores=(-12, 0, 0), claws=30, crests=22, **curl((4, 4), (6, 8)))
    clip(n, 3300, [(0, REST, 'io'), (150, snap, 'over'), (640, snap, 'linear'), (900, sink, 'io'), (1010, sink, 'linear'), (1180, roar, 'over'), (1850, more, 'io'), (2250, simmer, 'io'), (2650, simmer, 'linear'), (3300, REST, 'io')], {150: 'heard', 1180: 'roar'}, shake=[(1080, 2100, 7), (2100, 2800, 1.6)], **idle)

    # Out along the ground like a cat; then up, and up, to the whole height of her; her neck cracked one way and the other.
    n = 'rika_idle_stretch'
    long = pose(name=n, at=(0, -14, 4), body=(47, 0, 0), spine=(4, 0, 0), chest=(-8, 0, 0), neck=(-12, 0, 0), head=(-30, 0, 0), jaw=(12, 0, 0), right=(-15, 1, -44), left=(15, 1, -44), claws=-30, crests=10, **curl((-13, 0), (-7, 0)))
    yawn = pose(name=n, at=(0, -15, 7), body=(49, 0, 0), spine=(1, 0, 0), chest=(-12, 0, 0), neck=(-14, 0, 0), head=(-36, 0, 8), jaw=(52, 0, 0), right=(-17, 0, -45), left=(17, 0, -45), claws=-38, crests=20, **curl((-15, 0), (-10, 0)))
    tall = pose(name=n, at=(0, 11, 3), body=(-14, 0, 0), spine=(-13, 0, 0), chest=(-17, 0, 0), neck=(-8, 0, 0), head=(-18, 0, 0), jaw=(24, 0, 0), right=(-22, 90, 2), left=(22, 90, 2), claws=-34, crests=-8, **curl((5, 0), (-3, 0)))
    taller = pose(name=n, at=(0, 14, 4), body=(-17, 0, 0), spine=(-15, 0, 0), chest=(-20, 0, 0), neck=(-10, 0, 0), head=(-22, 0, 0), jaw=(34, 0, 0), right=(-17, 95, 4), left=(17, 95, 4), claws=-40, crests=-10, **curl((7, 0), (-5, 0)))
    drop = dict(at=(0, 1, 0), body=(2, 0, 0), spine=(2, 0, 0), chest=(0, 0, 0), arms=(8, 0, -26), fores=(-10, 0, 0), jaw=(4, 0, 0), claws=14)
    crack = lambda m: pose(name=n, **drop, neck=(-2, 0, 14 * m), head=(-6, 10 * m, 34 * m), crests=6, **curl((2, 4 * m), (4, 10 * m)))  # noqa: E731
    clip(n, 5200, [(0, REST, 'io'), (800, long, 'io'), (1450, yawn, 'io'), (1650, yawn, 'linear'), (2450, tall, 'io'), (2950, taller, 'out'), (3350, pose(name=n, **drop, neck=(2, 0, 0), head=(6, 0, 0), crests=2, **curl((3, 0), (5, 0))), 'io'),
                       (3470, crack(1), 'over'), (3760, crack(1), 'linear'), (3880, crack(-1), 'over'), (4250, crack(-1), 'linear'), (5200, REST, 'io')], {3470: 'crack', 3880: 'crack 2'}, shake=[(900, 1700, 1.8), (2400, 3050, 2.2)], **idle)
    WAITING.update(('rika_idle_peer', 'rika_idle_claws', 'rika_idle_snarl', 'rika_idle_stretch'))


def moving(name, t):
    """Her, at {t} ms of a clip."""
    T, out = whole(name)
    t = min(max(t, 0), T[-1])
    i = min(int(t // motion.STEP), len(T) - 2)
    u = (t - T[i]) / (T[i + 1] - T[i])
    return {b: {ch: tuple(float(x) for x in v[i] * (1 - u) + v[i + 1] * u) for ch, v in c.items()} for b, c in out.items()}


def hands():
    """Where her right fist is at every tick of the clips she holds somebody in: the server moves them with it."""
    out = ['package dev.rick.jjk.yuta;', '', '/** Her right fist, tick by tick: {forward, up, right} of where she stands, in blocks. Written by tools/rika_moves.py. */',
           'final class RikaHands {', '    private RikaHands() {}']
    for name, const in (('rika_slam', 'SLAM'), ('rika_throw', 'THROW')):
        rows = []
        for t in range(0, BUILT[name][0] + 1, 50):
            M, o = stand(moving(name, t), CHAINS['right'])['right_hand']
            p = (M @ (BONES['right_hand'][0] + HAND) + o) * .85 / 16
            rows.append('{%.2ff, %.2ff, %.2ff}' % (-p[2], p[1], -p[0]))
        out += ['', '    static final float[][] %s = {' % const] + ['            ' + ', '.join(rows[i:i + 6]) + ',' for i in range(0, len(rows), 6)] + ['    };']
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/java/dev/rick/jjk/yuta/RikaHands.java'), 'w') as f:
        f.write('\n'.join(out) + '\n}\n')


def build():
    restless()
    for a in (False, True):
        smash('rika_smash' + '_air' * a, a)
        downslam('rika_downslam' + '_air' * a, a)
    haymaker()
    launch()
    throw()
    slam()
    barrage()
    beam()


# ---- To look at without the game. ----

WHOM = {'rika_smash': [(0, -7, -36)], 'rika_smash_air': [(0, -30, -11)], 'rika_downslam': [(0, -4, -34)], 'rika_downslam_air': [(0, -15, -34)], 'rika_haymaker': [(0, -2, -34)], 'rika_launch': [(0, 4, -24)],
        'rika_launch_air': [(0, 30, -8)], 'rika_throw': [(0, 7, -26)], 'rika_slam': [(0, -6, -36)], 'rika_slam_reach': [(0, -6, -50)], 'rika_barrage': [(0, 6, -30)], 'rika_beam': [(0, 0, -28)]}


def picture(name, times, out, model='rika_voxel', cell=330, yaw=(-52, 90)):
    from PIL import Image, ImageDraw
    d = json.load(open(os.path.join(ASSETS, 'models', 'bb', model + '.bbmodel')))
    tex = np.asarray(Image.open(os.path.join(ASSETS, 'textures', 'entity', model + '.png')).convert('RGB'))
    el = {e['uuid']: e for e in d['elements']}
    pts, cols, who = [], [], []

    def walk(g):
        for c in g['children']:
            if isinstance(c, dict):
                walk(c)
                continue
            e = el[c]
            a, b = np.array(e['from'], float), np.array(e['to'], float)
            R = rotation(np.array(e['rotation']) * (-1, -1, 1)) if 'rotation' in e else np.eye(3)
            o = np.array(e.get('origin', (0, 0, 0)), float)
            for f, q in e['faces'].items():
                u = q['uv']
                w, h = max(1, round(abs(u[2] - u[0]))), max(1, round(abs(u[3] - u[1])))
                s, t = [v.ravel() for v in np.meshgrid((np.arange(w) + .5) / w, (np.arange(h) + .5) / h)]
                k = {'east': (1 + 0 * s, 1 - t, 1 - s), 'west': (0 * s, 1 - t, s), 'up': (s, 1 + 0 * s, t), 'down': (s, 0 * s, 1 - t), 'south': (s, 1 - t, 1 + 0 * s), 'north': (1 - s, 1 - t, 0 * s)}[f]
                p = a + (b - a) * np.stack(k, 1)
                pts.append((p - o) @ R.T + o)
                x, y = (u[0] + (u[2] - u[0]) * s).astype(int), (u[1] + (u[3] - u[1]) * t).astype(int)
                cols.append(tex[np.clip(y, 0, tex.shape[0] - 1), np.clip(x, 0, tex.shape[1] - 1)])
                who.append((g['name'], len(s)))
    for g in d['outliner']:
        walk(g)
    P0, C, names = np.concatenate(pts), np.concatenate(cols), np.repeat([w for w, _ in who], [k for _, k in who])
    where = {b: np.flatnonzero(names == b) for b in set(names)}
    duration, keys, marks, shake, _ = BUILT[name]
    sheet = Image.new('RGB', (cell * len(times), cell * len(yaw)))
    s = cell / 128
    for i, t in enumerate(times):
        st = stand(moving(name, t))
        X = P0.copy()
        for b, ix in where.items():
            M, q = st.get(b) or st["head"]
            X[ix] = P0[ix] @ M.T + q
        extra, ec = [X], [C]
        for (x, y, z) in WHOM.get(name, []):
            g = np.stack(np.meshgrid(np.arange(-4, 4.1, .8), np.arange(0, 32, .8), np.arange(-2, 2.1, .8), indexing='ij'), -1).reshape(-1, 3)
            extra.append(g + (x, y, z)), ec.append(np.tile([[70, 110, 190]], (len(g), 1)))
            gx = np.stack(np.meshgrid(np.arange(-40, 41, 8.), [min(y, 0) if y < 20 else -20], np.arange(-60, 40, 1.), indexing='ij'), -1).reshape(-1, 3)
            extra.append(gx), ec.append(np.tile([[74, 78, 88]], (len(gx), 1)))
        A, B = np.concatenate(extra), np.concatenate(ec)
        for j, w in enumerate(yaw):
            a = math.radians(w)
            u, v, z = A[:, 0] * math.cos(a) - A[:, 2] * math.sin(a), A[:, 1], A[:, 0] * math.sin(a) + A[:, 2] * math.cos(a)
            px, py = (cell * .5 + (u - 6 * math.sin(a)) * s).astype(int), (cell * .80 - (v + z * .12) * s).astype(int)
            im = np.full((cell, cell, 3), (30, 31, 36), 'uint8')
            order = np.argsort(-z)
            for dx in range(2):
                for dy in range(2):
                    x, y = px[order] + dx, py[order] + dy
                    ok = (x >= 0) & (x < cell) & (y >= 0) & (y < cell)
                    im[y[ok], x[ok]] = B[order][ok]
            pic = Image.fromarray(im)
            if j == 0:
                ImageDraw.Draw(pic).text((6, 4), '%s %d %s' % (name[5:], t, marks.get(t, '')), fill=(255, 220, 120))
            sheet.paste(pic, (i * cell, j * cell))
    sheet.save(out)


if __name__ == '__main__':
    build()
    if len(sys.argv) > 1 and sys.argv[1] == '--sheet':
        name = sys.argv[3]
        times = [int(v) for v in sys.argv[4].split(',')] if len(sys.argv) > 4 else sorted(k[0] for k in BUILT[name][1])
        picture(name, times, sys.argv[2])
    else:
        for name in BUILT:
            write(name)
        hands()
