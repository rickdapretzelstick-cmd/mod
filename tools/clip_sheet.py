#!/usr/bin/env python3
"""
Draws player clips frame by frame without the game, to judge a pose in a second:

    python3 tools/clip_sheet.py OUT.png yuji/divergent_punch common/light_1@0,60,100,150,220,400 [--view side|front|34|back] [--cell 150]

One row a clip (its times spread over it, or the ones given after @), one column a time. The right side is orange, the left is blue;
the line is the ground. Same skeleton as the client (tools/sword_ik.py's fk).
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sword_ik as ik  # noqa: E402
from anim_quality import ease  # noqa: E402

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations')
# Each bone's own box in its frame (px): from, to.
BOX = {'head': ((-4, -8, -4), (4, 0, 4)), 'chest': ((-4, -8, -2), (4, 0, 2)), 'hips': ((-4, -4, -2), (4, 0, 2)),
       'rightArm': ((-3, -2, -2), (1, 4, 2)), 'rightForearm': ((-2, 0, -2), (2, 4, 2)), 'rightHand': ((-2, 0, -2), (2, 2, 2)),
       'leftArm': ((-1, -2, -2), (3, 4, 2)), 'leftForearm': ((-2, 0, -2), (2, 4, 2)), 'leftHand': ((-2, 0, -2), (2, 2, 2)),
       'rightThigh': ((-2, 0, -2), (2, 6, 2)), 'rightShin': ((-2, 0, -2), (2, 4, 2)), 'rightFoot': ((-2, 0, -2), (2, 2, 2)),
       'leftThigh': ((-2, 0, -2), (2, 6, 2)), 'leftShin': ((-2, 0, -2), (2, 4, 2)), 'leftFoot': ((-2, 0, -2), (2, 2, 2))}
COL = {'head': (226, 184, 150), 'chest': (190, 60, 66), 'hips': (120, 44, 52)}
VIEW = {'front': 180, '34': 145, 'side': 90, 'back': -25, 'left': -90}


def poses():
    raw = {}
    for f in os.listdir(os.path.join(ROOT, 'poses')):
        raw.update(json.load(open(os.path.join(ROOT, 'poses', f))).get('poses', {}))
    return raw


POSES = poses()


def swap(b):
    return b.replace('right', '\0').replace('left', 'right').replace('\0', 'left')


def mirrored(bones):
    out = {}
    for b, c in bones.items():
        c = channels(c)
        n = {'rot': [c['rot'][0], -c['rot'][1], -c['rot'][2]]} if 'rot' in c else {}
        if 'pos' in c:
            n['pos'] = [-c['pos'][0], c['pos'][1], c['pos'][2]]
        out[swap(b)] = n
    return out


def channels(c):
    return {'rot': c} if isinstance(c, list) else {k: v for k, v in c.items() if k in ('rot', 'pos')}


def pose_of(name):
    mir = name.endswith('@mirror')
    d = POSES[name.replace('@mirror', '')]
    out = {}
    for e in ([d['extends']] if isinstance(d.get('extends'), str) else d.get('extends', [])):
        out.update(pose_of(e))
    out.update(d.get('bones', {k: v for k, v in d.items() if k != 'extends'}))
    return mirrored(out) if mir else out


def load(name):
    d = json.load(open(os.path.join(ROOT, name + '.json')))
    if 'mirrorOf' in d:
        src = d['mirrorOf']
        s, tr = load(src if '/' in src else os.path.dirname(name) + '/' + src)
        return dict(s, name=d['name']), {(swap(b), c): [(t, [v[0], -v[1], -v[2]] if c == 'rot' else [-v[0], v[1], v[2]], e) for t, v, e in k] for (b, c), k in tr.items()}
    tracks = {}
    for k in d['keys']:
        t = k['t'] if 't' in k else (k['f'] - d.get('refStart', 0)) * 1000 / d.get('fps', 50)
        bones = {}
        for p in ([k['pose']] if isinstance(k.get('pose'), str) else k.get('pose', [])):
            bones.update(pose_of(p))
        for b, c in k.get('bones', {}).items():
            bones[b] = c if isinstance(c, list) or b not in bones else {**channels(bones[b]), **c}
        for b, c in bones.items():
            e = c.get('ease') if isinstance(c, dict) else None
            for ch, v in channels(c).items():
                tracks.setdefault((b, ch), []).append((t, v, e or k.get('ease', 'EASE_IN_OUT')))
    return d, tracks


def sample(tracks, t):
    out = {}
    for (b, c), ks in tracks.items():
        v = ks[0][1] if t <= ks[0][0] else ks[-1][1]
        for (t0, a, _), (t1, z, e) in zip(ks, ks[1:]):
            if t0 < t <= t1:
                u = ease(e, (t - t0) / max(1e-6, t1 - t0))
                v = [x + (y - x) * u for x, y in zip(a, z)]
        out.setdefault(b, {})[c] = v
    return out


FACES = [(0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5)]


def draw(pose, size, view):
    im = Image.new('RGB', (size * 2, size * 2), (30, 31, 36))
    d = ImageDraw.Draw(im)
    s, a = size * 2 / 46.0, math.radians(VIEW[view])
    ca, sa = math.cos(a), math.sin(a)
    tilt = math.radians(8)

    def proj(p):
        x, y, z = p[0], p[1] - 24, p[2]
        x, z = ca * x + sa * z, -sa * x + ca * z
        y, z = y * math.cos(tilt) - z * math.sin(tilt), y * math.sin(tilt) + z * math.cos(tilt)
        return size + x * s, size * 1.72 + y * s, z
    for r in (8, 16):
        d.line([proj((r * math.cos(i / 16 * math.pi), 24, r * math.sin(i / 16 * math.pi)))[:2] for i in range(33)], fill=(62, 64, 72), width=2)
    d.line([proj((0, 24, 0))[:2], proj((0, 24, -16))[:2]], fill=(90, 92, 60), width=2)
    quads = []
    for b, m in ik.fk(pose).items():
        if b not in BOX:
            continue
        lo, hi = BOX[b]
        base = COL.get(b, (236, 150, 74) if b.startswith('right') else (92, 150, 232))
        if b.endswith(('Hand', 'Foot')):
            base = tuple(int(c * 0.72) for c in base)
        c = [(m @ np.array([x, y, z, 1]))[:3] for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]
        mid = sum(c) / 8
        for i, f in enumerate(FACES):
            q = [c[j] for j in f]
            n = np.cross(q[1] - q[0], q[2] - q[0])
            n = n / max(1e-9, np.linalg.norm(n))
            if n @ (sum(q) / 4 - mid) < 0:
                n = -n
            light = 0.55 + 0.25 * -n[1] + 0.2 * abs(n[2]) + (0.12 if b == 'head' and i == 4 else 0)
            pts = [proj(p) for p in q]
            col = tuple(int(min(255, v * light)) for v in base)
            if b == 'head' and i == 4:   # (the face)
                col = tuple(int(v * .8) for v in (255, 226, 190))
            quads.append((sum(p[2] for p in pts) / 4, [p[:2] for p in pts], col))
    for _, p, c in sorted(quads, key=lambda q: q[0]):
        d.polygon(p, fill=c, outline=tuple(v // 2 for v in c))
    return im.resize((size, size), Image.LANCZOS)


def main():
    a = sys.argv[1:]
    out, cell, view, names = a[0], 150, '34', []
    i = 1
    while i < len(a):
        if a[i] in ('--view', '--cell'):
            view, cell = (a[i + 1], cell) if a[i] == '--view' else (view, int(a[i + 1]))
            i += 1
        else:
            names.append(a[i])
        i += 1
    rows = []
    for n in names:
        n, _, ts = n.partition('@')
        clip, tr = load(n)
        ks = sorted({k[0] for v in tr.values() for k in v})
        end = clip.get('duration', ks[-1])
        ts = [float(t) for t in ts.split(',')] if ts else [end * k / 9 for k in range(10)]
        rows.append([(n if k == 0 else '', t, draw(sample(tr, t), cell, view)) for k, t in enumerate(ts)])
    sheet = Image.new('RGB', (cell * max(map(len, rows)), cell * len(rows)))
    d = ImageDraw.Draw(sheet)
    for y, r in enumerate(rows):
        for x, (n, t, im) in enumerate(r):
            sheet.paste(im, (x * cell, y * cell))
            d.text((x * cell + 4, y * cell + 2), ('%s  ' % n if n else '') + '%d' % t, fill=(235, 235, 235))
    sheet.save(out)


if __name__ == '__main__':
    main()
