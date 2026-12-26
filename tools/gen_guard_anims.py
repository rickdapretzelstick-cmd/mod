#!/usr/bin/env python3
"""Every fighter's guard (docs/ANIMATION.md, "Guards"). Run: python3 tools/gen_guard_anims.py [clip...]

A guard is one body with a character: who it is should read from the block alone. Each has
  <guard>          it snaps up, settles, and stays alive (a loop: never one frozen pose);
  <guard>_parry_l  a perfect block of a blow from their left, struck aside, then back into the same loop;
  <guard>_parry_r  the same from their right.
What a blow does to a guard that is up is not authored here: client/anim/Recoil jolts it live, by where the blow came from
and how hard it was. The feet are solved to stay where they are planted, whatever the hips do over them.
The two swords (Yuta's, Miwa's) are solved by tools/sword_ik.py, both hands on the hilt."""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sword_ik as ik  # noqa: E402

ANIMS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations')
ONLY = set(sys.argv[1:])
WHO = 'tools/gen_guard_anims.py'


def leg_solve(pose, side, foot, prior):
    """The leg's angles that put this foot's sole at (right, forward[, heel lifted, sole raised]) under the pose's hips."""
    x, f = foot[0], foot[1]
    heel = foot[2] if len(foot) > 2 else 0.0
    up = foot[3] if len(foot) > 3 else 0.0
    want = np.array([-x, 24.0 - up, -f])
    p = dict(pose)

    def res(a):
        p[side + 'Thigh'] = {'rot': [a[0], 0, a[1]]}
        p[side + 'Shin'] = {'rot': [a[2], 0, 0]}
        p[side + 'Foot'] = {'rot': [a[3], 0, 0]}
        m = ik.fk(p)[side + 'Foot']
        toe, hl = (m @ np.array([0, 2, -2, 1]))[:3], (m @ np.array([0, 2, 2, 1]))[:3]
        return np.concatenate([(toe + hl) / 2 - want - np.array([0, -heel / 2, 0]), [0.6 * (toe[1] - hl[1] - heel)], 0.01 * (a - prior)])
    lo, hi = np.array([-125.0, -40, 0, -80]), np.array([80.0, 40, 145, 70])
    return ik._least(res, np.array(prior, float), lo, hi)


def as_vec(r):
    return r.x


def stand(up, feet, prior=None):
    """A whole pose: the upper body as given ({'hips','chest','head','ra','rf','rh','la','lf','lh','root'}), the feet planted."""
    g = lambda k, d=(0, 0, 0): [float(v) for v in up.get(k, d)]  # noqa: E731
    p = {'root': {'pos': g('root')}, 'hips': {'rot': g('hips')}, 'chest': {'rot': g('chest')}, 'head': {'rot': g('head')},
         'rightArm': {'rot': g('ra')}, 'rightForearm': {'rot': [float(up.get('rf', 0)), 0, 0]}, 'rightHand': {'rot': g('rh')},
         'leftArm': {'rot': g('la')}, 'leftForearm': {'rot': [float(up.get('lf', 0)), 0, 0]}, 'leftHand': {'rot': g('lh')}}
    for i, side in enumerate(('right', 'left')):
        pr = [-15, 3 if side == 'right' else -3, 30, -15] if prior is None else prior[side]
        a = np.array(as_vec(leg_solve(p, side, feet[i], np.array(pr, float))), float)
        p[side + 'Thigh'], p[side + 'Shin'], p[side + 'Foot'] = {'rot': [a[0], 0, a[1]]}, {'rot': [a[2], 0, 0]}, {'rot': [a[3], 0, 0]}
    return p


def mix(a, b, u):
    out = {}
    for k in set(a) | set(b):
        x, y = a.get(k, 0 if k in ('rf', 'lf') else (0, 0, 0)), b.get(k, 0 if k in ('rf', 'lf') else (0, 0, 0))
        out[k] = x + (y - x) * u if k in ('rf', 'lf') else tuple(i + (j - i) * u for i, j in zip(x, y))
    return out


def plus(a, **d):
    out = dict(a)
    for k, v in d.items():
        out[k] = out.get(k, 0) + v if k in ('rf', 'lf') else tuple(x + y for x, y in zip(out.get(k, (0, 0, 0)), v))
    return out


def ease(name, u):
    if name == 'out':
        return 1 - (1 - u) ** 3
    if name == 'in':
        return u ** 3
    if name == 'over':
        g = u - 1
        return 1 + 2.7 * g ** 3 + 1.7 * g * g
    if name == 'linear':
        return u
    return u * u * (3 - 2 * u)


def feet_mix(a, b, u):
    out = []
    for x, y in zip(a, b):
        x, y = list(x) + [0] * (4 - len(x)), list(y) + [0] * (4 - len(y))
        out.append([i + (j - i) * u for i, j in zip(x, y)])
        # A foot that goes somewhere is picked up on the way.
        out[-1][3] += min(1.6, math.hypot(x[0] - y[0], x[1] - y[1]) * 0.35) * math.sin(math.pi * u)
    return out


def write(group, name, keys, duration, loop, blend_in, blend_out, priority='COMBAT', **more):
    if ONLY and name not in ONLY:
        return
    d = {'name': name, 'duration': duration, 'loop': True, 'loopStart': loop[0], 'loopEnd': loop[1], 'blendIn': blend_in, 'blendOut': blend_out,
         'priority': priority, 'authored': WHO}
    d.update(more)
    d['keys'] = [{'t': int(round(t)), 'bones': {b: {c: [round(float(x), 2) for x in v] for c, v in ch.items()} | {'ease': 'LINEAR'} for b, ch in p.items()}} for t, p in keys]
    with open(os.path.join(ANIMS, group, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')
    print('%-28s %3d keys' % (name, len(keys)))


# What lags what: the body gets there first, the arms whip after it, the head last (ms).
LAG = {'root': 0, 'hips': 0, 'chest': 12, 'ra': 20, 'la': 26, 'rf': 34, 'lf': 40, 'rh': 48, 'lh': 52, 'head': 30}


def sampled(path, feet_path, times, live):
    """The upper body and feet at each time, each part a little after the one that drives it."""
    out, prior = [], None

    def at(seq, t):
        for (t0, a, _), (t1, b, e) in zip(seq, seq[1:]):
            if t <= t1:
                return a, b, ease(e, max(0.0, min(1.0, (t - t0) / max(1e-6, t1 - t0))))
        return seq[-1][1], seq[-1][1], 1.0
    for t in times:
        up = {}
        for k in LAG:
            a, b, u = at(path, max(path[0][0], t - LAG[k]))
            up[k] = mix({k: a.get(k, 0 if k in ('rf', 'lf') else (0, 0, 0))}, {k: b.get(k, 0 if k in ('rf', 'lf') else (0, 0, 0))}, u)[k]
        up = live(up, t)
        a, b, u = at(feet_path, t)
        p = stand(up, feet_mix(a, b, u), prior)
        prior = {s: [p[s + 'Thigh']['rot'][0], p[s + 'Thigh']['rot'][2], p[s + 'Shin']['rot'][0], p[s + 'Foot']['rot'][0]] for s in ('right', 'left')}
        out.append((t, p))
    return out


def guard(group, name, up, feet, life, period, raise_from, parry_l, parry_r, slide=(0, 0), blend_in=30, blend_out=170, float_=False):
    """The whole set for one fighter. ``life(phase)`` is what breathing/swaying adds (a dict for plus)."""
    LOOP = 260

    def alive(start):
        # It fades in as the guard settles and is at the same phase wherever the loop is joined.
        def f(u_, t):
            k = max(0.0, min(1.0, (t - start + 160) / 160.0))
            d = life(2 * math.pi * (t - start) / period)
            return plus(u_, **{b: (v * k if b in ('rf', 'lf') else tuple(x * k for x in v)) for b, v in d.items()})
        return f

    def times(end):
        return sorted(set([0, 20, 40, 60, 80, 100, 125, 150, 180, 215] + [t for t in range(260, end, 40)] + [end] + [end + period * i / 24 for i in range(25)]))
    # Up: it snaps there a touch too far, and settles.
    high = plus(up, **raise_from[1])
    path = [(0, plus(up, **raise_from[0]), 'linear'), (95, high, 'out'), (LOOP, up, 'inout'), (LOOP + period, up, 'linear')]
    f0 = [(0, feet, 'linear'), (LOOP + period, feet, 'linear')]
    write(group, name, sampled(path, f0, times(LOOP), alive(LOOP)), LOOP + period, (LOOP, LOOP + period), blend_in, blend_out)
    # The parry: struck aside in two frames, held a beat, brought back.
    END = 460
    for tag, side in (('_parry_l', parry_l), ('_parry_r', parry_r)):
        hit, ft = side
        path = [(0, up, 'linear'), (45, hit, 'out'), (150, plus(hit, chest=(1.0, hit['chest'][1] * 0.08, 0)), 'out'), (END, up, 'inout'), (END + period, up, 'linear')]
        fp = [(0, feet, 'linear'), (60, ft, 'out'), (240, ft, 'linear'), (END - 40, feet, 'inout'), (END + period, feet, 'linear')]
        keys = sampled(path, fp, times(END), alive(END))
        write(group, name + tag, keys, END + period, (END, END + period), 15, blend_out)


sin, cos = math.sin, math.cos


def flip(p):
    """The same pose, left for right."""
    m = {'ra': 'la', 'la': 'ra', 'rf': 'lf', 'lf': 'rf', 'rh': 'lh', 'lh': 'rh'}
    out = {}
    for k, v in p.items():
        out[m.get(k, k)] = v if k in ('rf', 'lf') else (-v[0], v[1], v[2]) if k == 'root' else (v[0], -v[1], -v[2])
    return out


def flip_feet(f):
    return [[-f[1][0]] + list(f[1][1:]), [-f[0][0]] + list(f[0][1:])]


def fists():
    # ---- Nobody yet (and anyone without a guard of their own): arms thrown up over the face, turned away from it.
    up = dict(root=(0, -1.8, -1.0), hips=(7, 14, 0), chest=(12, 10, 0), head=(-1, -18, 4), ra=(-72, -34, 4), rf=-86, la=(-86, 30, -4), lf=-78)
    feet = [(-0.2 + 3.0, -4.2, 1.2), (-2.6, 3.0)]
    l_ = dict(root=(0.8, -2.2, 0.6), hips=(8, -10, 0), chest=(10, -26, 4), head=(-4, 26, -4), ra=(-60, -20, 8), rf=-104, la=(-92, -22, -34), lf=-52)
    guard('common', 'guard', up, feet, lambda p: dict(chest=(2.4 * sin(p), 1.4 * sin(p - 1.2), 0), root=(0.25 * sin(p - .8), -0.35 * (1 - cos(p)) / 2, 0), head=(1.6 * sin(p - .8), 0, 0),
                                                      ra=(2.2 * sin(p - .5), 0, 0), la=(2.4 * sin(p - .7), 0, 0)), 1100,
          (dict(ra=(44, 10, 14), rf=30, la=(56, -10, -14), lf=26, chest=(-8, -4, 0), root=(0, 1.4, 1.0)), dict(ra=(-10, 0, 0), la=(-10, 0, 0), chest=(4, 3, 0), root=(0, -0.8, -0.5))),
          (l_, [(3.0, -4.6, 1.2), (-3.2, 3.6)]), (flip(l_), [(3.0, -4.2, 1.2), (-2.6, 3.4)]))

    # ---- Yuji: bladed, chin down behind his fists, elbows in, never still: weight rolling from foot to foot.
    up = dict(root=(0, -2.6, 0.2), hips=(9, 22, 0), chest=(13, 12, 0), head=(-8, -30, 0), ra=(-62, -20, 10), rf=-112, la=(-88, 2, -2), lf=-82, rh=(6, 0, 0), lh=(4, 0, 0))
    feet = [(3.6, -4.6, 1.6), (-2.4, 4.4)]
    l_ = dict(root=(1.0, -3.2, 1.4), hips=(10, 2, 0), chest=(12, -18, 5), head=(-8, 14, -6), ra=(-66, -14, 10), rf=-114, la=(-104, -34, -30), lf=-34)
    r_ = dict(root=(-0.9, -3.2, 1.6), hips=(10, 34, 0), chest=(12, 34, -5), head=(-8, -52, 6), ra=(-104, 26, 34), rf=-38, la=(-74, 10, -8), lf=-108)
    guard('yuji', 'guard_yuji', up, feet, lambda p: dict(root=(0.55 * sin(p), -0.45 * (1 - cos(2 * p)) / 2, 0.25 * sin(p - .6)), chest=(1.4 * sin(2 * p), 3.4 * sin(p - .5), 2.6 * sin(p - .3)),
                                                         head=(0.6 * sin(2 * p - 1), -3.0 * sin(p - .5), -2.0 * sin(p - .3)), ra=(3.0 * sin(p - .8), 0, 0), la=(-3.4 * sin(p - .8), 0, 0)), 900,
          (dict(ra=(30, 16, 22), rf=34, la=(44, -6, -16), lf=30, chest=(-9, 12, 0), root=(0, 1.8, -0.6)), dict(ra=(-8, 0, 0), la=(-9, 0, 0), chest=(5, -5, 0), root=(0, -0.9, 0.6))),
          (l_, [(3.6, -4.4, 2.2), (-3.0, 5.6)]), (r_, [(3.0, -4.0, 2.4), (-2.4, 5.4)]))

    # ---- Sukuna in him: he doesn't put his guard up. One hand, open, held out as if to stop a child.
    up = dict(root=(0, -0.3, 0), hips=(-2, -10, 0), chest=(-5, -14, 0), head=(-7, 20, 8), ra=(-84, -6, 6), rf=-20, rh=(-58, 0, 0), la=(16, 0, -14), lf=-38)
    feet = [(2.6, 1.4), (-2.8, -1.6)]
    l_ = dict(up, chest=(-3, -40, 0), hips=(-1, -22, 0), head=(-6, 44, 10), ra=(-88, -52, 0), rf=-24, rh=(-30, 0, 0))
    r_ = dict(up, chest=(-3, 16, 0), hips=(-1, 6, 0), head=(-6, -10, -8), ra=(-86, 34, 26), rf=-14, rh=(-34, 0, 0))
    guard('yuji', 'guard_sukuna', up, feet, lambda p: dict(chest=(1.6 * sin(p), 0.8 * sin(p - 1), 0), head=(1.0 * sin(p - 1), 0, 1.4 * sin(p - .5)), ra=(1.6 * sin(p - .8), 0, 0), root=(0.15 * sin(p), 0, 0)), 1900,
          (dict(ra=(60, 0, 8), rf=-40, rh=(50, 0, 0), chest=(2, 12, 0)), dict(ra=(-6, 0, 0), chest=(-2, -3, 0))), (l_, feet), (r_, feet))

    # ---- Hakari: the streets. Lead arm across his ribs, the other hand up by his jaw, leaning away from it and loose, on a beat.
    up = dict(root=(-0.2, -2.0, -1.2), hips=(-3, 34, 0), chest=(4, 20, 4), head=(4, -46, -6), ra=(-46, -16, 14), rf=-128, rh=(10, 0, 0), la=(-54, 40, -12), lf=-74)
    feet = [(4.0, -4.6), (-2.4, 4.2, 0.8)]
    l_ = dict(root=(0.6, -2.4, 0.4), hips=(4, 16, 0), chest=(6, -6, 8), head=(2, -6, -10), ra=(-52, -10, 16), rf=-126, la=(-98, -26, -40), lf=-58)
    r_ = dict(root=(-1.0, -2.6, 0.8), hips=(4, 44, 0), chest=(8, 40, -6), head=(4, -66, 8), ra=(-112, 20, 30), rf=-46, la=(-46, 34, -14), lf=-86)
    guard('hakari', 'guard_hakari', up, feet, lambda p: dict(root=(0.5 * sin(p), -0.7 * abs(sin(p)), 0.35 * sin(p)), chest=(2.0 * abs(sin(p)), 4.0 * sin(p - .4), 3.0 * sin(p - .2)), head=(2.4 * abs(sin(p - .3)), -3.4 * sin(p - .4), -1.6 * sin(p)),
                                                             ra=(3.0 * sin(p - .6), 0, 0), la=(3.4 * sin(p - .9), 0, 1.5 * sin(p))), 960,
          (dict(ra=(30, 0, 18), rf=60, la=(30, -30, -22), lf=40, chest=(-6, -14, 0), root=(0, 1.2, 0.8)), dict(ra=(-6, 0, 0), la=(-10, 6, 0), chest=(-4, 6, 0), root=(0, -0.6, -0.8))),
          (l_, [(4.0, -4.2, 1.0), (-3.2, 5.0)]), (r_, [(3.4, -3.8, 1.6), (-2.4, 5.2)]))

    # ---- Ryu: not worth both hands. Chin up, one forearm, the other hand at his hip: the hair must not be touched.
    up = dict(root=(0, -0.7, -0.4), hips=(-5, -14, 0), chest=(-6, -16, 0), head=(-8, 26, 6), ra=(-78, -30, 12), rf=-88, la=(24, 6, -34), lf=-92, lh=(0, 0, 0))
    feet = [(3.0, 2.6), (-3.4, -2.8)]
    l_ = dict(up, root=(0.4, -1.4, 0.6), hips=(0, -26, 0), chest=(-2, -40, 4), head=(-6, 56, 6), ra=(-98, -58, 8), rf=-46)
    r_ = dict(up, root=(-0.4, -1.4, 0.8), hips=(0, 6, 0), chest=(-2, 18, -4), head=(-8, -14, -8), ra=(-96, 34, 42), rf=-34)
    guard('ryu', 'guard_ryu', up, feet, lambda p: dict(chest=(2.0 * sin(p), 1.0 * sin(p - 1), 0), root=(0.2 * sin(p - .5), -0.2 * (1 - cos(p)) / 2, 0), head=(1.2 * sin(p - .9), 0, 1.0 * sin(p - .4)), ra=(2.0 * sin(p - .6), 0, 0), la=(0, 0, -1.4 * sin(p))), 1700,
          (dict(ra=(50, 20, 10), rf=50, la=(-14, 0, 22), lf=66, chest=(4, 10, 0)), dict(ra=(-9, 0, 0), chest=(-3, -4, 0), root=(0, -0.4, 0))),
          (l_, [(2.4, 3.6), (-3.4, -2.8, 1.0)]), (r_, [(3.6, 3.6), (-3.4, -2.8, 1.0)]))

    # ---- Yuta without the sword: both arms crossed hard in front of him, braced, frightened and not moving an inch.
    up = dict(root=(0, -3.0, -0.4), hips=(12, 0, 0), chest=(14, 0, 0), head=(-10, 0, 0), ra=(-82, -46, 0), rf=-62, la=(-94, 44, 0), lf=-58)
    feet = [(2.4, 3.4), (-3.0, -4.6, 1.0)]
    l_ = dict(root=(0.6, -3.4, 0.8), hips=(12, -8, 0), chest=(12, -28, 4), head=(-10, 28, -4), ra=(-70, -30, 6), rf=-92, la=(-96, -26, -36), lf=-40)
    guard('yuta', 'guard_yuta', up, feet, lambda p: dict(chest=(2.6 * sin(p), 0.5 * sin(3 * p), 0), root=(0.12 * sin(3 * p), -0.3 * (1 - cos(p)) / 2, 0), head=(1.8 * sin(p - .8), 0.6 * sin(3 * p + 1), 0), ra=(2.0 * sin(p - .5) + 0.7 * sin(5 * p), 0, 0), la=(2.0 * sin(p - .7) + 0.7 * sin(5 * p + 1), 0, 0)), 1000,
          (dict(ra=(40, 40, 18), rf=30, la=(50, -40, -18), lf=30, chest=(-10, 0, 0), root=(0, 1.8, 0.6)), dict(ra=(-8, -4, 0), la=(-8, 4, 0), chest=(5, 0, 0), root=(0, -0.7, -0.6))),
          (l_, [(2.4, 4.6), (-3.4, -4.2, 1.6)]), (flip(l_), [(2.2, 4.8), (-3.0, -4.2, 1.6)]))


def gojo():
    # ---- Gojo: off the ground, one hand in his pocket, two fingers of the other in the blow's way. It never arrives.
    def pose(d=None):
        u = dict(root=(0, 3.0, 0), hips=(-6, -8, 0), chest=(-5, -12, 0), head=(-6, 18, 7), ra=(-76, -8, 14), rf=-62, rh=(-20, 0, 0), la=(16, 0, -13), lf=-36)
        u.update(d or {})
        return u

    def legs(p, ph):
        # One leg hangs, the other crossed a little in front of it, both drifting.
        q = {'rightThigh': (-26 + 2.4 * sin(ph - .6), 0, -3), 'rightShin': (40 + 3 * sin(ph - 1.2), 0, 0), 'rightFoot': (22, 0, 0),
             'leftThigh': (2 + 2.0 * sin(ph - .9), 0, -2), 'leftShin': (12 + 2 * sin(ph - 1.4), 0, 0), 'leftFoot': (24, 0, 0)}
        p.update({k: {'rot': list(v)} for k, v in q.items()})
        return p

    def body(u, ph, k):
        u = plus(u, root=(0.35 * sin(ph - 1) * k, 0.9 * sin(ph) * k, 0), chest=(1.6 * sin(ph - .6) * k, 0, 0), head=(1.2 * sin(ph - 1.2) * k, 0, 1.2 * sin(ph - .5) * k), ra=(2.4 * sin(ph - .9) * k, 0, 1.2 * sin(ph) * k))
        p = {'root': {'pos': u['root']}, 'hips': {'rot': u['hips']}, 'chest': {'rot': u['chest']}, 'head': {'rot': u['head']}, 'rightArm': {'rot': u['ra']}, 'rightForearm': {'rot': (u['rf'], 0, 0)},
             'rightHand': {'rot': u['rh']}, 'leftArm': {'rot': u['la']}, 'leftForearm': {'rot': (u['lf'], 0, 0)}, 'leftHand': {'rot': (0, 0, 0)}}
        return legs(p, ph)
    P = 2400
    base = pose()
    keys = [(260 + P * i / 32, body(base, 2 * math.pi * i / 32, 1)) for i in range(33)]
    write('gojo', 'guard_gojo', keys, 260 + P, (260, 260 + P), 140, 200)
    for tag, hit in (('_parry_l', dict(chest=(-4, -36, 0), head=(-6, 40, 10), ra=(-92, -48, 6), rf=-30, rh=(20, 0, 0))), ('_parry_r', dict(chest=(-4, 14, 0), head=(-6, -10, -6), ra=(-90, 38, 30), rf=-22, rh=(20, 0, 0)))):
        h, ks = pose(hit), []
        for t in [0, 15, 30, 45, 90, 150, 200, 260, 320, 390, 460]:
            u = mix(base, h, ease('out', min(1, t / 45))) if t <= 150 else mix(h, base, ease('inout', (t - 150) / 310))
            ks.append((t, body(u, 0, 0) if t < 460 else body(base, 0, 1)))
        ks += [(460 + P * i / 32, body(base, 2 * math.pi * i / 32, 1)) for i in range(1, 33)]
        write('gojo', 'guard_gojo' + tag, ks, 460 + P, (460, 460 + P), 20, 200)


def broken():
    # ---- The guard broken: the arms thrown open, a step back to stay up, then sagging there with nothing left in them.
    a = dict(root=(0, -0.6, 0), hips=(2, 0, 0), chest=(0, 0, 0), head=(-4, 0, 0), ra=(-70, -20, 20), rf=-70, la=(-70, 20, -20), lf=-70)
    b = dict(root=(0.4, -1.0, -2.6), hips=(-10, 6, 0), chest=(-20, 10, -4), head=(-26, -6, 6), ra=(-44, 0, 104), rf=-22, rh=(-20, 0, 0), la=(-34, 0, -92), lf=-34, lh=(-20, 0, 0))
    c = dict(root=(0.2, -2.6, -4.0), hips=(-2, 4, 0), chest=(-6, 12, -3), head=(-6, -10, 10), ra=(-40, 0, 58), rf=-30, la=(-24, 0, -54), lf=-36)
    d = dict(root=(-0.3, -3.6, -3.4), hips=(10, 2, 0), chest=(18, 4, 2), head=(20, -6, -8), ra=(-16, 0, 14), rf=-16, la=(-22, 0, -12), lf=-20)
    f0, f1 = [(2.4, 1.0), (-2.4, -1.0)], [(3.4, -7.4, 1.0), (-2.6, -0.6)]
    path = [(0, a, 'linear'), (70, b, 'out'), (150, plus(b, chest=(-3, 0, 0)), 'linear'), (320, c, 'inout'), (520, d, 'inout'), (1720, d, 'linear')]
    fp = [(0, f0, 'linear'), (90, f0, 'linear'), (270, f1, 'inout'), (1720, f1, 'linear')]

    def life(u, t):
        k = max(0.0, min(1.0, (t - 420) / 100))
        p = 2 * math.pi * (t - 520) / 1200
        return plus(u, chest=(3.4 * k * sin(2 * p), 2.4 * k * sin(p), 3.0 * k * sin(p - .4)), head=(3.0 * k * sin(2 * p - .8), 0, -5.0 * k * sin(p - .7)), root=(0.6 * k * sin(p), -0.35 * k * (1 - cos(2 * p)) / 2, 0), ra=(3 * k * sin(p - 1), 0, 3 * k * sin(p)), la=(3 * k * sin(p - 1.3), 0, 3 * k * sin(p - .3)))
    ts = [0, 15, 30, 50, 70, 90, 115, 150, 180, 210, 240, 270, 300, 330, 370, 420, 470] + [520 + 1200 * i / 24 for i in range(25)]
    write('reactions', 'reaction_guard_broken', sampled(path, fp, ts, life), 1720, (520, 1720), 20, 250, priority='RAGDOLL', interruptible=False, motion='reaction')


def swords():
    want = [n for n in ONLY if 'katana' in n or 'miwa' in n]
    if ONLY and not want:
        return
    sys.argv = [sys.argv[0]]
    import gen_miwa_anims as gm
    K = gm.K

    def planted(up, feet):
        p = stand(up, feet)
        for a in ('rightArm', 'rightForearm', 'rightHand', 'leftArm', 'leftForearm', 'leftHand'):
            p.pop(a)
        return {k: {c: list(map(float, v)) for c, v in d.items()} for k, d in p.items()}

    def edge(blade, toward):
        return gm._edge_to(blade, toward)

    def sword_set(out, name, rest, parries, start, feet, period, extra=None):
        gm.OUT = os.path.join(ANIMS, out)
        up, (g, b, e) = rest

        def loop_keys(t0, n=8):
            ks = []
            for i in range(n + 1):
                ph = 2 * math.pi * i / n
                q = plus(up, chest=(1.6 * sin(ph), 0.8 * sin(ph - 1), 0), root=(0.2 * sin(ph - .5), -0.35 * (1 - cos(ph)) / 2, 0), head=(-1.2 * sin(ph), 0, 0))
                ks.append(K(t0 + period * i / n, planted(q, feet), ((g[0], g[1] + 0.22 * sin(ph - .4), g[2]), b, e), 'two', 'linear'))
            return ks
        if not ONLY or name in ONLY:
            gm.build(name, 260 + period, start(planted, up, feet) + loop_keys(260), loop=(260, 260 + period), priority='COMBAT', blend_in=30, blend_out=140, step=20)
        for tag, (pu, sw, ft, sw2) in parries.items():
            if ONLY and name + tag not in ONLY:
                continue
            hit = planted(pu, ft)
            gm.build(name + tag, 480 + period, [K(0, planted(up, feet), rest[1], 'two'), K(50, hit, sw, 'two', 'out'), K(150, planted(plus(pu, chest=(1.5, pu['chest'][1] * 0.08, 0)), ft), sw2, 'two', 'out')] + loop_keys(480),
                     loop=(480, 480 + period), priority='COMBAT', blend_in=10, blend_out=140, step=15)

    # ---- Yuta: ukenagashi, the hanging guard. The hilt high on his right, the blade sloping down across all of him.
    b = (-0.86, -0.38, 0.34)
    up = dict(root=(0, -2.8, -0.3), hips=(8, 10, 0), chest=(8, 6, 0), head=(6, -16, 0))
    feet = [(2.8, 3.8), (-3.0, -4.8, 1.2)]
    rest = (up, ((5.6, 23.6, 9.4), b, edge(b, (0, 0.5, 1))))
    bl, br = (-0.95, 0.12, 0.28), (0.1, 0.62, 0.78)
    par = {
        '_parry_l': (dict(root=(-0.5, -3.2, 0.8), hips=(8, -6, 0), chest=(8, -26, 3), head=(6, 24, 0)), ((-0.5, 21.5, 11.0), bl, edge(bl, (0, 0.3, 1))), [(2.6, 5.0), (-3.2, -4.6, 1.8)], ((-2.0, 21.5, 10.4), bl, edge(bl, (0, 0.3, 1)))),
        '_parry_r': (dict(root=(0.5, -3.2, 0.9), hips=(8, 20, 0), chest=(8, 28, -3), head=(6, -36, 0)), ((8.6, 18.5, 8.6), br, edge(br, (1, 0, 0.3))), [(3.6, 5.0), (-3.0, -4.4, 1.8)], ((9.6, 18.8, 7.4), br, edge(br, (1, 0, 0.3)))),
    }

    def yuta_up(pl, u, f):
        low = (0.1, 0.5, 0.86)
        return [K(0, pl(plus(u, root=(0, 1.2, 0.4), chest=(-4, 10, 0)), f), ((5.0, 14.0, 7.5), low, edge(low, (0, -1, 0.3))), 'two'), K(105, pl(plus(u, root=(0, -0.6, -0.5), chest=(3, -3, 0)), f), ((5.4, 24.4, 9.0), b, edge(b, (0, 0.5, 1))), 'two', 'out')]
    sword_set('yuta', 'yuta_guard_katana', rest, par, yuta_up, feet, 1400)

    # ---- Miwa: upright and square, the blade standing in front of her right shoulder, exactly by the book.
    b2 = (-0.26, 0.92, 0.3)
    up2 = dict(root=(0, -2.4, -0.2), hips=(5, 8, 0), chest=(6, 4, 0), head=(3, -12, 0))
    feet2 = [(2.4, 4.0), (-2.6, -4.6, 1.2)]
    rest2 = (up2, ((3.4, 15.4, 9.2), b2, edge(b2, (0, 0, 1))))
    ml, mr = (-0.7, 0.62, 0.36), (0.62, 0.72, 0.32)
    par2 = {
        '_parry_l': (dict(root=(-0.4, -2.9, 1.0), hips=(6, -8, 0), chest=(7, -28, 3), head=(3, 30, 0)), ((-2.6, 16.6, 10.4), ml, edge(ml, (-0.7, -0.2, 0.6))), [(2.2, 5.2), (-2.8, -4.4, 1.8)], ((-3.8, 16.8, 9.8), ml, edge(ml, (-0.7, -0.2, 0.6)))),
        '_parry_r': (dict(root=(0.4, -2.9, 1.0), hips=(6, 20, 0), chest=(7, 26, -3), head=(3, -38, 0)), ((7.6, 16.6, 8.8), mr, edge(mr, (0.7, -0.2, 0.6))), [(3.2, 5.2), (-2.6, -4.4, 1.8)], ((8.8, 16.8, 7.6), mr, edge(mr, (0.7, -0.2, 0.6)))),
    }

    def miwa_up(pl, u, f):
        # Out of the scabbard and straight up into it, in two ticks.
        return [K(0, pl(plus(u, root=(0, -0.6, 0), chest=(2, 14, 0), head=(0, -8, 0)), f), None, 'saya'), K(110, pl(plus(u, root=(0, -0.6, 0.4), chest=(0, -6, 0)), f), ((2.4, 16.8, 9.6), b2, edge(b2, (0, 0, 1))), 'saya', 'out')]
    sword_set('miwa', 'miwa_guard', rest2, par2, miwa_up, feet2, 1500)
    if not ONLY or 'miwa_guard_down' in ONLY:
        gm.OUT = os.path.join(ANIMS, 'miwa')
        stand_ = planted(dict(root=(0, -0.9, 0), hips=(2, 8, 0), chest=(4, 14, 0), head=(6, -14, 0)), [(2.2, 1.8), (-2.2, -2.0)])
        gm.build('miwa_guard_down', 420, [K(0, planted(up2, feet2), rest2[1], 'two'), K(170, planted(mix(up2, dict(root=(0, -1.6, 0), hips=(3, 10, 0), chest=(5, 16, 0), head=(8, -18, 0)), 1), feet2), gm.PARRY_NOTO, 'saya', 'inout'),
                                          K(270, stand_, None, 'saya', 'inout'), K(420, stand_, None, 'saya', 'linear')], priority='COMBAT', blend_in=30, blend_out=150, step=20)


fists()
gojo()
broken()
swords()
