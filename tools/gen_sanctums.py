#!/usr/bin/env python3
"""Builds the sanctums (docs/SANCTUMS_PROMPT.md): the structure templates and their world generation files.
Run: python3 tools/gen_sanctums.py

Coordinates are the place's own: its heart is (0, 0, 0), y 0 is where feet stand, and one walks in along +z. A marker entity
at the heart (tags jjk_sanctum and the name) is how the game finds it again, whichever way round it was placed."""
import gzip
import json
import math
import os
import random
import struct

DATA = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/data/jjk')
DATA_VERSION = 5023


# ------------------------------------------------------------------ NBT
def _s(v):
    b = v.encode()
    return struct.pack('>H', len(b)) + b


class Doubles(list):
    pass


def _tag(v):
    if isinstance(v, bool):
        return 1, struct.pack('>b', v)
    if isinstance(v, int):
        return 3, struct.pack('>i', v)
    if isinstance(v, float):
        return 5, struct.pack('>f', v)
    if isinstance(v, str):
        return 8, _s(v)
    if isinstance(v, Doubles):
        return 9, struct.pack('>bi', 6, len(v)) + b''.join(struct.pack('>d', x) for x in v)
    if isinstance(v, list):
        tags = [_tag(x) for x in v]
        return 9, struct.pack('>bi', tags[0][0] if tags else 0, len(v)) + b''.join(t[1] for t in tags)
    out = b''
    for k, x in v.items():
        t, p = _tag(x)
        out += struct.pack('>b', t) + _s(k) + p
    return 10, out + b'\0'


class Build:
    def __init__(self):
        self.b = {}

    def set(self, x, y, z, state):
        self.b[(x, y, z)] = state

    def get(self, x, y, z):
        return self.b.get((x, y, z))

    def save(self, name):
        lo = [min(p[i] for p in self.b) for i in range(3)]
        hi = [max(p[i] for p in self.b) for i in range(3)]
        pal, blocks = {}, []
        for p in sorted(self.b, key=lambda p: (p[1], p[2], p[0])):
            i = pal.setdefault(self.b[p], len(pal))
            blocks.append({'pos': [p[k] - lo[k] for k in range(3)], 'state': i})
        palette = []
        for s in pal:
            n, _, props = s.partition('[')
            e = {'Name': 'minecraft:' + n}
            if props:
                e['Properties'] = dict(q.split('=') for q in props[:-1].split(','))
            palette.append(e)
        at = [0.5 - lo[0], float(-lo[1]), 0.5 - lo[2]]
        marker = {'pos': Doubles(at), 'blockPos': [-lo[0], -lo[1], -lo[2]],
                  'nbt': {'id': 'minecraft:marker', 'Tags': ['jjk_sanctum', name], 'Rotation': [0.0, 0.0]}}
        root = {'DataVersion': DATA_VERSION, 'size': [hi[i] - lo[i] + 1 for i in range(3)], 'palette': palette, 'blocks': blocks, 'entities': [marker]}
        path = os.path.join(DATA, 'structure', name + '.nbt')
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, 'wb') as f:
            f.write(gzip.compress(b'\x0a\0\0' + _tag(root)[1], mtime=0))
        print(name, 'size', root['size'], 'blocks', len(blocks), 'states', len(pal))
        return lo


def write(path, d):
    path = os.path.join(DATA, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(d, f, indent=2)
        f.write('\n')


def worldgen(name, lo, ground, biomes, salt, spacing=40, separation=16):
    """{ground}: the place's own height of the first air over the land round it."""
    write(f'tags/worldgen/biome/has_structure/{name}.json', {'values': biomes})
    write(f'worldgen/template_pool/{name}.json', {'fallback': 'minecraft:empty', 'elements': [{'weight': 1, 'element': {
        'element_type': 'minecraft:single_pool_element', 'location': f'jjk:{name}', 'processors': {'processors': []}, 'projection': 'rigid'}}]})
    write(f'worldgen/structure/{name}.json', {
        'type': 'minecraft:jigsaw', 'biomes': f'#jjk:has_structure/{name}', 'step': 'surface_structures', 'spawn_overrides': {},
        'terrain_adaptation': 'none', 'start_pool': f'jjk:{name}', 'size': 1, 'start_height': {'absolute': lo[1] - ground + 1},
        'project_start_to_heightmap': 'WORLD_SURFACE_WG', 'max_distance_from_center': 80, 'use_expansion_hack': False})
    write(f'worldgen/structure_set/{name}.json', {
        'structures': [{'structure': f'jjk:{name}', 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': spacing, 'separation': separation, 'salt': salt}})


# ------------------------------------------------------------------ Evening Line Station: a small stop on a line nobody runs any more
def evening_line():
    """Platform along x (feet at y 0, z -5..2), the track bed at z 3..8, the station house at z -15..-6, a tunnel at each end."""
    b, R = Build(), random.Random(742)
    X = 27
    BULB = 'waxed_copper_bulb[lit=false,powered=false]'
    BRICK = lambda: R.choices(['bricks', 'terracotta', 'granite'], [14, 1, 1])[0]
    STONE = lambda: R.choices(['stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks'], [8, 1, 2])[0]
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    stair = lambda m, f, h='bottom': f'{m}_stairs[facing={f},half={h},shape=straight,waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    # Ground to stand on, and clear air over all of it.
    fill(-X, -5, -17, X, -3, 14, 'dirt')
    fill(-X, -2, -17, X, -2, 14, 'grass_block[snowy=false]')
    fill(-X, -1, -17, X, 11, 14, 'air')

    # The platform: paved, a worn yellow line, a stone lip over the track.
    fill(-22, -2, -5, 22, -2, 2, STONE)
    for x in range(-22, 23):
        for z in range(-5, 3):
            m = 'smooth_stone' if z == 2 else 'yellow_concrete' if z == 1 and x % 9 else 'yellow_terracotta' if z == 1 else R.choices(['polished_andesite', 'andesite', 'stone_bricks'], [9, 2, 1])[0]
            b.set(x, -1, z, m)
    for x in (-23, 23):
        for z in range(-5, 3):
            b.set(x, -1, z, stair('stone_brick', 'east' if x < 0 else 'west'))

    # The line.
    fill(-X, -3, 3, X, -3, 8, STONE)
    for x in range(-X, X + 1):
        for z in range(3, 9):
            b.set(x, -2, z, log('dark_oak_log', 'z') if x % 2 == 0 and 4 <= z <= 7 else R.choice(['gravel', 'gravel', 'coarse_dirt', 'andesite']))
        for z in (4, 7):
            b.set(x, -1, z, 'rail[shape=east_west,waterlogged=false]')
    # Across it: a low wall, a hedge, and the name of the place.
    for x in range(-22, 23):
        b.set(x, -1, 9, STONE())
        b.set(x, 0, 9, slab('stone_brick') if x % 6 else STONE())
        if x % 6 == 0:
            b.set(x, 1, 9, 'lantern[hanging=false,waterlogged=false]')
        h = 1 + (R.random() < 0.6) + (R.random() < 0.25)
        for y in range(-1, h):
            b.set(x, y, 11, R.choice(['oak_leaves', 'azalea_leaves', 'flowering_azalea_leaves']) + '[distance=1,persistent=true,waterlogged=false]')
        for z in (10, 12, 13):
            if R.random() < 0.35:
                b.set(x, -1, z, R.choice(['short_grass', 'poppy', 'cornflower', 'oxeye_daisy', 'fern', 'short_grass']))
    for x0 in (-12, 10):
        for x in (x0, x0 + 6):
            fill(x, -1, 10, x, 4, 10, log('stripped_dark_oak_log'))
        fill(x0, 2, 10, x0 + 6, 4, 10, 'white_concrete')
        fill(x0, 2, 10, x0 + 6, 2, 10, 'orange_concrete')
        fill(x0 + 2, 3, 10, x0 + 4, 3, 10, 'black_concrete')
        for x in range(x0 - 1, x0 + 8):
            b.set(x, 5, 10, slab('dark_oak'))

    # A tunnel at each end, brick and very dark: trains come out of it and go back into it.
    for s in (-1, 1):
        for d in range(22, X + 1):
            x = s * d
            for y in range(-2, 9):
                for z in range(1, 11):
                    arch = 3 <= z <= 8 and (y <= 3 or y == 4 and 4 <= z <= 7)
                    if y < -1 and arch:
                        continue
                    if arch:
                        if d >= 26:
                            b.set(x, y, z, 'black_concrete')
                        elif y > -1 or z not in (4, 7):
                            b.set(x, y, z, 'air')
                        continue
                    if y > 7 or y == 7 and z in (1, 10):
                        continue
                    if z < 3 and y < 0 and d == 22:
                        continue
                    rim = d == 22 and 2 <= z <= 9 and y <= 5
                    b.set(x, y, z, 'polished_andesite' if rim else 'stone_bricks' if y == 7 else BRICK())
        for d in range(23, X + 1):
            for z in range(2, 10):
                if R.random() < 0.7:
                    b.set(s * d, 8, z, 'moss_carpet')

    # The roof over the platform, on iron posts, lamps under it.
    for x in range(-20, 21):
        for z in range(-5, 2):
            b.set(x, 5, z, slab('dark_oak', 'top') if z in (-5, 1) else 'dark_oak_planks')
            if z <= -1:
                b.set(x, 6, z, stair('waxed_weathered_cut_copper', 'south') if z == -5 else 'waxed_weathered_cut_copper' if z < -1 else stair('waxed_weathered_cut_copper', 'north'))
    for x in range(-18, 19, 6):
        for y in range(0, 5):
            b.set(x, y, -1, log('stripped_dark_oak_log') if y else 'polished_andesite')
        for dx in (-1, 1):
            b.set(x + dx, 4, -1, stair('dark_oak', 'east' if dx < 0 else 'west', 'top'))
        b.set(x, 4, 0, stair('dark_oak', 'north', 'top'))
        b.set(x, 4, -2, stair('dark_oak', 'south', 'top'))
    for x in range(-15, 16, 6):
        b.set(x, 4, -2, BULB)
        b.set(x, 4, 0, BULB)

    # The station house.
    fill(-13, -2, -15, 13, -2, -6, STONE)
    fill(-13, -1, -15, 13, -1, -6, 'spruce_planks')
    for x in range(-13, 14):
        for z in range(-15, -5):
            edge = x in (-13, 13) or z in (-15, -6)
            post = edge and (x in (-13, -7, 7, 13) or abs(x) == 3) and z in (-15, -6) or x in (-13, 13) and z in (-15, -11, -6)
            for y in range(0, 6):
                if not edge:
                    b.set(x, y, z, 'spruce_planks' if y == 5 else 'air')
                    continue
                m = log('stripped_dark_oak_log') if post else STONE() if y == 0 else 'white_terracotta' if y in (4, 5) else BRICK()
                if not post and y in (1, 2, 3) and (z in (-15, -6) and abs(x) in (4, 5, 6, 9, 10, 11) or x in (-13, 13) and z in (-13, -9, -8)):
                    m = 'glass' if y < 3 else 'light_blue_stained_glass'
                b.set(x, y, z, m)
    # Its doors, front and back: always open.
    for z in (-15, -6):
        fill(-2, 0, z, 2, 3, z, 'air')
        for x in (-2, 2):
            b.set(x, 3, z, stair('dark_oak', 'west' if x < 0 else 'east', 'top'))
    fill(-4, -2, -17, 4, -2, -16, STONE)
    for x in range(-3, 4):
        b.set(x, -1, -16, stair('stone_brick', 'south'))
    # Pitched copper roof, gables filled.
    for i, z in enumerate(range(-16, -10)):
        y = 6 + i
        for x in range(-14, 15):
            b.set(x, y, z, stair('waxed_weathered_cut_copper', 'south'))
            b.set(x, y, -21 - z, stair('waxed_weathered_cut_copper', 'north'))
            if i and abs(x) in (13,):
                for zz in range(z + 1, -21 - z):
                    b.set(x, y, zz, 'white_terracotta' if (y + zz) % 3 else log('stripped_dark_oak_log'))
    fill(-14, 11, -11, 14, 11, -10, 'waxed_weathered_cut_copper')
    # The clock tower.
    for y in range(6, 19):
        for x in range(-3, 4):
            for z in range(-14, -7):
                e = abs(x) == 3 or z in (-14, -8)
                c = abs(x) == 3 and z in (-14, -8)
                b.set(x, y, z, 'air' if not e else log('stripped_dark_oak_log') if c else 'white_terracotta' if y in (6, 12, 18) else BRICK())
        for z in (-14, -8):
            if 13 <= y <= 17:
                for x in range(-2, 3):
                    r = math.hypot(x, y - 15)
                    b.set(x, y, z, 'black_concrete' if (x, y) in ((0, 15), (0, 16), (1, 15), (0, 17)) and r else 'white_concrete' if r < 2.4 else 'stripped_dark_oak_log[axis=y]')
    for i in range(5):
        for x in range(-4 + i, 5 - i):
            for z in range(-15 + i, -6 - i):
                b.set(x, 19 + i, z, 'waxed_oxidized_cut_copper' if i < 4 else 'gold_block')
    b.set(0, 24, -11, 'lightning_rod[facing=up,powered=false,waterlogged=false]')
    # Inside: ticket counter, benches, clock-watchers' light.
    fill(-12, 0, -13, -9, 0, -13, 'barrel[facing=up,open=false]')
    fill(-9, 0, -14, -9, 0, -13, 'spruce_planks')
    fill(-12, 1, -13, -9, 1, -13, slab('dark_oak'))
    for x in (8, 9, 10, 11):
        b.set(x, 0, -14, stair('spruce', 'north'))
    for x, z in ((-8, -10), (8, -10), (0, -10)):
        b.set(x, 4, z, 'lantern[hanging=true,waterlogged=false]')
    for x, z in ((-12, -7), (12, -7), (12, -14), (-6, -14)):
        b.set(x, 0, z, R.choice(['potted_fern', 'potted_azalea_bush', 'potted_oxeye_daisy']))

    # On the platform: the bench under the lamps, another down the way, the machine, the timetable.
    for x0 in (-6, 14):
        for x in range(x0, x0 + 4):
            b.set(x, 0, -4, stair('dark_oak', 'north'))
    for x, y, m in ((8, 0, 'red_concrete'), (8, 1, 'light_blue_stained_glass'), (8, 2, 'red_concrete'), (9, 0, 'red_concrete'), (9, 1, BULB), (9, 2, 'red_concrete')):
        b.set(x, y, -5, m)
        b.set(x, y, -4, m) if m != BULB else b.set(x, y, -4, BULB)
    fill(-14, 0, -5, -14, 3, -5, log('stripped_dark_oak_log'))
    fill(-10, 0, -5, -10, 3, -5, log('stripped_dark_oak_log'))
    fill(-13, 1, -5, -11, 3, -5, 'black_concrete')
    fill(-13, 3, -5, -11, 3, -5, 'white_concrete')
    for x in (-20, 5, 12, 20):
        b.set(x, 0, -5, 'composter[level=7]')
        b.set(x, 1, -5, 'flowering_azalea')
    # The garden round it.
    for x in range(-X, X + 1):
        for z in range(-17, 15):
            if b.get(x, -1, z) == 'air' and b.get(x, -2, z) == 'grass_block[snowy=false]' and R.random() < 0.16 and abs(x) > 4:
                b.set(x, -1, z, R.choice(['short_grass', 'short_grass', 'dandelion', 'cornflower', 'azure_bluet', 'pink_tulip']))
    lo = b.save('evening_line')
    # (No worldgen: it is to stand in the Hush, never in the normal world. docs/THE_HUSH.md)


if __name__ == '__main__':
    evening_line()
