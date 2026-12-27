#!/usr/bin/env python3
"""
The second pass over Rika's rig (after tools/rika_rig_joints.py): what was one stiff piece and should have been several.

    <side>_finger_N  -> <side>_knuckle_N -> <side>_claw_N        <side>_thumb -> <side>_thumb_claw
    <side>_crest_N   -> <side>_strand_N_1 -> .. _2 -> .. _3 -> .. _4      (the long hair: five lengths, each hung off the last)

Nothing about how she looks changes: the cubes stay where they were and every bone keeps its name and pivot, so every clip
that existed plays as it did. Each new joint sits where the two pieces meet. A clip that says nothing about them still gets
them: client/render/RikaRenderer.joint curls them after the finger they belong to.

    python3 tools/rika_fine_joints.py      # rewrites src/main/resources/assets/jjk/models/bb/rika.bbmodel in place (once)
"""
import copy
import json
import math
import os
import sys
import uuid

import numpy as np

PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'models', 'bb', 'rika.bbmodel')


def ends(e):
    """The middles of a piece's two ends, along its longest side, where they really are."""
    rx, ry, rz = [math.radians(v) for v in e.get('rotation', [0, 0, 0])]
    cz, sz, cy, sy, cx, sx = math.cos(rz), math.sin(rz), math.cos(ry), math.sin(ry), math.cos(rx), math.sin(rx)
    r = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    a, b, o = np.array(e['from'], float), np.array(e['to'], float), np.array(e.get('origin', [0, 0, 0]), float)
    mid, k = (a + b) / 2, int(np.argmax(b - a))
    out = []
    for v in (a[k], b[k]):
        p = mid.copy()
        p[k] = v
        out.append(o + r @ (p - o))
    return out


def meet(a, b):
    """Where the second piece hangs off the first."""
    p, q = min(((x, y) for x in ends(a) for y in ends(b)), key=lambda t: np.linalg.norm(t[0] - t[1]))
    return [round(float(v), 3) for v in (p + q) / 2]


def chain(bone, els, names):
    """Hangs every piece of {@code bone} after the first off the one before it."""
    pieces, at = [c for c in bone['children'] if isinstance(c, str)], bone
    for name, before, piece in zip(names, pieces, pieces[1:]):
        g = copy.deepcopy(bone)
        g.update(name=name, origin=meet(els[before], els[piece]), rotation=[0, 0, 0], uuid=str(uuid.uuid4()), children=[piece])
        bone['children'].remove(piece)
        at['children'].append(g)
        at = g


def main():
    d = json.load(open(PATH))
    els = {e['uuid']: e for e in d['elements']}
    bones = {}

    def collect(o):
        for c in o.get('children', []):
            if isinstance(c, dict):
                bones[c['name']] = c
                collect(c)

    collect(d['outliner'][0])
    if 'right_knuckle_1' in bones:
        sys.exit('rika.bbmodel already has these joints')
    for s in ('right', 'left'):
        for i in range(1, 5):
            chain(bones[f'{s}_finger_{i}'], els, [f'{s}_knuckle_{i}', f'{s}_claw_{i}'])
        chain(bones[f'{s}_thumb'], els, [f'{s}_thumb_claw'])
        for i in range(5):
            chain(bones[f'{s}_crest_{i}'], els, [f'{s}_strand_{i}_{k}' for k in range(1, 5)])
    with open(PATH, 'w') as f:
        json.dump(d, f, separators=(',', ':'))
    print('rika.bbmodel: fingers, thumbs and hair jointed')


if __name__ == '__main__':
    main()
