#!/usr/bin/env python3
"""The blocks the disasters' domains are made of (disaster/DisasterDomain): textures, models, blockstates.
Run: python3 -B tools/gen_disaster_assets.py"""
import json
import math
import os
import random

from PIL import Image

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk')
hx = lambda s: tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))  # noqa: E731


def noise(r, cell):
    """Smooth, and the same on both sides of an edge."""
    n = 16 // cell
    g = [[r.random() for _ in range(n)] for _ in range(n)]

    def at(x, y):
        u, v = x / cell, y / cell
        i, j, f, k = int(u), int(v), u % 1, v % 1
        f, k = f * f * (3 - 2 * f), k * k * (3 - 2 * k)
        q = lambda a, b: g[b % n][a % n]  # noqa: E731
        return (q(i, j) * (1 - f) + q(i + 1, j) * f) * (1 - k) + (q(i, j + 1) * (1 - f) + q(i + 1, j + 1) * f) * k
    return at


def paint(name, seed, colors, cell=4, rough=.35, extra=None, light=0):
    r = random.Random(seed)
    n, im = noise(r, cell), Image.new('RGB', (16, 16))
    for y in range(16):
        for x in range(16):
            k = n(x, y) * (1 - rough) + r.random() * rough
            im.putpixel((x, y), hx(colors[min(len(colors) - 1, int(k * len(colors)))]))
    if extra:
        extra(im, r, n)
    im.save(os.path.join(A, 'textures/block', name + '.png'))
    faces = {d: {'texture': '#all', 'cullface': d} for d in ('north', 'south', 'east', 'west', 'up', 'down')}
    json.dump({'ambientocclusion': False, 'textures': {'all': 'jjk:block/' + name, 'particle': 'jjk:block/' + name},
               'elements': [{'from': [0, 0, 0], 'to': [16, 16, 16], 'faces': faces, 'light_emission': light, 'shade_direction_override': 'up'}]}, open(os.path.join(A, 'models/block', name + '.json'), 'w'))
    json.dump({'variants': {'': {'model': 'jjk:block/' + name}}}, open(os.path.join(A, 'blockstates', name + '.json'), 'w'))


def veins(im, r, n):
    """Where the rock has cracked, what is under it."""
    for y in range(16):
        for x in range(16):
            k = abs(math.sin(x * math.pi / 8 + 2.2 * n(x, y) * 3) + math.cos(y * math.pi / 8 + n(y, x) * 5))
            if k < .16:
                im.putpixel((x, y), hx('ffb13a' if k < .07 else 'e8561a'))
            elif k < .28:
                im.putpixel((x, y), hx('6a1f12'))


def blossom(im, r, n):
    for c, m in (('ffffff', 'ffd75e'), ('ffb9d4', 'fff0a0'), ('ffffff', 'ffd75e'), ('c7a6ff', 'fff0a0')):
        x, y = r.randrange(16), r.randrange(16)
        for d in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            im.putpixel(((x + d[0]) % 16, (y + d[1]) % 16), hx(c))
        im.putpixel((x, y), hx(m))


if __name__ == '__main__':
    paint('coffin_barrier', 1, ['120b0c', '1b1012', '24151a', '2c1a1a'], light=3)
    paint('coffin_floor', 2, ['1d1213', '271819', '33201f', '3d2724'], extra=veins, light=9)
    paint('grove_barrier', 3, ['fff6d2', 'fff1c0', 'ffeab0', 'fff9e2'], cell=8, rough=.1, light=14)
    paint('grove_floor', 4, ['4f9a3e', '5cab47', '6cbb52', '7ecb60'], extra=blossom, light=11)
    paint('shore_barrier', 5, ['63bdf2', '69c2f5', '72c8f7', '7accf8'], cell=8, rough=.08, light=14)
    paint('shore_floor', 6, ['ecd9a4', 'f2e1b0', 'f6e8bf', 'e5cf98'], light=12)
