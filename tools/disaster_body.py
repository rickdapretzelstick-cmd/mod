#!/usr/bin/env python3
"""What the three disasters (Jogo, Hanami, Dagon) have in common: a man's skeleton, the Finger Bearer's (tools/voxel_finger_bearer.py), so that
everything that makes that one alive (client/bearer/Alive, tools/finger_bearer_moves.py) is theirs as well. Each of them has its own head, trunk,
clothes and colours. Its legs are always the same length in here; how tall it is in the game is client/disaster's business."""
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_finger_bearer as fb  # noqa: E402
import voxel_rika as R  # noqa: E402
from voxel_rika import Part  # noqa: E402
from gen_bullet_train import ASSETS  # noqa: E402


def ramps(**of):
    """{name of a colour of fb's: eight shades}"""
    R.RAMPS = {getattr(fb, k): np.array([[int(h[i:i + 2], 16) for i in (0, 2, 4)] for h in v.split()], float) for k, v in of.items()}


def grown(part, k, about=(0, 0, 0), to=None, cell=None):
    """The whole of it, k times as large, {about} being where {to} is then."""
    a = np.array(about, float)
    b = a if to is None else np.array(to, float)
    out = Part((part.lo - a) * k + b, (part.hi - a) * k + b)
    back = lambda f: (lambda p: f((p - b) / k + a) * k)  # noqa: E731
    same = lambda t: (lambda p: t((p - b) / k + a))  # noqa: E731
    out.forms = [(c, back(f), same(t) if callable(t) else t) for c, f, t in part.forms]
    out.cell = part.cell * k if cell is None else cell
    return out


def toned(part, more, only=None):
    """With something more painted on it."""
    def add(t):
        return lambda p: (0 if t is None else t(p) if callable(t) else t) + more(p)
    part.forms = [(c, f, add(t) if only is None or c == only else t) for c, f, t in part.forms]
    return part


def painted(part, what, where, tone=0.0, skin=None):
    """Another colour where {where} is below 0, a hair's breadth proud of it."""
    forms = [f for c, f, _ in part.forms if skin is None or c == skin]
    part.add(what, lambda p: np.maximum(np.min([f(p) for f in forms], 0) - .02, where(p)), tone)
    return part


def sculpt(at, rest, trunk, limbs, hang=(), face=(), digits=None, loose=()):
    """trunk: {bone: part} of what stands where it is modelled. limbs: {arm, forearm, hand, leg, shin, foot: part, or how to make one of a length},
    left ones. hang: (name, on, where, part). face: the same, for what turns in its head. loose: (name, on, where, part, towards) for what has a length."""
    bones, parts, same = {'root': ((0, 0, 0), (0, 0, 0), None)}, {}, np.eye(3)

    def bone(n, where, up, turn=(0, 0, 0)):
        bones[n] = (tuple(float(v) for v in where), turn, up)
    for n, up in (('body', 'root'), ('torso', 'body'), ('neck', 'torso'), ('head', 'neck'), ('jaw', 'head')):
        bone(n, at[n], up, rest.get(n, (0, 0, 0)))
    for n, p in trunk.items():
        if n not in bones:
            bone(n, at['jaw'], 'jaw' if n.endswith('low') else 'head')
        parts[n] = (p, None, None)
    for n, up, where, p in tuple(hang) + tuple(face):
        bone(n, where, up)
        parts[n] = (p, same, np.array(where, float))
    for n, up, where, p, to in loose:
        bone(n, where, up)
        parts[n] = (p, R.along(np.array(where, float), np.array(to, float)), np.array(where, float))
    for s, m in (('left', 1), ('right', -1)):
        put = (lambda q: q) if m > 0 else fb._mirror
        a = {k[:-5]: np.array(v, float) * (m, 1, 1) for k, v in at.items() if k.endswith('_left')}
        r = {k[:-5]: (v[0], v[1] * m, v[2] * m) for k, v in rest.items() if k.endswith('_left')}
        bone('arm_' + s, a['arm'], 'torso', r['arm'])
        bone('forearm_' + s, a['forearm'], 'arm_' + s, r['forearm'])
        bone('wrist_' + s, a['hand'], 'forearm_' + s)
        bone('hand_' + s, a['hand'], 'wrist_' + s, r['hand'])
        for n, b in (('arm', 'forearm'), ('forearm', 'hand')):
            parts[n + '_' + s] = (put(limbs[n](float(np.linalg.norm(a[n] - a[b])))), R.along(a[n], a[b]), a[n])
        parts['hand_' + s] = (put(limbs['hand']()), same, a['hand'])
        big = limbs.get('big', 1.0)
        was = fb.AT['hand_left']
        fb.AT['hand_left'] = at['hand_left']
        for n, (w, up, how, b) in fb.fingers(s).items():
            w, b = [a['hand'] + (np.array(v) - a['hand']) * big for v in (w, b)]
            bone(n, w, up)
            parts[n] = (put(grown((digits or fb.digit)(*how), big)), R.along(w, b), w)
        fb.AT['hand_left'] = was
        bone('leg_' + s, a['leg'], 'body', r['leg'])
        bone('shin_' + s, a['shin'], 'leg_' + s, r['shin'])
        parts['leg_' + s] = (put(limbs['leg']()), same, a['leg'])
        parts['shin_' + s] = (put(limbs['shin']()), same, a['shin'])
        ankle = a['shin'] + np.array(fb.ANKLE) * (m, 1, 1)
        bone('foot_' + s, ankle, 'shin_' + s)
        parts['foot_' + s] = (put(limbs['foot']()), same, ankle)
    return bones, parts


def chest(p, breast=1.25):
    """A great deal of man, from his hips to his collar: what is laid over what, with a line between. (Only its form.)"""
    ball, curve, rod, over, join = R.ball, R.curve, R.rod, fb.over, R.join
    y = p[:, 1]
    p = np.stack([p[:, 0], np.where(y > 19.2, 18 + (y - 19.2) / fb.TALL, y - fb.HIPS), p[:, 2]], 1)
    q = fb.sym(p)
    d = join(ball(p, (0, 23.0, .4), (3.5, 3.4, 2.4)), rod(p, (0, 18.0, .35), (0, 20.4, .4), 2.15, 2.25), k=1.0)
    d = join(d, rod(p, (0, 25.0, .45), (0, 26.9, .3), 1.9, 1.5), k=.7)
    d = over(d, curve(q, [(2.9, 24.6, 1.1), (3.35, 22.9, .9), (2.1, 19.8, .6)], [1.0, 1.25, .45]))                        # the wings of its back
    d = over(d, join(ball(q, (1.75, 24.0, -1.35), (1.85, 1.45, breast)), ball(q, (2.9, 24.35, -.95), (1.15, 1.1, breast * .84)), k=.4))      # its breast
    d = over(d, curve(q, [(.9, 27.3, .7), (1.7, 26.2, .8), (3.9, 25.2, .5)], [.8, 1.0, .7]))                                     # neck to shoulder
    d = over(d, curve(q, [(.45, 25.6, -1.5), (1.9, 25.85, -1.2), (3.5, 25.7, .1)], [.28, .28, .3]))
    for y0, y1, w, z in ((22.0, 21.4, .86, -1.80), (20.9, 20.3, .82, -1.86), (19.8, 19.1, .76, -1.78), (18.6, 17.2, .62, -1.60)):
        d = over(d, rod(q, (w, y0, z), (w * .94, y1, z), .58 * w / .86, .56 * w / .86))
    for i in range(4):
        d = over(d, rod(q, (1.7 - .02 * i, 21.9 - .95 * i, -1.55 + .06 * i), (2.9 - .18 * i, 22.9 - .95 * i, -.25 + .08 * i), .34, .42))
    d = over(d, curve(q, [(1.95, 19.5, -.8), (2.05, 18.5, -.55), (1.6, 17.2, -.95)], [.55, .7, .45]))
    d = over(d, ball(q, (1.8, 24.0, 1.9), (1.5, 1.9, .85)))
    return over(d, curve(q, [(.6, 25.6, 2.1), (.68, 22, 2.35), (.76, 18.2, 1.8)], [.5, .68, .72]))


def strokes(part, what, much=.5, f=.55, seed=0.0, tone=-.35, skin=None, edge=0.0):
    """Marks as from a brush that was pressed down and let run: long down the muscle, thick in the middle, forked here and there."""
    def where(p):
        w = p + .55 * np.stack([np.sin(p[:, 1] * .9 + seed), np.sin(p[:, 0] * 1.1 + seed * 2), np.sin(p[:, 1] * .7 + 2 * seed)], 1)
        a = np.sin(w[:, 0] * 2.3 * f / .55 + seed * 3) * np.cos(w[:, 2] * 2.1 * f / .55 + seed) + .55 * np.sin(w[:, 1] * 1.15 + 1.7 * w[:, 0] + seed * 5) + .25 * np.sin(w[:, 1] * 2.9 - 2.2 * w[:, 2] + seed)
        return (1 - much) * 1.9 - a + edge
    return painted(part, what, where, tone, skin)


LEGS = {'leg_left': fb.AT['leg_left'], 'shin_left': fb.AT['shin_left'], 'body': fb.AT['body']}
REST = {'arm_left': (6, 0, 7), 'forearm_left': (12, 0, -4), 'leg_left': (-3, -5, 3), 'shin_left': (5, 0, -2), 'hand_left': (0, 78, 0)}


def lid(r, upper, ink_, rest=30, cell=.07):
    """A fold of skin that goes round an eye of that size with it. At {rest} degrees off the middle it is where he wears it; turned down it is shut,
    and rolled over to one side it says what he thinks (DisasterRenderer.face)."""
    from voxel_rika import Part, step
    m = 1 if upper else -1
    edge = lambda p: rest * np.sqrt(np.clip(1 - (np.abs(p[:, 0]) / (r * .96)) ** 2, 0, 1)) - 2  # noqa: E731
    angle = lambda p: np.degrees(np.arctan2(p[:, 1] * m, -p[:, 2]))  # noqa: E731

    def shell(p):
        return np.max([np.abs(np.linalg.norm(p, axis=1) - r - .09) - .08, (edge(p) - angle(p)) / 60 * r, (angle(p) - 105) / 60 * r, np.abs(p[:, 0]) - r * 1.02], 0)
    q = Part((-r - .2,) * 3, (r + .2,) * 3).add(ink_, shell, lambda p: .02 - .6 * step(9, 3, angle(p) - edge(p)))
    q.cell = cell
    return q


def main(name, make, cell=.19):
    """Writes it, or draws it: --sheet OUT.png [clip times [yaws]] [--face y zoom]."""
    fb.NAME, fb.sculpt, fb.CELL = name, make, cell
    R.CELL_WAS = R.CELL
    m, rgb, used, count = fb.model()
    print(len(m['elements']), 'faces', used, 'rows used', sorted(count.items(), key=lambda t: -t[1])[:9])
    v = sys.argv
    if '--sheet' in v:
        v = v[v.index('--sheet') + 1:]
        face = False
        if '--face' in v:
            i = v.index('--face')
            face = (float(v[i + 2]), (0, float(v[i + 1]), 0))
            v = v[:i]
        poses = [{}]
        if len(v) > 2:
            clip = json.load(open(os.path.join(ASSETS, 'animations', name, name + '_' + v[1] + '.json')))
            poses = [fb.sampled(clip, int(t)) for t in v[2].split(',')]
        yaws = v[3] if len(v) > 3 else v[1] if len(v) == 2 else '0,-40,180'
        fb.picture(m, rgb, v[0], poses, [int(y) for y in yaws.split(',')], zoom=46.0, face=face)
        return
    f = os.path.join(ASSETS, 'models/bb/%s.bbmodel' % name)
    json.dump(m, open(f, 'w'), separators=(',', ':'))
    # (One plain white spot, for what has a colour of its own.)
    rgb.putpixel((rgb.width - 1, rgb.height - 1), (255,) * len(rgb.getbands()))
    rgb.save(os.path.join(ASSETS, 'textures/entity/%s.png' % name), optimize=True)
    print(os.path.getsize(f), 'bytes')
