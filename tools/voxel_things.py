#!/usr/bin/env python3
"""The Broken Mile's van and the things of The Last Course (table, chair, stools, jar, dryer, pole), carved out of small cubes: as tools/voxel_train.py
does the train, from the smooth ones tools/gen_van.py and tools/gen_diner.py made.
Run: python3 -B tools/voxel_things.py [preview folder]"""
import os
import struct
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import voxel_train as V  # noqa: E402

T = V.T
CELLS = {'van': {'van': .08, 'wheel': .045},
         'diner': {'table': .04, 'setting': .02, 'jar': .02, 'lid': .0156, 'chair': .035, 'clamp': .02, 'dryer': .04, 'stool': .03, 'caps': .022, 'pole': .02}}


def read(name, sx, sy):
    b, o, parts = open(os.path.join(T.ASSETS, 'meshes', name + '.bin'), 'rb').read(), 4, {}
    for _ in range(struct.unpack('>i', b[:4])[0]):
        n = struct.unpack_from('>H', b, o)[0]
        part, o = b[o + 2:o + 2 + n].decode(), o + 2 + n
        count, o = struct.unpack_from('>i', b, o)[0], o + 4
        for _ in range(count):
            how, o, cs = b[o], o + 1, []
            for _ in range(4):
                cs.append(struct.unpack_from('>3h3b2H', b, o))
                o += 13
            parts.setdefault(part, []).append((how, [np.array(c[:3]) / 1024 for c in cs], [np.array(c[3:6]) / 127 for c in cs], [(c[6] / 65535 * sx, c[7] / 65535 * sy) for c in cs]))
    return parts


def square(f):
    i = Image.open(f).convert('RGBA')
    m = max(i.size)
    o = Image.new('RGBA', (m, m))
    o.paste(i, (0, 0))
    return o, i.width / m, i.height / m


for name, cells in CELLS.items():
    folder = os.path.join(T.ASSETS, 'textures/entity/sanctum')
    tex, sx, sy = square(os.path.join(folder, name + '.png'))
    lit = os.path.join(folder, name + '_glow.png')
    glow = square(lit)[0] if os.path.exists(lit) else Image.new('RGBA', tex.size)
    T.PARTS.clear(), T.PARTS.update(read(name, sx, sy))
    T.AW = tex.width
    V.GRID = {p: ((c,) * 3, (0, 0, 0)) for p, c in cells.items()}
    A, G = np.asarray(tex, float), np.asarray(glow, float)
    final, rgb, gl = V.build({p: (np.array(V.GRID[p][0]), np.zeros(3), V.carve(p, A, G)) for p in cells}, 'voxel_' + name, 'voxel_' + name, 'textures/entity/sanctum', 512)
    if not os.path.exists(lit):
        os.remove(os.path.join(folder, 'voxel_%s_glow.png' % name))
    if len(sys.argv) > 1:
        T.AW = 512
        looks = [('van', (5, 2.6, -4.5), (0, 1, 0), 40)] if name == 'van' else [('chair', (1.8, 1.7, -2), (0, .7, 0), 42), ('table', (1.5, 1.7, -1.6), (0, .6, 0), 42), ('dryer', (3, 2.5, -4), (0, 1.7, 0), 50), ('stool', (1, 1, -1.1), (0, .4, 0), 45)]
        for part, eye, to, fov in looks:
            T.PARTS.clear(), T.PARTS.update({'car': final[part]})
            T.look(rgb, gl, eye, to, os.path.join(sys.argv[1], 'voxel_%s.png' % part), fov, (480, 400))
