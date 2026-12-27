#!/usr/bin/env python3
"""Moon on Still Water's textures: the pale moon (a disc of 48 texels, a little of the square left round it so it can be cut
along any line) and the domain's black water and black walls. Run from anywhere; writes into src/main/resources."""
import math
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/jjk/textures')
N = 72
R = 0.68 * N / 2          # (StillMoonRenderer.DISC: the disc's share of the square)

rnd = random.Random(1307)
SEAS = [(-7, -8, 7.5), (2, -11, 5), (-11, 1, 5), (6, -3, 4), (-3, 5, 3.5), (9, 6, 3)]
PITS = [(rnd.uniform(-18, 18), rnd.uniform(-18, 18), rnd.uniform(1.2, 2.6)) for _ in range(13)]


def moon():
    im = Image.new('RGBA', (N, N))
    px = im.load()
    for y in range(N):
        for x in range(N):
            dx, dy = x + 0.5 - N / 2, y + 0.5 - N / 2
            d = math.hypot(dx, dy)
            if d > R:
                continue
            v = 1.0 - 0.13 * (d / R) ** 3
            for sx, sy, sr in SEAS:
                k = math.hypot(dx - sx, dy - sy) / sr
                if k < 1.15:
                    v -= 0.13 * min(1, (1.15 - k) * 3)
            for sx, sy, sr in PITS:
                k = math.hypot(dx - sx, dy - sy) / sr
                if k < 1:
                    v -= 0.08
                elif k < 1.4 and dx + dy < sx + sy:
                    v += 0.05
            v = round(max(0.55, min(1.0, v)) * 14) / 14
            px[x, y] = (round(238 * v), round(243 * v), round(255 * min(1, v * 1.02)), 255)
    os.makedirs(os.path.join(OUT, 'entity'), exist_ok=True)
    im.save(os.path.join(OUT, 'entity/still_moon.png'))


def block(name, base, spread):
    im = Image.new('RGBA', (16, 16))
    r = random.Random(name)
    im.putdata([tuple(c + r.randint(0, spread) for c in base) + (255,) for _ in range(256)])
    im.save(os.path.join(OUT, 'block', name + '.png'))


moon()
block('moon_barrier', (1, 1, 3), 0)
block('moon_floor', (5, 7, 12), 1)
