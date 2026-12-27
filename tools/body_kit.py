"""Authoring whole-body player clips by where things point, not by joint angles.

A pose says where the upper arm and forearm (and, off the ground, the thigh and shin) point as (right, up, forward), where the
eyes look, how the hips and chest are turned, and where the feet stand. Everything else is solved: the feet stay planted
whatever the hips do, the head stays on what it is looking at while the body turns under it, limbs turn by the shortest arc.
Between keys the hips lead, the chest follows, then the arms, the fist landing exactly on its key. Baked densely, LINEAR."""
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sword_ik as ik  # noqa: E402

ANIMS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations')
sin, cos, pi = math.sin, math.cos, math.pi


def unit(v):
    v = np.array(v, float)
    return v / (np.linalg.norm(v) or 1)


def frame(a, f, leg):
    """The rotation whose bone runs along ``a`` and folds toward ``f`` (both author directions); a straight limb keeps its natural front."""
    y = unit(-np.array(a, float))
    f = unit(-np.array(f, float))
    side = f - y * float(f @ y)
    if leg:
        side = -side
    if np.linalg.norm(side) < 0.12:
        # The shortest arc from hanging down: what was the front of the limb is carried along.
        d, z = np.array([0.0, 1, 0]), np.array([0.0, 0, -1])
        ax, c = np.cross(d, y), float(d @ y)
        side = z + np.cross(ax, z) + np.cross(ax, np.cross(ax, z)) / (1 + c) if c > -0.98 else -z
        side = side - y * float(side @ y)
    z = -unit(side)
    return np.column_stack([np.cross(y, z), y, z])


def fold(a, f):
    return math.degrees(math.acos(max(-1, min(1, float(unit(a) @ unit(f))))))


def quat(m):
    w = math.sqrt(max(0, 1 + m[0, 0] + m[1, 1] + m[2, 2])) / 2
    if w > 1e-3:
        return np.array([w, (m[2, 1] - m[1, 2]) / 4 / w, (m[0, 2] - m[2, 0]) / 4 / w, (m[1, 0] - m[0, 1]) / 4 / w])
    v, e = np.linalg.eigh((m + m.T) / 2)
    return np.array([0, *e[:, 2]])


def slerp(a, b, u):
    d = float(a @ b)
    if d < 0:
        b, d = -b, -d
    if d > 0.9995:
        q = a + (b - a) * u
        return q / np.linalg.norm(q)
    t = math.acos(min(1, d))
    return (a * sin((1 - u) * t) + b * sin(u * t)) / sin(t)


def mat(q):
    w, x, y, z = q
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - w * z), 2 * (x * z + w * y)], [2 * (x * y + w * z), 1 - 2 * (x * x + z * z), 2 * (y * z - w * x)],
                     [2 * (x * z - w * y), 2 * (y * z + w * x), 1 - 2 * (x * x + y * y)]])


def euler(m, near):
    """The angles (z after y after x) of a rotation, on the turn nearest to the last ones."""
    y = math.asin(max(-1, min(1, -m[2, 0])))
    if abs(m[2, 0]) > 0.9995:
        x = math.radians(near[0])
        z = x - math.atan2(m[0, 1], m[0, 2]) if m[2, 0] < 0 else math.atan2(-m[0, 1], -m[0, 2]) - x
    else:
        x, z = math.atan2(m[2, 1], m[2, 2]), math.atan2(m[1, 0], m[0, 0])
    best = None
    for c in ((x, y, z), (x + pi, pi - y, z + pi)):
        c = [math.degrees(v) for v in c]
        c = [v + 360 * round((n - v) / 360) for v, n in zip(c, near)]
        d = sum((v - n) ** 2 for v, n in zip(c, near))
        if best is None or d < best[0]:
            best = d, c
    return best[1]


EASE = {'linear': lambda u: u, 'in': lambda u: u ** 2.2, 'in3': lambda u: u ** 3, 'out': lambda u: 1 - (1 - u) ** 3, 'io': lambda u: u * u * (3 - 2 * u),
        'over': lambda u: 1 + 2.4 * (u - 1) ** 3 + 1.4 * (u - 1) ** 2}
# How far ahead of its key each part runs (ms): driven from the floor up, the fist arriving on time.
LEAD = {'root': 34, 'rr': 0, 'hips': 34, 'chest': 18, 'arm': 0, 'fore': 0, 'hand': -6, 'head': 8, 'leg': 0, 'foot': 22}


class Pose(dict):
    """root (right, up, forward), rr (whole-body turn about ``pivot`` px up), hips, chest (turns), look (world pitch, yaw, tilt) or head (local),
    R/L = (upper arm direction, forearm direction), rh/lh (hand turn), rf/lf = a planted foot (right, forward[, heel, raised]) or
    ('air', thigh direction, shin direction, foot pitch)."""

    def __call__(self, **k):
        p = Pose(self)
        p.update(k)
        return p


def solved(p):
    """The parts that interpolate: turns in degrees, limbs as quaternions in their parent's frame."""
    o = {'root': np.array(p.get('root', (0, 0, 0)), float), 'rr': np.array(p.get('rr', (0, 0, 0)), float), 'pivot': p.get('pivot', 12.0)}
    for b in ('hips', 'chest', 'rh', 'lh'):
        o[b] = np.array(p.get(b, (0, 0, 0)), float)
    whole = ik.rot(o['rr'])
    hips = ik.rot(o['hips'])
    chest = hips @ ik.rot(o['chest'])
    if 'head' in p:
        o['head'] = np.array(p['head'], float)
    else:
        o['head'] = np.array(euler(chest.T @ ik.rot(p.get('look', (0, 0, 0))), (0, 0, 0)))
        o['head'] = np.clip(o['head'], (-55, -75, -40), (45, 75, 40))
    del whole
    # Arms and airborne legs are given as seen from the body as a whole (before ``rr`` turns it).
    for s in 'RL':
        a, f = p[s]
        o[s] = quat(chest.T @ frame(a, f, False)), fold(a, f)
    for s in ('rf', 'lf'):
        v = p[s]
        if v[0] == 'air':
            o[s] = 'air', quat(hips.T @ frame(v[1], v[2], True)), fold(v[1], v[2]), float(v[3]) if len(v) > 3 else 25.0
        else:
            o[s] = 'on', np.array(list(v) + [0] * (4 - len(v)), float)
    return o


def leg_solve(pose, side, foot, prior):
    """The angles that put this foot's sole at (right, forward, heel lifted, sole raised) under the pose's hips."""
    x, f, heel, up = foot
    want = np.array([-x, 24.0 - up, -f])
    base = {k: v for k, v in pose.items() if k in ('root', 'hips')}

    def res(a):
        base[side + 'Thigh'], base[side + 'Shin'], base[side + 'Foot'] = {'rot': [a[0], 0, a[1]]}, {'rot': [a[2], 0, 0]}, {'rot': [a[3], 0, 0]}
        m = np.eye(4)
        for b in ('root', 'hips', side + 'Thigh', side + 'Shin', side + 'Foot'):
            par = ik.PARENT[b]
            t = np.eye(4)
            t[:3, :3] = ik.rot(base.get(b, {}).get('rot', (0, 0, 0)))
            t[:3, 3] = np.array(ik.REST[b]) - (np.array(ik.REST[par]) if par else 0) - np.array(base.get(b, {}).get('pos', (0, 0, 0)))
            m = m @ t
        toe, hl = (m @ np.array([0, 2, -2, 1]))[:3], (m @ np.array([0, 2, 2, 1]))[:3]
        return np.concatenate([(toe + hl) / 2 - want - np.array([0, -heel / 2, 0]), [0.6 * (toe[1] - hl[1] - heel)], 0.01 * (a - prior)])
    a = ik._least(res, np.array(prior, float), np.array([-125.0, -40, 0, -80]), np.array([80.0, 40, 145, 70]))
    return np.array(a.x, float)


def bake(keys, times, live=None, lead=1.0):
    """[(t, Pose, ease)] -> [(t, bones)]. ``live(t)`` adds small turns: {'chest': (x,y,z), 'R': (x,y,z), ...}."""
    ks = [(t, solved(p), e) for t, p, e in keys]
    near = {}
    out = []

    def seg(t):
        for (t0, a, _), (t1, b, e) in zip(ks, ks[1:]):
            if t <= t1:
                return a, b, EASE[e](max(0.0, min(1.0, (t - t0) / max(1e-6, t1 - t0))))
        return ks[-1][1], ks[-1][1], 1.0
    first, last = keys[0][0], keys[-1][0]
    for t in times:
        k = min(1, (t - first) / 40.0, max(0, (last - t)) / 40.0) * lead
        at = lambda part: seg(min(last, max(first, t + LEAD[part] * k)))  # noqa: E731
        add = live(t) if live else {}
        g = lambda n: np.array(add.get(n, (0, 0, 0)), float)  # noqa: E731

        def vec(name, part):
            a, b, u = at(part)
            return a[name] + (b[name] - a[name]) * u + g(name)
        p = {}
        rr, pos = vec('rr', 'rr'), vec('root', 'root')
        a, b, u = at('root')
        v = np.array([0, -(a['pivot'] + (b['pivot'] - a['pivot']) * u), 0])
        pos = pos + ik.rot(rr) @ v - v
        p['root'] = {'pos': list(pos)}
        if np.abs(rr).max() > 1e-6:
            p['root']['rot'] = list(rr)
        p['hips'], p['chest'], p['head'] = {'rot': list(vec('hips', 'hips'))}, {'rot': list(vec('chest', 'chest'))}, {'rot': list(vec('head', 'head'))}
        for s, side in (('R', 'right'), ('L', 'left')):
            a, b, u = at('arm')
            m = mat(slerp(a[s][0], b[s][0], u)) @ ik.rot(g(s))
            near[s] = euler(m, near.get(s, (-60, 0, 0)))
            p[side + 'Arm'] = {'rot': near[s]}
            a, b, u = at('fore')
            p[side + 'Forearm'] = {'rot': [-min(150, a[s][1] + (b[s][1] - a[s][1]) * u + g(s + 'f')[0]), 0, 0]}
            p[side + 'Hand'] = {'rot': list(vec('rh' if s == 'R' else 'lh', 'hand'))}
        for s, side in (('rf', 'right'), ('lf', 'left')):
            a, b, u = at('leg')

            def angles(e):
                if e[0] == 'air':
                    return mat(e[1]), e[2], e[3]
                pr = near.get(s + 'on', np.array([-15, 3 if s == 'rf' else -3, 30, -15.0]))
                f = e[1].copy()
                near[s + 'on'] = r = leg_solve(p, side, f, pr)
                return ik.rot((r[0], 0, r[1])), r[2], r[3]
            if a[s][0] == b[s][0] == 'on':
                f0, f1 = a[s][1], b[s][1]
                f = f0 + (f1 - f0) * u
                f[3] += min(1.8, math.hypot(*(f0 - f1)[:2]) * 0.35) * sin(pi * u)
                m, sh, ft = angles(('on', f))
            elif u <= 0 or u >= 1:
                m, sh, ft = angles((a if u <= 0 else b)[s])
            else:
                x, y = angles(a[s]), angles(b[s])
                m, sh, ft = mat(slerp(quat(x[0]), quat(y[0]), u)), x[1] + (y[1] - x[1]) * u, x[2] + (y[2] - x[2]) * u
            m = m @ ik.rot(g(s))
            near[s] = euler(m, near.get(s, (-15, 0, 0)))
            p[side + 'Thigh'], p[side + 'Shin'], p[side + 'Foot'] = {'rot': near[s]}, {'rot': [max(0, sh + g(s + 's')[0]), 0, 0]}, {'rot': [ft, 0, 0]}
        out.append((t, p))
    return out


def lowest(p):
    """How far the lowest corner of the feet is above the floor (px)."""
    w = ik.fk(p)
    return min(24 - (w[s + 'Foot'] @ np.array([x, 2, z, 1]))[1] for s in ('right', 'left') for x in (-2, 2) for z in (-2, 2))


def write(group, name, meta, baked, contact=()):
    d = {'name': name}
    d.update(meta)
    d['keys'] = []
    for t, p in baked:
        k = {'t': int(round(t))}
        if t in contact:
            k['marker'] = 'contact'
        k['bones'] = {b: {**{c: [round(float(x), 2) for x in v] for c, v in ch.items()}, 'ease': 'LINEAR'} for b, ch in p.items()}
        d['keys'].append(k)
    with open(os.path.join(ANIMS, group, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')
