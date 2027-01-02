#!/usr/bin/env python3
"""Builds the small places the fighters' items rest in (docs/RESTS.md, rest/Rest.java): their templates, the pedestal, and what closes in. Run: python3 -B tools/gen_rests.py

As in gen_sanctums.py: a place's own coordinates, y 0 is where feet stand on the ground outside, one comes in along +z."""
import json
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from gen_lairs import LEAVES, filler, joined, light, log, slab, stair, wall
from gen_sanctums import Build

RES = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'src/main/resources/assets/jjk')


def finger_rest():
    """A shrine nobody was ever meant to pray at: a gate that has come down on one side, two steps up to a floor of old stone, and under what is
    left of a roof the one thing it was all built to keep in. The hole in the roof is right over it."""
    b, R = Build(), random.Random(414)
    fill = filler(b)
    X, Z0, Z1, H = 9, -11, 9, 14
    STONE = lambda: R.choices(['stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks', 'andesite', 'cobblestone'], [8, 6, 4, 2, 2])[0]
    PATH = lambda: R.choices(['polished_andesite', 'andesite', 'stone', 'gravel', 'cracked_stone_bricks'], [6, 4, 3, 2, 2])[0]
    WILD = lambda: R.choices(['grass_block[snowy=false]', 'podzol[snowy=false]', 'coarse_dirt', 'moss_block', 'rooted_dirt'], [5, 5, 4, 3, 2])[0]
    fill(-X, -4, Z0, X, -2, Z1, 'dirt'), fill(-X, 0, Z0, X, H, Z1, 'air'), fill(-X, -1, Z0, X, -1, Z1, WILD)

    # ---- the way in
    for z in range(Z0, -5):
        for x in (-1, 0, 1):
            if R.random() < 0.88 or x == 0:
                b.set(x, -1, z, PATH())
    # The gate: one post whole; the other snapped off, and the beam down on that side.
    red, black = 'stripped_mangrove_log', 'polished_blackstone'
    for x in (-3, 3):
        b.set(x, 0, -9, black)
        for y in range(1, 7 if x < 0 else 3):
            b.set(x, y, -9, log(red))
    b.set(3, 3, -9, 'mangrove_fence[east=false,north=false,south=false,waterlogged=false,west=false]')
    for i, x in enumerate(range(-5, 2)):
        b.set(x, 7 if i < 3 else 6 if i < 5 else 5, -9, log(red, 'x')), b.set(x, 8 if i < 3 else 7 if i < 5 else 6, -9, slab('polished_blackstone_brick', 'bottom'))
    for x, y in ((-2, 5), (-1, 5), (0, 4)):
        b.set(x, y, -9, log(red, 'x') if y == 5 else 'air')
    for x, z in ((3, -7), (4, -7), (5, -7), (2, -8)):
        b.set(x, 0, z, log(red, 'x'))
    b.set(6, 0, -7, slab('polished_blackstone_brick')), b.set(4, 1, -7, slab('polished_blackstone_brick'))
    # What hangs from the beam still.
    for x, n, top in ((-4, 2, 6), (-1, 1, 4), (1, 2, 4)):
        for i in range(n):
            b.set(x, top - i, -9, f'pale_hanging_moss[tip={"true" if i == n - 1 else "false"}]')

    # Two lanterns of stone, one of them on its side; two beasts on their posts, one without a head.
    for x, up in ((-3, True), (3, False)):
        z = -6
        if up:
            b.set(x - 1, 0, z, 'chiseled_stone_bricks'), b.set(x - 1, 1, z, wall('stone_brick')), b.set(x - 1, 2, z, 'soul_lantern[hanging=false,waterlogged=false]'), b.set(x - 1, 3, z, slab('stone_brick'))
        else:
            b.set(x + 4, 0, z + 1, log('polished_basalt', 'x')), b.set(x + 3, 0, z + 1, 'chiseled_stone_bricks')
    for x, head in ((-6, False), (6, True)):
        b.set(x, 0, -4, 'polished_andesite'), b.set(x, 1, -4, stair('andesite', 'south')), b.set(x, 1, -3, 'andesite'), b.set(x, 2, -3, wall('andesite'))
        if head:
            b.set(x, 2, -4, slab('andesite', 'top'))
            b.set(x, 3, -3, slab('polished_andesite'))

    # ---- the floor: two courses up, a step all round, its front worn through the middle
    for x in range(-6, 7):
        for z in range(-5, 8):
            d = max(abs(x), abs(z - 1))
            if d <= 6:
                b.set(x, -1, z, STONE())
                if d == 6:
                    edge = ('south' if z == -5 else 'north' if z == 7 else 'east' if x == -6 else 'west')
                    if R.random() < 0.9:
                        b.set(x, 0, z, STONE() if abs(x) == 6 and abs(z - 1) == 6 else stair(R.choice(['stone_brick', 'stone_brick', 'mossy_stone_brick', 'cobblestone']), edge))
                else:
                    b.set(x, 0, z, STONE())
                    if d == 5:
                        edge = ('south' if z == -4 else 'north' if z == 6 else 'east' if x == -5 else 'west')
                        b.set(x, 1, z, STONE() if abs(x) == 5 and abs(z - 1) == 5 else stair(R.choice(['stone_brick', 'mossy_stone_brick', 'andesite']), edge))
                    else:
                        b.set(x, 1, z, R.choices(['polished_deepslate', 'deepslate_tiles', 'cracked_deepslate_tiles', 'polished_andesite'], [5, 4, 3, 1])[0])
    # A ring let into the floor round what stands in the middle of it, and the lines that run to it.
    for x in range(-4, 5):
        for z in range(-3, 6):
            r = math.hypot(x, z)
            if 2.4 < r < 3.4:
                b.set(x, 1, z, 'crying_obsidian' if (x + z) % 4 == 0 else 'obsidian')
            elif r <= 1.5:
                b.set(x, 1, z, 'chiseled_deepslate' if r == 0 else 'polished_blackstone_bricks' if R.random() < 0.7 else 'cracked_polished_blackstone_bricks')
    b.set(0, 2, 0, 'jjk:sealed_pedestal')

    # ---- four posts, and as much of a roof as there is
    for x, z, h in ((-4, -3, 7), (4, -3, 7), (-4, 5, 7), (4, 5, 4)):
        b.set(x, 2, z, 'polished_blackstone')
        for y in range(3, h + 1):
            b.set(x, y, z, log('stripped_dark_oak_log'))
    b.set(4, 5, 5, 'dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]')
    gone = lambda x, z: math.hypot(x - 0.5, z - 1) < 2.3 or x + (z - 1) > 5 or R.random() < 0.05
    for i in range(4):
        r, y = 6 - i, 8 + i
        for x in range(-r, r + 1):
            for z in range(1 - r, 1 + r + 1):
                d = max(abs(x), abs(z - 1))
                if d != r or gone(x, z):
                    continue
                corner = abs(x) == r and abs(z - 1) == r
                face = 'south' if z == 1 - r else 'north' if z == 1 + r else 'east' if x == -r else 'west'
                b.set(x, y, z, slab('deepslate_tile') if corner and i == 0 else 'deepslate_tiles' if corner else stair('deepslate_tile', face))
                if i and R.random() < 0.9:
                    b.set(x, y - 1, z, slab('dark_oak', 'top') if i < 3 else 'dark_oak_planks')
    # Beams from post to post under it.
    for t in range(-3, 4):
        b.set(t, 7, -3, log('stripped_dark_oak_log', 'x'))
        if t < 2:
            b.set(t, 7, 5, log('stripped_dark_oak_log', 'x'))
        b.set(-4, 7, t + 1, log('stripped_dark_oak_log', 'z'))
        if t < 1:
            b.set(4, 7, t + 1, log('stripped_dark_oak_log', 'z'))
    # The ropes it is tied in by, from the posts in to the middle: chains now, and what the wind has left of the paper on them.
    for (x, z) in ((-4, -3), (4, -3), (-4, 5)):
        sx, sz = (1 if x < 0 else -1), (1 if z < 0 else -1)
        b.set(x + sx, 6, z, 'iron_chain[axis=x,waterlogged=false]'), b.set(x, 6, z + sz, 'iron_chain[axis=z,waterlogged=false]')
        b.set(x + 2 * sx, 6, z, f'pale_hanging_moss[tip=true]')
    for x, n in ((-2, 2), (-1, 1), (2, 3), (3, 1)):
        for i in range(n):
            b.set(x, 6 - i, -3, f'pale_hanging_moss[tip={"true" if i == n - 1 else "false"}]')
    # The back wall, what stands of it.
    for x in range(-3, 4):
        h = (4, 4, 3, 2, 3, 2, 1)[x + 3]
        for y in range(2, 2 + h):
            b.set(x, y, 5, 'dark_oak_planks' if (x + y) % 3 else 'stripped_dark_oak_wood[axis=y]')
    for x, z, m in ((3, 3, slab('deepslate_tile')), (3, 4, 'deepslate_tiles'), (2, 4, stair('deepslate_tile', 'west')), (4, 3, slab('dark_oak')), (-3, 2, 'cobweb'), (-3, 4, slab('dark_oak'))):
        b.set(x, 2, z, m)
    b.set(3, 3, 4, slab('deepslate_tile'))
    # Candles, down to nothing, for whoever lit them last.
    for x, z, n in ((-2, -2, 3), (2, -2, 2), (-3, 1, 1), (-2, 3, 4), (1, 3, 2)):
        b.set(x, 2, z, f'{"red_candle" if n % 2 else "candle"}[candles={n},lit={"true" if (x, z) in ((-2, -2), (2, -2)) else "false"},waterlogged=false]')

    # ---- what has grown round it: two trees that are dead, a broken wall, a lot of weed
    for x0, z0, h, lean in ((-8, 3, 9, 1), (8, 6, 7, -1)):
        x = x0
        for y in range(0, h):
            b.set(x, y, z0, 'pale_oak_wood[axis=y]')
            if y in (4, 7):
                x += lean
                b.set(x, y, z0, 'pale_oak_wood[axis=y]')
        for dx, dz, y in ((1, 0, h - 1), (-1, 0, h - 2), (0, 1, h - 3), (0, -1, h - 1), (lean * 2, 0, h - 1)):
            b.set(x + dx, y, z0 + dz, 'pale_oak_wood[axis=x]' if dx else 'pale_oak_wood[axis=z]')
            if b.get(x + dx, y - 1, z0 + dz) == 'air':
                b.set(x + dx, y - 1, z0 + dz, 'pale_hanging_moss[tip=true]')
    for x in range(-X, X + 1):
        h = R.choice((0, 1, 1, 2, 2, 3))
        for y in range(h):
            if b.get(x, y, 9) == 'air':
                b.set(x, y, 9, STONE())
        if h and b.get(x, h, 9) == 'air' and R.random() < 0.5:
            b.set(x, h, 9, slab(R.choice(['stone_brick', 'mossy_stone_brick'])))
    for _ in range(90):
        x, z = R.randint(-X, X), R.randint(Z0, Z1)
        if b.get(x, 0, z) == 'air' and b.get(x, -1, z).split('[')[0] in ('grass_block', 'podzol', 'moss_block', 'coarse_dirt', 'rooted_dirt'):
            b.set(x, 0, z, R.choice(['short_grass', 'fern', 'dead_bush', 'dead_bush', 'moss_carpet', slab('cobblestone')]))
    b.set(0, 9, 1, light(9)), b.set(0, 5, -2, light(7)), b.set(0, 3, -8, light(5))
    lo = b.save('finger_rest')
    print('heart', [-lo[0], -lo[1], -lo[2]])


# ------------------------------------------------------------------ the pedestal
def pedestal():
    """Old dark stone, squared and worn, tied about with a rope of straw, paper seals stuck over its seams: a dark cleft in the top, where it is."""
    R = random.Random(9)
    im = Image.new('RGB', (64, 64))
    px = im.load()
    for x in range(64):
        for y in range(64):
            k = R.uniform(0.86, 1.12)
            if x < 32 and y < 32:                                        # stone
                c = (78, 74, 80) if (x // 16 + y // 8) % 2 else (88, 84, 88)
                if y % 8 == 0 or (x + (y // 8 % 2) * 8) % 16 == 0:
                    k *= 0.72
                if R.random() < 0.03:
                    k *= 0.6
            elif x >= 32 and y < 32:                                     # rope
                c = (176, 152, 104) if (x + y) % 8 < 5 else (122, 98, 62)
            elif x < 32:                                                 # paper
                c = (214, 202, 168)
            else:                                                        # the cleft
                d = max(abs(x - 47.5), abs(y - 47.5)) / 16
                c = (34, 20, 26) if d < 0.5 else (64, 50, 58)
            px[x, y] = tuple(min(255, int(v * k)) for v in c)
    d = ImageDraw.Draw(im)
    for i, x0 in enumerate((1, 9, 17, 25)):                              # (strokes, not letters)
        d.line((x0 + 3, 34, x0 + 3, 60), fill=(150, 26, 28), width=1)
        for y in range(36, 60, 4):
            w = R.randint(1, 2)
            d.line((x0 + 3 - w, y + R.randint(0, 1), x0 + 3 + w, y + R.randint(0, 1)), fill=(40, 24, 26) if R.random() < 0.7 else (150, 26, 28))
        d.line((x0 + 6, 32, x0 + 6, 63), fill=(150, 138, 108))
    im.save(os.path.join(RES, 'textures/block/sealed_pedestal.png'))

    def cube(x0, y0, z0, x1, y1, z1, t, turn=None, uv=None):
        dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
        u, v = {'stone': (0, 0), 'rope': (8, 0), 'paper': (0, 8), 'dark': (8, 8)}[t]
        size = {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}
        f = {}
        for s, (a, c) in size.items():
            o = uv or (u, v)
            f[s] = {'uv': [o[0], o[1], o[0] + min(8 if uv is None else 2, max(0.25, a / 2)), o[1] + min(8, max(0.25, c / 2))], 'texture': '#all'}
        if t == 'dark':
            f = {s: {'uv': [8, 8, 16, 16], 'texture': '#all'} for s in size}
        e = {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': f}
        if turn:
            e['rotation'] = {'origin': [(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2], 'axis': turn[0], 'angle': turn[1]}
        return e

    paper = lambda i: (i * 2 + 0.25, 8)
    parts = [cube(1, 0, 1, 15, 2.5, 15, 'stone'), cube(2, 2.5, 2, 14, 4, 14, 'stone'), cube(3.5, 4, 3.5, 12.5, 11, 12.5, 'stone'), cube(2.5, 11, 2.5, 13.5, 12.5, 13.5, 'stone'),
             # The top: a rim, four corners of it chipped, round a cleft.
             cube(1, 12.5, 1, 15, 15, 5, 'stone'), cube(1, 12.5, 11, 15, 15, 15, 'stone'), cube(1, 12.5, 5, 5, 15, 11, 'stone'), cube(11, 12.5, 5, 15, 15, 11, 'stone'), cube(5, 12.5, 5, 11, 13.4, 11, 'dark'),
             cube(5, 13.4, 5, 11, 14.2, 6.2, 'dark'), cube(5, 13.4, 9.8, 11, 14.2, 11, 'dark'), cube(5, 13.4, 6.2, 6.4, 14.2, 9.8, 'dark'), cube(9.6, 13.4, 6.2, 11, 14.2, 9.8, 'dark')]
    for y, o in ((9.2, 0.55), (8.2, 0.75), (7.3, 0.5)):                  # The rope, three times round, and its ends.
        parts.append(cube(3.5 - o, y, 3.5 - o, 12.5 + o, y + 0.85, 12.5 + o, 'rope'))
    parts += [cube(10.2, 4.6, 2.4, 11, 8.4, 3.1, 'rope', ('z', -11.25)), cube(5.1, 5.4, 12.9, 5.9, 8.4, 13.6, 'rope', ('z', 11.25)), cube(9.6, 7.0, 2.2, 11.6, 9.4, 3.0, 'rope', ('z', 22.5))]
    # Paper over the seams, and hanging from the rope.
    for x0, y0, z0, x1, y1, z1, turn, i in ((5.2, 4.3, 3.3, 7.2, 10.4, 3.45, ('z', 5.625), 0), (7.9, 9.6, 0.85, 9.9, 15.1, 1.0, ('z', -5.625), 1), (12.55, 4.6, 6.8, 12.7, 10.8, 8.8, ('x', 5.625), 2),
                                            (3.3, 4.2, 7.4, 3.45, 10.2, 9.4, ('x', -5.625), 3), (7.2, 4.4, 12.55, 9.2, 10.6, 12.7, ('z', -5.625), 1), (0.85, 9.8, 5.4, 1.0, 15.1, 7.4, None, 2),
                                            (15.0, 10.2, 8.2, 15.15, 15.1, 10.2, None, 0), (4.4, 15.0, 1.6, 6.4, 15.12, 5.6, ('y', 11.25), 3), (10.6, 15.0, 10.2, 12.6, 15.12, 14.2, ('y', -22.5), 0)):
        parts.append(cube(x0, y0, z0, x1, y1, z1, 'paper', turn, paper(i)))
    json.dump({'textures': {'all': 'jjk:block/sealed_pedestal', 'particle': 'jjk:block/sealed_pedestal'}, 'elements': parts}, open(os.path.join(RES, 'models/block/sealed_pedestal.json'), 'w'), separators=(',', ':'))
    # (Which looks like what is gen_rest_places.py's business.)


# ------------------------------------------------------------------ what closes in
def dark():
    """What closes in: black from every side, its edge running in like veins. White, tinted where it is drawn; alpha is how black."""
    n = 512
    y, x = (np.mgrid[0:n, 0:n] - n / 2 + 0.5) / (n / 2)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    wob = sum(math.sin(1.7 * k) * 0.030 * np.sin(a * k + 2.1 * k) for k in (3, 5, 8, 13)) + 0.05 * np.abs(np.sin(a * 11 + 3 * np.sin(a * 3))) * np.clip(r - 0.35, 0, 1)
    al = np.clip((r + wob - 0.40) / 0.52, 0, 1) ** 1.5
    Image.fromarray(np.dstack([np.full((n, n, 3), 255), al * 255]).astype(np.uint8)).save(os.path.join(RES, 'textures/gui/rest_dark_finger.png'), optimize=True)


if __name__ == '__main__':
    finger_rest(), pedestal(), dark()
