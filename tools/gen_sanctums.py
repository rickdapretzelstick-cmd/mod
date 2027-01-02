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
            e = {'id': n if ':' in n else 'minecraft:' + n}
            if props:
                e['properties'] = dict(q.split('=') for q in props[:-1].split(','))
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


# ------------------------------------------------------------------ The Old Collection: a school nobody has been to for years
def old_collection():
    """The table in the old store room is the heart. One walks in from -z: the gate (z -51), the yard, the front doors (z -30), the
    hall of shoe lockers, the corridor along x (z -18..-15), the passage at its back (z -13..-8) and the old timber wing round the
    store room (z -7..8). Classrooms on both sides, more of them up the stairs at the east end."""
    b, R = Build(), random.Random(1911)
    X = 28
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    stair = lambda m, f, h='bottom', sh='straight': f'{m}_stairs[facing={f},half={h},shape={sh},waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    BRICK = lambda: R.choices(['bricks', 'terracotta', 'granite'], [22, 1, 1])[0]
    STONE = lambda: R.choices(['stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks'], [8, 1, 1])[0]
    LAMP = 'lantern[hanging=true,waterlogged=false]'
    pane = lambda a: 'glass_pane[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % ((('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false')))
    fence = lambda m, *d: f'{m}_fence[' + ','.join(f'{k}={"true" if k in d else "false"}' for k in ('east', 'north', 'south')) + f',waterlogged=false,west={"true" if "west" in d else "false"}]'
    leaves = lambda m: f'{m}_leaves[distance=1,persistent=true,waterlogged=false]'

    def door(x, y, z, m, side):
        """Standing open, flat against the post on its ``side`` (-1: west, 1: east). (Facing north, the left hinge is the west one.)"""
        for i, h in enumerate(('lower', 'upper')):
            b.set(x, y + i, z, '%s_door[facing=north,half=%s,hinge=%s,open=true,powered=false]' % (m, h, 'left' if side < 0 else 'right'))

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(y0, y1 + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -5, -52, X, -2, 12, 'dirt')
    fill(-X, -1, -52, X, -1, 12, 'grass_block[snowy=false]')
    fill(-X, 0, -52, X, 21, 12, 'air')

    # ---- the yard: a wall and a gate, the walk up to the doors, old trees, somewhere to leave a bicycle
    for x in range(-X, X + 1):
        if abs(x) > 3:
            b.set(x, 0, -51, BRICK())
            b.set(x, 1, -51, BRICK() if x % 5 == 0 else fence('dark_oak', 'east', 'west'))
            if x % 5 == 0:
                b.set(x, 2, -51, slab('stone_brick'))
    for s in (-1, 1):
        for z in range(-50, 11):
            b.set(s * X, 0, z, BRICK())
            b.set(s * X, 1, z, slab('stone_brick'))
        fill(s * 4, 0, -51, s * 4, 3, -51, BRICK)
        b.set(s * 4, 4, -51, STONE())
        b.set(s * 4, 5, -51, 'lantern[hanging=false,waterlogged=false]')
    fill(-3, -1, -52, 3, -1, -31, lambda: R.choices(['stone_bricks', 'andesite', 'gravel', 'mossy_stone_bricks'], [8, 3, 2, 2])[0])
    fill(4, -1, -34, 24, -1, -32, lambda: R.choice(['gravel', 'gravel', 'andesite']))
    fill(-24, -1, -34, -4, -1, -32, lambda: R.choice(['gravel', 'gravel', 'andesite']))
    for tx, tz, m in ((-11, -43, 'cherry'), (-21, -38, 'oak'), (10, -46, 'cherry'), (-20, -48, 'cherry'), (22, -47, 'oak')):
        h = R.randint(4, 6)
        for x in range(tx - 4, tx + 5):
            for z in range(tz - 3, tz + 4):
                for y in range(h - 1, h + 4):
                    d = math.sqrt(((x - tx) / 1.05) ** 2 + (z - tz) ** 2 + ((y - h - 0.6) * 1.35) ** 2)
                    if d < 3.3 - R.random() * 0.8 and -X < x < X and z > -51:
                        b.set(x, y, z, leaves(m))
        fill(tx, 0, tz, tx, h + 1, tz, log(m + '_log'))
        for _ in range(16):
            x, z = tx + R.randint(-4, 4), tz + R.randint(-3, 3)
            if b.get(x, 0, z) == 'air' and b.get(x, -1, z).startswith('grass') and m == 'cherry':
                b.set(x, 0, z, 'pink_petals[facing=%s,flower_amount=%d]' % (R.choice(['north', 'east', 'south', 'west']), R.randint(2, 4)))
    for z in (-46, -38):  # benches along the walk
        for s, f in ((-1, 'west'), (1, 'east')):
            for d in (0, 1):
                b.set(s * 5, 0, z + d, stair('spruce', f))
    # (The flag is long gone.)
    fill(7, -1, -38, 7, -1, -38, STONE)
    for y in range(0, 9):
        b.set(7, y, -38, fence('spruce'))
    # The bicycle shed.
    for x in (14, 18, 22):
        fill(x, 0, -40, x, 2, -40, fence('dark_oak'))
        fill(x, 0, -37, x, 1, -37, fence('dark_oak'))
    for x in range(13, 24):
        for z in range(-41, -35):
            b.set(x, 3 if z < -38 else 2, z, slab('waxed_weathered_cut_copper', 'bottom' if z < -38 else 'top'))
    for x in range(15, 22, 2):
        b.set(x, 0, -39, 'iron_bars[east=false,north=true,south=true,waterlogged=false,west=false]')
        b.set(x, 0, -38, 'iron_bars[east=false,north=true,south=true,waterlogged=false,west=false]')

    # ---- the main building: two floors, a corridor along the back of both
    x0, x1, z0, z1 = -24, 24, -30, -14
    fill(x0, -3, z0, x1, -2, z1, STONE)
    fill(x0, -1, z0, x1, -1, z1, 'spruce_planks')
    fill(x0, 5, z0, x1, 5, z1, 'spruce_planks')
    fill(x0, 11, z0, x1, 11, z1, 'spruce_planks')
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            ex, ez = x in (x0, x1), z in (z0, z1)
            if not (ex or ez):
                continue
            pier = ex and ez or ez and x % 5 == 0 or ex and z in (-25, -19)
            for y in range(0, 12):
                f = y - (6 if y >= 6 else 0)
                m = STONE() if y == 0 or y == 5 and not pier else 'smooth_stone' if y == 11 else BRICK()
                if not pier and 1 <= f <= 3 and y not in (5, 11):
                    m = pane('x' if ez else 'z')
                b.set(x, y, z, m)
    # Walls within: the corridor's (doorways and a strip of windows to it), and between the rooms.
    WALL = lambda y: 'spruce_planks' if y % 6 == 0 else 'white_terracotta' if y % 6 > 1 else 'stripped_spruce_wood[axis=y]'
    for fl in (0, 6):
        for x in range(x0 + 1, x1):
            for y in range(5):
                b.set(x, fl + y, -19, WALL(fl + y))
            if x % 5 and not -5 <= x <= 5:
                b.set(x, fl + 2, -19, pane('x'))
        for x in (-15, -5, 5, 15):
            for z in range(-29, -19):
                for y in range(5):
                    b.set(x, fl + y, z, WALL(fl + y))
        doors = (-20, -10, 10, 19) if fl == 0 else (-20, -10, 0, 10, 19)
        for x in doors:
            for y in range(3):
                b.set(x, fl + y, -19, 'air')
                if fl == 0 and x == 19 or x == 0:
                    b.set(x + 1, fl + y, -19, 'air')
                    b.set(x - 1, fl + y, -19, 'air')
            if not (fl == 0 and x == 19 or x == 0):
                door(x, fl, -19, 'spruce', 1 if x > 0 else -1)
                b.set(x, fl + 2, -19, pane('x'))
        # Its lamps: not many still burn.
        for i, x in enumerate(range(-20, 21, 5)):
            if i % 2 == 0:
                b.set(x, fl + 4, -17, LAMP)
    # Along the corridor: lockers under the windows, a runner worn through, notice boards.
    for fl in (0, 6):
        for x in range(x0 + 2, x1 - 1):
            if fl == 0 and -4 <= x <= 4:
                continue
            if x % 5 in (1, 2) and x % 10 < 5:
                b.set(x, fl, -15, 'barrel[facing=north,open=false]')
                if R.random() < 0.4:
                    b.set(x, fl + 1, -15, R.choice(['potted_fern', 'candle[candles=2,lit=false,waterlogged=false]', 'potted_dead_bush', 'flower_pot']))
    # The hall: open to the corridor, front doors standing open, the shoe lockers in rows.
    fill(-4, 0, -19, 4, 3, -19, 'air')
    for x in (-4, 4):
        b.set(x, 3, -19, stair('spruce', 'west' if x < 0 else 'east', 'top'))
    fill(-4, -1, -29, 4, -1, -25, lambda: R.choice(['polished_andesite', 'polished_andesite', 'andesite']))
    fill(-2, 0, -30, 2, 1, -30, 'air')
    fill(-2, 2, -30, 2, 3, -30, pane('x'))
    for s in (-1, 1):
        fill(s * 2, 0, -30, s * 2, 3, -30, 'stripped_spruce_wood[axis=y]')
        door(s, 0, -30, 'spruce', s)
        for z in range(-27, -21):
            for y in range(3):
                b.set(s * 4, y, z, 'chiseled_bookshelf[facing=%s,%s]' % ('west' if s > 0 else 'east', ','.join(f'slot_{i}_occupied={"true" if R.random() < 0.18 else "false"}' for i in range(6))))
            b.set(s * 4, 3, z, slab('spruce'))
    b.set(0, 4, -24, LAMP)
    b.set(3, 0, -29, 'decorated_pot[cracked=false,facing=north,waterlogged=false]')
    # The porch.
    fill(-4, -1, -33, 4, -1, -31, 'smooth_stone')
    for s in (-1, 1):
        fill(s * 4, 0, -33, s * 4, 3, -33, log('stripped_dark_oak_log'))
    fill(-5, 4, -34, 5, 4, -31, slab('deepslate_tile'))
    fill(-4, 4, -33, 4, 4, -31, 'dark_oak_planks')
    fill(-5, 5, -34, 5, 5, -31, slab('deepslate_tile'))
    b.set(0, 3, -32, LAMP)

    # The rooms.
    def classroom(xa, xb, y, board):
        """Desks in rows facing the board at the end wall x = {board}."""
        d = 1 if board == xb + 1 else -1
        for z in range(-28, -21):
            for h in (1, 2, 3):
                b.set(board, y + h, z, 'green_terracotta' if -27 <= z <= -23 and h < 3 else log('stripped_spruce_log', 'z') if h == 3 else 'spruce_planks')
        b.set(board - d * 2, y, -25, 'lectern[facing=%s,has_book=false,powered=false]' % ('west' if d > 0 else 'east'))
        for x in range(xa + 1, xb - 2) if d > 0 else range(xa + 3, xb):
            if (x - xa) % 3 == (1 if d > 0 else 0):
                for z in (-28, -26, -24, -22):
                    if R.random() < 0.1:
                        continue
                    b.set(x + (1 if d > 0 else -1), y, z, slab('birch', 'top'))
                    b.set(x, y, z, stair('oak', 'west' if d > 0 else 'east'))
        b.set((xa + xb) // 2, y + 4, -25, LAMP)
    classroom(6, 14, 0, 15)
    classroom(-14, -6, 0, -15)
    classroom(6, 14, 6, 15)
    classroom(-14, -6, 6, -15)
    # Downstairs west: the art room.
    for x, z in ((-21, -27), (-18, -27), (-21, -23), (-18, -23)):
        fill(x, 0, z, x + 1, 0, z, slab('dark_oak', 'top'))
        b.set(x, 1, z, R.choice(['flower_pot', 'potted_red_tulip', 'decorated_pot[cracked=false,facing=north,waterlogged=false]']))
        b.set(x + 1, 0, z + 1, stair('oak', 'south'))
    fill(-23, 0, -29, -23, 0, -21, 'loom[facing=east]')
    for z in (-28, -26, -24, -22):
        b.set(-23, 1, z, R.choice(['white_wool', 'light_gray_wool', 'orange_wool', 'light_blue_wool']))
    b.set(-20, 4, -25, LAMP)
    # Upstairs west: the music room, a piano that is mostly there.
    fill(-22, 6, -28, -19, 6, -28, 'dark_oak_planks')
    fill(-22, 7, -28, -19, 7, -28, 'polished_blackstone_slab[type=bottom,waterlogged=false]')
    fill(-22, 6, -27, -19, 6, -27, 'smooth_quartz_slab[type=top,waterlogged=false]')
    b.set(-20, 6, -26, stair('spruce', 'south'))
    for x, z in ((-22, -22), (-20, -22), (-18, -22), (-21, -24), (-19, -24)):
        b.set(x, 6, z, stair('oak', 'south'))
    b.set(-17, 6, -28, 'note_block[instrument=harp,note=0,powered=false]')
    b.set(-20, 10, -25, LAMP)
    # Upstairs in the middle: the library.
    for x in (-4, 4):
        for z in range(-28, -20):
            for y in range(3):
                b.set(x, 6 + y, z, 'bookshelf' if R.random() < 0.8 else 'chiseled_bookshelf[facing=%s,%s]' % ('west' if x > 0 else 'east', ','.join(f'slot_{i}_occupied=false' for i in range(6))))
    for z in (-27, -24):
        fill(-1, 6, z, 1, 6, z, slab('dark_oak', 'top'))
        b.set(0, 6, z + 1, stair('oak', 'south'))
        b.set(1, 7, z, 'candle[candles=1,lit=false,waterlogged=false]')
    b.set(0, 10, -25, LAMP)
    # The stairs, at the east end.
    fill(18, 5, -27, 20, 5, -20, 'air')
    for i in range(6):
        for x in (18, 19, 20):
            b.set(x, i, -22 - i, stair('spruce', 'north'))
            for y in range(0, i):
                b.set(x, y, -22 - i, 'spruce_planks')
    for z in range(-27, -19):
        b.set(17, 6, z, fence('spruce', 'north', 'south'))
        b.set(21, 6, z, fence('spruce', 'north', 'south'))
    for x in (18, 19, 20):
        b.set(x, 6, -20, fence('spruce', 'east', 'west'))
    for z in range(-21, -19):  # (what one ducks under, coming up)
        for x in (18, 19, 20):
            b.set(x, 5, z, 'spruce_planks')
    b.set(22, 4, -24, LAMP)
    b.set(22, 10, -24, LAMP)
    for x, z in ((23, -28), (16, -28)):
        b.set(x, 0, z, 'barrel[facing=up,open=false]')

    # The roof: hipped, dark tiles; and over the doors a gable with the clock, stopped.
    for i in range(9):
        xa, xb, za, zb, y = x0 - 1 + i, x1 + 1 - i, z0 - 1 + i, z1 + 1 - i, 12 + i
        T = 'deepslate_tile'
        if za == zb:
            fill(xa, y, za, xb, y, zb, slab(T))
            continue
        for x in range(xa + 1, xb):
            b.set(x, y, za, stair(T, 'south'))
            b.set(x, y, zb, stair(T, 'north'))
        for z in range(za + 1, zb):
            b.set(xa, y, z, stair(T, 'east'))
            b.set(xb, y, z, stair(T, 'west'))
        b.set(xa, y, za, stair(T, 'south', sh='outer_left'))
        b.set(xb, y, za, stair(T, 'south', sh='outer_right'))
        b.set(xa, y, zb, stair(T, 'north', sh='outer_right'))
        b.set(xb, y, zb, stair(T, 'north', sh='outer_left'))
        fill(xa + 1, y, za + 1, xb - 1, y, zb - 1, 'air')
    for i in range(7):
        w = 6 - i
        for z in range(-32, -30 + i + 2):
            for s in (-1, 1):
                if w:
                    b.set(s * w, 12 + i, z, stair('deepslate_tile', 'west' if s > 0 else 'east'))
                else:
                    b.set(0, 12 + i, z, slab('deepslate_tile'))
            for x in range(-w + 1, w):
                b.set(x, 12 + i, z, BRICK() if z == -31 else 'air')
    fill(-5, 11, -31, 5, 11, -31, 'smooth_stone')
    for x in range(-5, 6):
        b.set(x, 10, -31, stair('stone_brick', 'south', 'top'))
    for x in range(-2, 3):
        for y in range(12, 17):
            r = math.hypot(x, y - 14)
            if r < 2.4:
                b.set(x, y, -31, 'black_concrete' if (x, y) in ((0, 14), (0, 15), (-1, 14)) else 'smooth_quartz')

    # ---- the passage at the back: glass to both sides, the lamp at the end out
    fill(-2, 0, -14, 2, 3, -14, 'air')
    fill(-3, -3, -13, 3, -2, -8, STONE)
    fill(-3, -1, -13, 3, -1, -8, 'spruce_planks')
    for z in range(-13, -7):
        for s in (-1, 1):
            b.set(s * 3, 0, z, 'dark_oak_planks')
            for y in (1, 2):
                b.set(s * 3, y, z, log('dark_oak_log') if z in (-13, -8) else pane('z'))
            b.set(s * 3, 3, z, 'dark_oak_planks')
            b.set(s * 4, 4, z, slab('deepslate_tile'))
            b.set(s * 3, 4, z, slab('deepslate_tile', 'top'))
        fill(-2, 4, z, 2, 4, z, 'dark_oak_planks')
        fill(-2, 5, z, 2, 5, z, slab('deepslate_tile'))
    b.set(0, 3, -12, LAMP)

    # ---- the old wing: timber, older than the rest. The store room is all of it
    fill(-9, -3, -7, 9, -2, 8, STONE)
    fill(-9, -1, -7, 9, -1, 8, lambda: R.choices(['dark_oak_planks', 'spruce_planks'], [9, 2])[0])
    for x in range(-9, 10):
        for z in range(-7, 9):
            ex, ez = x in (-9, 9), z in (-7, 8)
            if not (ex or ez):
                continue
            post = ex and ez or ez and x % 3 == 0 and abs(x) != 0 or ex and z in (-3, 0, 4)
            for y in range(0, 5):
                b.set(x, y, z, log('dark_oak_log') if post else STONE() if y == 0 else 'dark_oak_planks' if y == 4 else 'white_terracotta' if y > 1 else 'dark_oak_planks')
    for x in (-5, 5):  # two small windows, high up at the back
        b.set(x, 3, 8, pane('x'))
        b.set(x - 1 if x > 0 else x + 1, 3, 8, pane('x'))
    fill(-1, 0, -7, 1, 2, -7, 'air')
    fill(-2, 3, -7, 2, 3, -7, log('dark_oak_log', 'x'))
    for s in (-1, 1):
        fill(s * 2, 0, -7, s * 2, 2, -7, log('dark_oak_log'))
        door(s, 0, -7, 'dark_oak', s)
    for x in (-1, 0, 1):
        b.set(x, 2, -7, pane('x'))
    # Beams, and the tiles over them.
    for x in range(-8, 9):
        for z in range(-6, 8):
            b.set(x, 4, z, log('dark_oak_log', 'z') if x % 4 == 0 else 'air')
            b.set(x, 5, z, 'dark_oak_planks')
    for i in range(9):
        for z in (-8 + i, 9 - i):
            y, t = 5 + i // 2, 'top' if i % 2 else 'bottom'
            for x in range(-10, 11):
                if b.get(x, y, z) in (None, 'air') or i == 0:
                    b.set(x, y, z, slab('deepslate_tile', t))
                elif y == 5:
                    b.set(x, y, z, 'dark_oak_planks')
            for s in (-9, 9):
                fill(s, 5, z, s, y - 1, z, 'dark_oak_planks') if y > 5 else None
    # Shelves and glass cabinets, and what a teaching collection keeps in them.
    CURIO = ['skeleton_skull[powered=false,rotation=8]', 'decorated_pot[cracked=false,facing=north,waterlogged=false]', 'amethyst_cluster[facing=up,waterlogged=false]',
             'brewing_stand[has_bottle_0=true,has_bottle_1=false,has_bottle_2=true]', 'potted_dead_bush', 'candle[candles=3,lit=false,waterlogged=false]',
             'turtle_egg[eggs=3,hatch=0]', 'bone_block[axis=y]', 'pointed_dripstone[thickness=tip,vertical_direction=up,waterlogged=false]', 'dead_brain_coral[waterlogged=false]',
             'dead_tube_coral_fan[waterlogged=false]', 'lightning_rod[facing=up,powered=false,waterlogged=false]', 'potted_cactus', 'sculk_vein[down=true,east=false,north=false,south=false,up=false,waterlogged=false,west=false]']
    for s in (-1, 1):
        for z in range(-5, 7):
            if z in (-3, 0, 4):
                fill(s * 8, 0, z, s * 8, 3, z, log('stripped_dark_oak_log'))
                continue
            b.set(s * 8, 0, z, 'barrel[facing=%s,open=false]' % ('east' if s < 0 else 'west'))
            b.set(s * 8, 1, z, R.choice(CURIO))
            b.set(s * 8, 2, z, slab('dark_oak', 'top') if z % 2 else R.choice(['bookshelf', 'bookshelf', 'chiseled_bookshelf[facing=%s,%s]' % ('east' if s < 0 else 'west', ','.join(f'slot_{i}_occupied={"true" if i % 2 else "false"}' for i in range(6)))]))
            if z % 2:
                b.set(s * 8, 3, z, R.choice(['candle[candles=2,lit=false,waterlogged=false]', 'flower_pot', 'potted_fern', 'skeleton_skull[powered=false,rotation=4]']))
            b.set(s * 7, 1, z, pane('z'))
            b.set(s * 7, 0, z, slab('dark_oak', 'top'))
    for x in range(-7, 8):
        if abs(x) in (3, 6):
            fill(x, 0, 7, x, 3, 7, log('stripped_dark_oak_log'))
        elif abs(x) < 3:
            fill(x, 0, 7, x, 2, 7, lambda: R.choice(['bookshelf', 'bookshelf', 'barrel[facing=north,open=false]']))
        else:
            b.set(x, 0, 7, 'barrel[facing=north,open=false]')
            b.set(x, 1, 7, R.choice(CURIO))
    # Crates that were never opened, by the door and in the corners.
    for x, y, z in ((-6, 0, -6), (-5, 0, -6), (-6, 1, -6), (-7, 0, -6), (5, 0, -6), (6, 0, -6), (6, 1, -6), (7, 0, -6), (-6, 0, 5), (-5, 0, 6), (6, 0, 5), (5, 0, 6), (6, 1, 5), (4, 0, 6)):
        b.set(x, y, z, R.choice(['barrel[facing=up,open=false]', 'barrel[facing=north,open=false]', 'spruce_planks', 'stripped_spruce_wood[axis=x]']))
    for x, y, z in ((-7, 3, 6), (7, 3, -5), (-7, 3, -5), (6, 3, 6), (2, 3, 6), (-23, 4, -29), (14, 4, -29), (-14, 10, -20), (23, 10, -15), (-23, 4, -15), (4, 10, -29)):
        if b.get(x, y, z) == 'air':
            b.set(x, y, z, 'cobweb')
    # The table under its one lamp.
    for x in (-1, 0, 1):
        b.set(x, 0, 0, slab('spruce', 'top') if x == 0 else 'spruce_planks')
    b.set(0, 4, 0, log('dark_oak_log', 'x'))
    b.set(0, 3, 0, 'waxed_copper_bulb[lit=true,powered=false]')
    # What has grown since.
    for x in range(-X + 1, X):
        for z in range(-50, 12):
            if b.get(x, -1, z) == 'grass_block[snowy=false]' and b.get(x, 0, z) == 'air' and R.random() < 0.2:
                b.set(x, 0, z, R.choice(['short_grass', 'short_grass', 'short_grass', 'fern', 'oxeye_daisy', 'azure_bluet']))
    lo = b.save('old_collection')
    print('heart', [-lo[0], -lo[1], -lo[2]])


# ------------------------------------------------------------------ The Broken Mile: a bend in an old mountain road, and what is left there
def broken_mile():
    """The road along x (its middle at z 4.5, bending away to +z from x 8 on), the lanterns on its near kerb, a bank with cherry
    trees inside the bend, a flower stall, and the van that never left. (sanctum/BrokenMile.java has the same road.)"""
    b, R = Build(), random.Random(911)
    X, Z0, Z1 = 27, -14, 25
    middle = [(x / 4, 4.5 + max(0, x / 4 - 8) ** 2 / 22) for x in range(-140, 141)]
    centre = lambda x: 4.5 + max(0, x - 8) ** 2 / 22
    far = lambda x, z: min(math.hypot(x - a, z - c) for a, c in middle)

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    plate = lambda f, h='bottom': f'iron_trapdoor[facing={f},half={h},open=true,powered=false,waterlogged=false]'
    GRASS = 'grass_block[snowy=false]'
    TAR = lambda: R.choices(['gray_concrete', 'cyan_terracotta', 'coarse_dirt', 'moss_block', 'cracked_deepslate_tiles'], [40, 4, 1, 1, 3])[0]
    fill(-X, -5, Z0, X, -3, Z1, 'dirt')
    fill(-X, -2, Z0, X, -2, Z1, 'dirt')
    fill(-X, 0, Z0, X, 14, Z1, 'air')
    high = {}
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            d, inner = far(x, z), z > centre(x)
            edge = min(X - abs(x), Z1 - z)
            h = 0
            if d < 3.6:
                b.set(x, -1, z, TAR())
                if d < 0.5 and x % 5 in (0, 1, 2) and R.random() < 0.85:
                    b.set(x, -1, z, 'white_concrete' if R.random() < 0.7 else 'light_gray_concrete')
                elif 3.0 < d and R.random() < 0.5:
                    b.set(x, -1, z, 'andesite')
            elif d < 4.6:
                b.set(x, -1, z, R.choices(['stone_bricks', 'cracked_stone_bricks', 'mossy_stone_bricks'], [6, 2, 3])[0])
            elif not inner and d < 7.4 and -11 <= x:
                b.set(x, -1, z, R.choices(['stone_bricks', 'andesite', 'mossy_cobblestone', GRASS], [5, 4, 3, 2])[0])
            else:
                b.set(x, -1, z, GRASS)
                if inner:
                    # The bank: a wall of old stone, then up in steps under the trees.
                    h = int(max(0, min(5, 1.6 + (d - 5.6) * 0.62, edge * 0.7)))
                    for y in range(h):
                        b.set(x, y, z, (R.choices(['stone_bricks', 'mossy_stone_bricks', 'mossy_cobblestone', 'stone'], [4, 4, 2, 2])[0] if d < 6.6 else 'dirt') if y < h - 1 or d < 6.0 else GRASS)
            high[x, z] = h

    # Lanterns: a post, a light that may or may not burn, a small roof. Along the near kerb, round the outside of the bend, and one across.
    lamps = [(-9, 0), (-3, 0), (3, 0), (9, 0), (15, 1), (20, 5), (25, 12), (-3, 9)]
    for x, z in lamps:
        for y in range(5):
            b.set(x, y, z, 'air')
        b.set(x, -1, z, 'chiseled_stone_bricks')
        b.set(x, 0, z, 'stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]')
        b.set(x, 1, z, 'waxed_exposed_copper_bulb[lit=false,powered=false]')
        b.set(x, 2, z, slab('stone_brick'))
    print('lamps', lamps)

    # The guard rail: on the kerb west of the lanterns, and between those round the bend. Something went into it.
    for x in range(-X, -10):
        if not -17 <= x <= -12:
            b.set(x, 0, 0, plate('north') if x % 4 else 'polished_andesite')
            if x % 4 == 0:
                b.set(x, 1, 0, slab('polished_andesite'))
    for x, y, z, m in ((-17, 0, -1, plate('east')), (-16, 0, -2, plate('north', 'top')), (-14, 0, -3, 'iron_trapdoor[facing=east,half=bottom,open=false,powered=false,waterlogged=false]'),
                       (-12, 0, -1, plate('west')), (-13, 0, -2, 'polished_andesite'), (-11, 0, 0, 'cracked_stone_bricks')):
        b.set(x, y, z, m)
    done = set()
    for x in range(11, X + 1):
        for z in range(Z0, Z1 + 1):
            if 4.6 <= far(x, z) < 5.7 and z < centre(x) and (x, z) not in [l for l in lamps] and high[x, z] == 0:
                if far(x - 1, z) < 4.6 or far(x, z + 1) < 4.6:
                    b.set(x, 0, z, 'andesite_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]' if (x + z) % 3 == 0 else plate('north' if far(x, z + 1) < 4.6 else 'east'))

    # The van: on its rims, its back in the rail, grass up through where the engine was.
    W = lambda: R.choices(['white_concrete', 'light_gray_concrete', 'white_terracotta'], [6, 3, 1])[0]
    fill(-16, 0, 1, -12, 0, 3, 'black_concrete')
    for z in (1, 2, 3):
        for x in (-16, -15, -14, -13):
            b.set(x, 1, z, W())
            b.set(x, 2, z, slab('smooth_quartz'))
        b.set(-12, 1, z, slab('smooth_quartz'))
        b.set(-12, 0, z, W() if z != 2 else 'iron_block')
    for x in (-15, -14):
        b.set(x, 0, 2, 'air'), b.set(x, 0, 1, W()), b.set(x, 0, 3, W())
    for x in (-15, -13):
        b.set(x, 1, 3, 'gray_stained_glass')
        b.set(x, 1, 1, 'gray_stained_glass')
    b.set(-14, 1, 2, 'cobweb'), b.set(-14, 0, 2, 'cobweb')
    b.set(-13, 1, 2, 'light_gray_stained_glass')
    b.set(-16, 1, 1, 'air'), b.set(-16, 2, 1, 'air'), b.set(-16, 2, 2, 'air')
    b.set(-16, 0, 1, 'moss_block'), b.set(-16, 1, 1, 'fern')
    b.set(-12, 1, 1, 'moss_carpet[]'.replace('[]', '')), b.set(-13, 2, 4, 'air'), b.set(-17, 0, 3, 'pink_petals[facing=east,flower_amount=3]')
    b.set(-12, 0, 0, 'air')
    for x, z in ((-11, 2), (-11, 1), (-17, 2), (-14, 4), (-12, 4)):
        b.set(x, 0, z, R.choice(['short_grass', 'fern']))
        b.set(x, -1, z, 'moss_block')
    # What the tyres left.
    for i in range(10):
        b.set(-10 + i, -1, 3 + (i > 5), 'black_terracotta'), b.set(-10 + i, -1, 5 + (i > 5), 'black_terracotta') if i % 4 else None

    # The flower stall, shut.
    for x in range(4, 10):
        for z in range(-9, -5):
            b.set(x, -1, z, 'spruce_planks')
            for y in range(4):
                wall = x in (4, 9) or z in (-9, -6)
                b.set(x, y, z, 'air')
                if (x in (4, 9)) and z in (-9, -6):
                    b.set(x, y, z, log('stripped_dark_oak_log'))
                elif wall and z == -6:
                    b.set(x, y, z, ['spruce_planks', 'barrel[facing=south,open=false]', 'spruce_trapdoor[facing=north,half=bottom,open=true,powered=false,waterlogged=false]', 'dark_oak_planks'][0 if y == 0 else 2 if y in (1, 2) else 3])
                elif wall:
                    b.set(x, y, z, 'spruce_planks' if y < 3 else 'dark_oak_planks')
    for x in range(3, 11):
        for i, z in enumerate((-4, -5, -6)):
            b.set(x, 3 if i == 0 else 4, z, slab('cherry' if x % 2 else 'smooth_quartz', 'top' if i == 0 else 'bottom'))
        for z in (-7, -8, -9, -10):
            b.set(x, 4, z, slab('dark_oak'))
    for x, m in ((4, 'potted_poppy'), (5, 'potted_pink_tulip'), (7, 'potted_cherry_sapling'), (8, 'potted_lily_of_the_valley'), (9, 'potted_dead_bush')):
        b.set(x, 0, -5, slab('spruce', 'top') if x != 7 else 'barrel[facing=up,open=false]')
        b.set(x, 1, -5, m)
    b.set(3, 0, -6, 'water_cauldron[level=2]'), b.set(10, 0, -6, 'composter[level=7]'), b.set(10, 1, -6, 'flowering_azalea')
    b.set(5, 0, -4, 'pink_petals[facing=north,flower_amount=4]')

    # Cherry trees, on the bank and behind the kerb.
    LEAF = 'cherry_leaves[distance=1,persistent=true,waterlogged=false]'
    for x, z, t in ((-20, 13, 4), (-12, 16, 5), (-6, 14, 4), (1, 17, 5), (7, 14, 4), (12, 21, 3), (-22, -8, 5), (-13, -9, 5), (-3, -10, 5), (15, -8, 5), (22, -4, 4)):
        y0 = high[x, z]
        r = 3.1
        for a in range(-4, 5):
            for c in range(-4, 5):
                for y in range(-1, 4):
                    if math.sqrt(a * a + c * c + (y * 1.5) ** 2) < r + R.uniform(-0.6, 0.5) and b.get(x + a, y0 + t + y, z + c) == 'air' and far(x + a, z + c) > 2.2:
                        b.set(x + a, y0 + t + y, z + c, LEAF)
        fill(x, y0, z, x, y0 + t, z, log('cherry_log'))
        for a in range(-4, 5):
            for c in range(-4, 5):
                p = (x + a, z + c)
                if p in high and high[p] >= 0 and b.get(x + a, high[p], z + c) == 'air' and b.get(x + a, high[p] - 1, z + c) == GRASS and R.random() < 0.45:
                    b.set(x + a, high[p], z + c, f'pink_petals[facing={R.choice(["north", "east", "south", "west"])},flower_amount={R.randint(1, 4)}]')
    for (x, z), h in high.items():
        under = b.get(x, h - 1, z)
        if b.get(x, h, z) == 'air':
            if under == GRASS and R.random() < 0.3:
                b.set(x, h, z, R.choice(['short_grass', 'short_grass', 'fern', 'pink_tulip', 'azure_bluet']))
            elif under in ('moss_block', 'coarse_dirt') and h == 0 and under == 'moss_block':
                b.set(x, 0, z, 'short_grass')
    lo = b.save('broken_mile')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def last_lesson():
    """A clearing among old cedars, and the scar that something left going out of it along +x; past the clearing, on +z, a small
    wooden schoolhouse that nobody has used for years. (sanctum/LastLesson.java has the same scar.)"""
    b, R = Build(), random.Random(77)
    X0, X1, Z0, Z1 = -20, 31, -18, 30
    GRASS, PODZOL = 'grass_block[snowy=false]', 'podzol[snowy=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    stair = lambda m, f, h='bottom': f'{m}_stairs[facing={f},half={h},shape=straight,waterlogged=false]'
    pane = lambda a: 'glass_pane[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    LEAF = 'spruce_leaves[distance=1,persistent=true,waterlogged=false]'

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    def scar(x, z):
        wide = 2.2 + 0.07 * x
        return 0 if x < 4 or abs(z) > wide else math.ceil(min(3, (x - 2) / 3) * (1 - (abs(z) / (wide + 0.5)) ** 2))

    school = lambda x, z, m=0: abs(x) <= 8 + m and 13 - m <= z <= 27 + m
    fill(X0, -7, Z0, X1, -2, Z1, 'dirt')
    fill(X0, 0, Z0, X1, 17, Z1, 'air')
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            d = math.hypot(x, z)
            open_ = d < 9 or abs(z) < 5 and x > 0
            b.set(x, -1, z, R.choices([GRASS, PODZOL, 'moss_block', 'coarse_dirt'], [10, 2, 1, 1] if open_ else [4, 8, 2, 1])[0])
            if not open_ and not school(x, z, 1) and not (abs(x) < 2 and 0 < z < 14) and R.random() < 0.34:
                b.set(x, 0, z, R.choice(['fern', 'fern', 'short_grass', 'brown_mushroom', 'moss_carpet']))
            elif d < 9 and R.random() < 0.10 and abs(z) > 1:
                b.set(x, 0, z, 'short_grass')

    # The way to the school's door.
    for z in range(7, 14):
        for x in (-1, 0, 1):
            if R.random() < 0.75:
                b.set(x, -1, z, R.choice(['cobblestone', 'mossy_cobblestone', 'andesite', 'gravel']))
                b.set(x, 0, z, 'air')

    # Old cedars, close together, their first branches far up.
    trees = []
    for _ in range(4000):
        x, z = R.randint(X0 + 2, X1 - 2), R.randint(Z0 + 2, Z1 - 2)
        if math.hypot(x, z) < 10 or x > 0 and abs(z) < 6.5 or school(x, z, 3) or abs(x) < 4 and 0 < z < 14 or any(math.hypot(x - a, z - c) < 4.2 for a, c in trees):
            continue
        trees.append((x, z))
    for x, z in trees:
        h = R.randint(12, 16)
        thick = R.random() < 0.3
        for a, c in ((0, 0), (1, 0), (0, 1), (1, 1)) if thick else ((0, 0),):
            fill(x + a, 0, z + c, x + a, h - 2 if thick else h - 1, z + c, log('spruce_log'))
        for y in range(5 + R.randint(0, 2), h + 1):
            r = (h + 1 - y) * 0.33 + (0.9 if y % 2 else 0.1)
            for a in range(-4, 6):
                for c in range(-4, 6):
                    if math.hypot(a - thick / 2, c - thick / 2) < min(3.6, r + thick / 2) + R.uniform(-0.3, 0.2) and X0 <= x + a <= X1 and Z0 <= z + c <= Z1 and b.get(x + a, y, z + c) == 'air' and not school(x + a, z + c):
                        b.set(x + a, y, z + c, LEAF)
        for a, c in ((-1, 0), (0, -1), (2 if thick else 1, 0), (0, 2 if thick else 1)):
            if R.random() < 0.5 and b.get(x + a, 0, z + c) != log('spruce_log'):
                b.set(x + a, 0, z + c, log('spruce_log', 'x' if a else 'z'))

    # The scar: cut clean out of the ground, what is left of it glazed, the trees on its edge gone at the root.
    DEEP = lambda: R.choices(['deepslate', 'cobbled_deepslate', 'blackstone', 'tuff', 'amethyst_block', 'crying_obsidian'], [7, 4, 4, 2, 1.2, 0.5])[0]
    for x in range(4, X1 + 1):
        for z in range(-7, 8):
            n = scar(x, z)
            for y in range(n):
                b.set(x, -1 - y, z, 'air')
            if n:
                b.set(x, -1 - n, z, DEEP()), b.set(x, -2 - n, z, DEEP()), b.set(x, 0, z, 'air')
            elif any(scar(x + a, z + c) for a, c in ((0, 1), (0, -1), (1, 0))):
                b.set(x, -1, z, DEEP()), b.set(x, -2, z, DEEP()), b.set(x, -3, z, DEEP()), b.set(x, 0, z, 'air')
    for x, z, a in ((12, 6, 'z'), (19, -6, 'z'), (26, 6, 'z')):
        b.set(x, 0, z, log('spruce_log'))
        for i in range(2, 6):
            zz = z + (i if z > 0 else -i)
            if b.get(x, 0, zz) != log('spruce_log'):
                b.set(x, 0, zz, log('spruce_log', a))

    # ---- the schoolhouse: dark posts, white plaster, tall windows down both sides, a slate roof
    POST, BEAM = log('stripped_dark_oak_log'), 'dark_oak_planks'
    fill(-8, 0, 13, 8, 12, 27, 'air')
    fill(-7, -1, 14, 7, -1, 26, 'spruce_planks')
    fill(-8, -1, 13, 8, -1, 13, 'stone_bricks'), fill(-8, -1, 27, 8, -1, 27, 'stone_bricks')
    for x in range(-7, 8):
        for z in range(14, 27):
            side, end = abs(x) == 7, z in (14, 26)
            if not side and not end:
                b.set(x, 5, z, BEAM if z % 4 == 2 or x == 0 else 'spruce_planks')
                continue
            post = side and end or side and z in (17, 20, 23) or end and abs(x) == 3
            for y in range(6):
                m = POST if post else BEAM if y == 5 else 'white_terracotta'
                if not post and side and 1 <= y <= 3:
                    m = pane('z')
                elif not post and z == 14 and 4 <= abs(x) <= 6 and 1 <= y <= 2:
                    m = pane('x')
                elif not post and y == 0:
                    m = 'spruce_planks'
                b.set(x, y, z, m)
    for i, h in enumerate(('lower', 'upper')):
        b.set(0, i, 14, f'dark_oak_door[facing=south,half={h},hinge=left,open=false,powered=false]')
    b.set(-1, 1, 14, 'white_terracotta'), b.set(1, 1, 14, 'white_terracotta')
    # The roof, its ridge along z, and the white triangles under it.
    for x in range(-9, 10):
        up, half = divmod(9 - abs(x), 2)
        for z in range(12, 29):
            y = 5 + up
            m = slab('deepslate_tile', 'top' if half else 'bottom')
            if x == 0:
                m = 'deepslate_tiles'
            b.set(x, y, z, m)
            if half and up and x:
                pass
            if z in (14, 26) and abs(x) < 7:
                for yy in range(6, y):
                    b.set(x, yy, z, 'white_terracotta')
    for z in range(12, 29):
        b.set(0, 10, z, slab('deepslate_tile'))
    # Its porch, a bell, and a swing nobody took down.
    for x in (-2, 2):
        fill(x, 0, 12, x, 3, 12, log('stripped_dark_oak_log'))
    for x in range(-3, 4):
        b.set(x, 4, 12, slab('dark_oak')), b.set(x, 4, 13, slab('dark_oak')), b.set(x, 4, 11, slab('dark_oak'))
    b.set(2, 3, 11, 'air'), b.set(1, 3, 12, 'bell[attachment=ceiling,facing=north,powered=false]')
    b.set(-5, 0, 13, slab('spruce')), b.set(-6, 0, 13, slab('spruce'))

    # Inside: a blackboard, the teacher's desk, a few desks pushed to the walls, flowers still in their pot. The floor is clear.
    for x in range(-2, 3):
        for y in (1, 2, 3):
            b.set(x, y, 26, 'green_terracotta' if y < 3 else BEAM)
    b.set(0, 0, 24, 'spruce_planks'), b.set(-1, 0, 24, slab('spruce', 'top')), b.set(1, 0, 24, slab('spruce', 'top')), b.set(1, 1, 24, 'potted_cornflower')
    for x, z, f in ((-5, 16, 'west'), (-5, 18, 'west'), (-5, 21, 'west'), (5, 24, 'east'), (5, 16, 'east')):
        b.set(x + (1 if f == 'east' else -1), 0, z, slab('spruce', 'top'))
        b.set(x, 0, z, stair('spruce', 'west' if f == 'east' else 'east'))
    b.set(-6, 1, 21, 'potted_fern'), b.set(6, 0, 25, 'bookshelf'), b.set(5, 0, 25, 'bookshelf'), b.set(6, 1, 25, slab('spruce')), b.set(-6, 0, 25, 'barrel[facing=up,open=false]')
    for z in (18, 23):
        b.set(3, 4, z, 'lantern[hanging=true,waterlogged=false]'), b.set(-3, 4, z, 'lantern[hanging=true,waterlogged=false]')
    lo = b.save('last_lesson')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def seven_palms():
    """A small seaside hotel and the walk along the shore before it: the walk along x, beach and sea on -z, on +z a garden, the
    hotel, and in it the room with a table by its long window. (sanctum/SevenPalms.java is staged on it.)"""
    b, R = Build(), random.Random(707)
    X, Z0, Z1 = 28, -22, 23
    log = lambda m, a='y': f'{m}[axis={a}]'
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    stair = lambda m, f, h='bottom': f'{m}_stairs[facing={f},half={h},shape=straight,waterlogged=false]'
    pane = lambda a: 'glass_pane[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    trap = lambda m, f, h='bottom', o='true': f'{m}_trapdoor[facing={f},half={h},open={o},powered=false,waterlogged=false]'
    LEAF = 'jungle_leaves[distance=1,persistent=true,waterlogged=false]'
    GRASS = 'grass_block[snowy=false]'

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -7, Z0, X, -2, Z1, 'sandstone'), fill(-X, 0, Z0, X, 14, Z1, 'air')
    # The sea, inside a rim of rock and sand; the beach comes up out of it.
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            shore = -9.5 + 1.1 * math.sin(x * 0.21) + 0.5 * math.sin(x * 0.53 + 1)
            if z >= -3:
                b.set(x, -1, z, GRASS)
            elif z > shore:
                b.set(x, -1, z, 'sand')
            elif abs(x) == X or z == Z0:
                b.set(x, -1, z, R.choice(['sand', 'sandstone', 'stone', 'andesite']))
                if R.random() < 0.45:
                    b.set(x, 0, z, R.choice(['stone', 'andesite', slab('andesite'), slab('stone')]))
            else:
                deep = min(4, 1 + int((shore - z) * 0.55), X - abs(x) + 1, z - Z0 + 1)
                for y in range(1, deep + 1):
                    b.set(x, -y, z, 'water[level=0]')
                b.set(x, -deep - 1, z, 'sand')
                if deep > 2 and R.random() < 0.10:
                    b.set(x, -deep, z, 'seagrass')
    # The walk: pale stone, a low wall on the sea side with gaps for the steps down.
    for x in range(-X, X + 1):
        for z in range(-2, 3):
            b.set(x, -1, z, 'smooth_sandstone' if abs(z) == 2 or x % 6 == 0 else R.choice(['cut_sandstone', 'smooth_quartz', 'smooth_quartz', 'diorite']) if (x + z) % 2 else 'smooth_quartz')
        if not (-3 <= x <= 1 or 12 <= x <= 14 or -16 <= x <= -14):
            b.set(x, 0, -3, slab('smooth_quartz') if x % 4 else 'smooth_quartz')
        b.set(x, -1, -3, 'smooth_sandstone')
        if x % 8 == 4:
            b.set(x, 0, 3, 'smooth_quartz'), b.set(x, 1, 3, 'lantern[hanging=false,waterlogged=false]')
    # Loungers and parasols on the sand.
    for x, col in ((-21, 'light_blue'), (-11, 'yellow'), (5, 'light_blue'), (18, 'yellow'), (24, 'light_blue')):
        for y in range(3):
            b.set(x, y, -6, 'birch_fence[east=false,north=false,south=false,waterlogged=false,west=false]')
        for a in (-1, 0, 1):
            for c in (-1, 0, 1):
                b.set(x + a, 3, -6 + c, f'{col}_carpet' if a or c else f'{col}_wool')
                if a or c:
                    b.set(x + a, 3, -6 + c, f'{col if (a + c) % 2 else "white"}_carpet')
        for a in (-1, 0, 1):
            for c in (-1, 0, 1):
                if a or c:
                    # (carpets need something under them: birch trapdoors, shut)
                    b.set(x + a, 2, -6 + c, trap('birch', 'north', 'top', 'false'))
        for dx in (-1, 1):
            b.set(x + dx, 0, -7, stair('birch', 'south')), b.set(x + dx, 0, -8, slab('birch'))
    # Seven palms: along the garden, and two on the beach.
    for x, z, h, dx, dz in ((-22, 5, 7, 1, -1), (-13, 5, 6, -1, -1), (-7, 5, 8, 1, 0), (9, 5, 7, 0, -1), (17, 5, 8, 1, -1), (-26, -7, 7, 1, -1), (-17, -7, 6, 1, -1)):
        y, px, pz = 0, x, z
        for i in range(h):
            b.set(px, i, pz, log('jungle_log'))
            if i in (2, h - 3):
                px, pz = px + (dx if i == 2 else 0), pz + (dz if i != 2 else 0)
                b.set(px, i, pz, log('jungle_log'))
        top = h
        b.set(px, top, pz, LEAF)
        for a, c in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (-1, 1), (1, -1), (-1, -1)):
            reach_ = 4 if not (a and c) else 3
            for i in range(1, reach_):
                yy = top + (0 if i < 2 else -1 if i < 3 else -2)
                q = (px + a * i, yy, pz + c * i)
                if abs(q[0]) <= X and Z0 <= q[2] <= Z1:
                    b.set(*q, LEAF)
        b.set(px + 1, top - 1, pz, 'cocoa[age=2,facing=west]') if b.get(px + 1, top - 1, pz) == 'air' else None
    # The garden.
    for x in range(-X, X + 1):
        for z in range(3, 8):
            if b.get(x, 0, z) == 'air' and abs(x) > 1 and R.random() < 0.42:
                b.set(x, 0, z, R.choice(['fern', 'short_grass', 'orange_tulip', 'pink_tulip', 'azure_bluet', 'flowering_azalea', 'fern']))
    for z in range(3, 9):
        for x in (-1, 0, 1):
            b.set(x, -1, z, 'smooth_sandstone'), b.set(x, 0, z, 'air')

    # ---- the hotel: white, three floors, balconies, a flat roof with plants on it
    W, F = 'white_concrete', 'smooth_quartz'
    fill(-14, -1, 9, 14, -1, 21, 'birch_planks')
    fill(-15, -1, 8, 15, -1, 8, 'smooth_sandstone')
    for level in range(3):
        y0 = level * 4
        for x in range(-14, 15):
            for z in range(10, 22):
                side, end = abs(x) == 14, z in (10, 21)
                for y in range(y0, y0 + 4):
                    m = 'air'
                    if y == y0 + 3:
                        m = F
                    elif side or end:
                        m = W
                        if side and z % 4 in (0, 1) and y > y0:
                            m = pane('z')
                    b.set(x, y, z, m)
        if level:
            # The rooms up there: a door on to each balcony, shutters, washing.
            for x in range(-13, 14):
                k = (x + 14) % 7
                if k in (2, 3, 4):
                    for y in (y0, y0 + 1):
                        b.set(x, y, 10, pane('x'))
                b.set(x, y0 - 1, 9, slab('smooth_quartz', 'top')), b.set(x, y0 - 1, 8, slab('smooth_quartz', 'top'))
                b.set(x, y0, 8, 'white_stained_glass_pane[east=true,north=false,south=false,waterlogged=false,west=true]' if k else 'birch_fence[east=true,north=false,south=false,waterlogged=false,west=true]')
                if k == 0:
                    b.set(x, y0, 9, 'birch_planks'), b.set(x, y0 + 1, 9, R.choice(['potted_fern', 'potted_azalea_bush', 'potted_pink_tulip']))
    fill(-14, 12, 10, 14, 12, 21, F)
    for x in range(-14, 15):
        for z in (10, 21):
            b.set(x, 13, z, slab('smooth_quartz'))
    for x, z in ((-12, 12), (-6, 12), (5, 12), (12, 12)):
        b.set(x, 13, z, 'flowering_azalea')
    for x in (-13, -7, 7, 13):
        for y in range(3):
            b.set(x, y, 8, 'quartz_pillar[axis=y]')

    # The room: x -5..5, z 11..18. A long window on the sea, a door beside it, a table, a chair, a bed made up, a picture.
    for y in range(3):
        for z in range(11, 20):
            b.set(-6, y, z, W), b.set(6, y, z, W)
        for x in range(-5, 6):
            b.set(x, y, 19, 'birch_planks' if y == 0 else W)
    fill(-5, 0, 11, 5, 2, 18, 'air')
    fill(-5, -1, 11, 5, -1, 18, 'stripped_birch_log[axis=x]')
    for x in range(-4, 3):
        for y in range(3):
            b.set(x, y, 10, pane('x'))
    for i, h in enumerate(('lower', 'upper')):
        b.set(4, i, 10, f'birch_door[facing=south,half={h},hinge=right,open=false,powered=false]')
    b.set(4, 2, 10, W)
    b.set(1, 0, 13, slab('smooth_quartz', 'top')), b.set(2, 0, 13, slab('smooth_quartz', 'top'))
    b.set(2, 1, 13, 'potted_blue_orchid')
    b.set(-4, 0, 12, stair('birch', 'west'))
    for x, half in ((-5, 'head'), (-4, 'foot')):
        b.set(x, 0, 16, f'light_blue_bed[facing=west,occupied=false,part={half}]')
    b.set(-5, 0, 15, 'birch_planks'), b.set(-5, 1, 15, 'lantern[hanging=false,waterlogged=false]')
    b.set(5, 0, 18, 'bookshelf'), b.set(5, 1, 18, 'bookshelf'), b.set(4, 0, 18, 'chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=true,slot_3_occupied=true,slot_4_occupied=false,slot_5_occupied=true]')
    b.set(5, 0, 14, 'barrel[facing=up,open=false]'), b.set(5, 1, 14, 'potted_bamboo')
    for x in (-2, -1, 0, 1):
        b.set(x, 0, 16, 'light_blue_carpet' if x % 2 else 'white_carpet'), b.set(x, 0, 17, 'white_carpet' if x % 2 else 'light_blue_carpet')
    b.set(0, 2, 18, 'air')
    # What is behind the rest of the ground floor's front: a lobby one side, shut shutters on the other.
    for x in list(range(-12, -7)) + list(range(8, 13)):
        for y in (0, 1, 2):
            b.set(x, y, 10, pane('x'))
    lo = b.save('seven_palms')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def still_yard():
    """A training yard among trees, a gate at its near end, a dojo at its far one, straw dummies between, and a log hung on a frame.
    (sanctum/StillYard.java is staged on it.)"""
    b, R = Build(), random.Random(424)
    X, Z0, Z1 = 17, -14, 29
    log = lambda m, a='y': f'{m}[axis={a}]'
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    fence = lambda m, *on: f'{m}_fence[' + ','.join(f'{d}={"true" if d in on else "false"}' for d in ('east', 'north', 'south')) + f',waterlogged=false,west={"true" if "west" in on else "false"}]'
    stair = lambda m, f, h='bottom': f'{m}_stairs[facing={f},half={h},shape=straight,waterlogged=false]'
    lamp = lambda h: f'lantern[hanging={h},waterlogged=false]'
    leaf = lambda m: f'{m}_leaves[distance=1,persistent=true,waterlogged=false]'
    GRASS, POST, BEAM, PAPER = 'grass_block[snowy=false]', log('stripped_dark_oak_log'), 'dark_oak_planks', 'white_stained_glass_pane'
    pane = lambda a: PAPER + '[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -6, Z0, X, -2, Z1, 'dirt'), fill(-X, 0, Z0, X, 15, Z1, 'air')
    yard = lambda x, z: abs(x) <= 8 and -8 <= z <= 12
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            if yard(x, z):
                edge = abs(x) == 8 or z == -8
                b.set(x, -1, z, 'stone_bricks' if edge else R.choices(['packed_mud', 'coarse_dirt', 'gravel', 'rooted_dirt'], [9, 3, 1, 1])[0])
                continue
            b.set(x, -1, z, R.choices([GRASS, 'moss_block', 'podzol[snowy=false]'], [8, 3, 1])[0])
            if R.random() < 0.3 and not (abs(x) < 3 and z < -7) and z < 13:
                b.set(x, 0, z, R.choice(['short_grass', 'fern', 'short_grass', 'moss_carpet', 'pink_petals[facing=north,flower_amount=3]', 'azure_bluet']))
    # Stepping stones up to the dojo's step, and in through the gate.
    for z in list(range(Z0, -8)):
        for x in (-1, 0, 1):
            b.set(x, -1, z, R.choice(['stone', 'andesite', 'polished_andesite', 'stone_bricks'])), b.set(x, 0, z, 'air')

    # The wall across the front, white under tiles, and the gate in it.
    for x in range(-X, X + 1):
        if abs(x) <= 2:
            continue
        b.set(x, 0, -10, 'stone_bricks'), b.set(x, 1, -10, 'white_terracotta' if x % 4 else POST), b.set(x, 2, -10, slab('deepslate_tile'))
    for x in (-2, 2):
        fill(x, 0, -10, x, 3, -10, POST), fill(x, 0, -8, x, 2, -8, fence('dark_oak'))
        b.set(x, 3, -9, log('stripped_dark_oak_log', 'z')), b.set(x, 3, -8, log('stripped_dark_oak_log', 'z')), b.set(x, 3, -11, log('stripped_dark_oak_log', 'z'))
    fill(-3, 3, -10, 3, 3, -10, log('stripped_dark_oak_log', 'x'))
    for x in range(-4, 5):
        for z, y, h in ((-12, 4, 'bottom'), (-11, 4, 'top'), (-10, 5, 'bottom'), (-9, 4, 'top'), (-8, 4, 'bottom')):
            b.set(x, y, z, slab('deepslate_tile', h))
    b.set(0, 4, -10, 'dark_oak_planks'), b.set(-1, 2, -10, lamp('true')), b.set(1, 2, -10, lamp('true'))

    # ---- the dojo: raised a step, dark posts, paper screens drawn aside in the middle, a deep tiled roof
    W, A, B_ = 9, 16, 25
    fill(-W - 1, -1, 13, W + 1, -1, B_ + 1, 'stone_bricks')
    for x in range(-W, W + 1):
        for z in range(14, B_ + 1):
            inside = z >= A
            b.set(x, 0, z, 'bamboo_mosaic' if inside and (x // 3 + z // 2) % 2 else 'bamboo_planks' if inside else 'spruce_planks')
            side, front, end = abs(x) == W, z == A, z == B_
            if z < A:
                continue
            post = (side and z in (A, 19, 22, B_)) or ((front or end) and abs(x) in (W, 6, 3))
            for y in range(1, 6):
                if not (side or front or end):
                    break
                m = POST if post else BEAM if y >= 4 else 'white_terracotta'
                if not post and y < 4:
                    if front:
                        m = 'air' if abs(x) < 3 else pane('x')
                    elif side:
                        m = pane('z') if y > 1 else 'spruce_planks'
                    elif y == 1:
                        m = 'spruce_planks'
                b.set(x, y, z, m)
    # (The screens that belong in the middle stand behind their neighbours.)
    for x in (-4, -5, 4, 5):
        for y in (1, 2, 3):
            b.set(x, y, A + 1, pane('x'))
    for x in range(-W, W + 1, 6):
        fill(x, 1, 14, x, 4, 14, POST)
    fill(-W, 5, 14, W, 5, 14, log('stripped_dark_oak_log', 'x'))
    for x in (-1, 0, 1):
        b.set(x, 0, 13, slab('stone_brick'))
    for x in (-6, 6):
        b.set(x, 4, 14, lamp('true'))
    b.set(-9, 5, 15, BEAM), b.set(9, 5, 15, BEAM)
    for k in range(9):
        y, h = 6 + k // 2, 'top' if k % 2 else 'bottom'
        x1, z0, z1 = W + 3 - k, 12 + k, B_ + 3 - k
        for x in range(-x1, x1 + 1):
            for z in range(z0, z1 + 1):
                if abs(x) == x1 or z in (z0, z1):
                    b.set(x, y, z, slab('deepslate_tile', h))
                    if k % 2 == 0 and k and b.get(x, y - 1, z) == 'air':
                        b.set(x, y - 1, z, 'air')
    fill(-3, 10, 20, 3, 10, 20, slab('polished_deepslate'))
    # A ceiling, so nobody looks up into the roof.
    for x in range(-W + 1, W):
        for z in range(A + 1, B_):
            b.set(x, 5, z, log('stripped_dark_oak_log', 'z') if x % 4 == 0 else 'spruce_planks')
    # Inside: a scroll, a stand for swords, cushions, a low table. Nothing on the floor in the middle.
    for y in (2, 3):
        b.set(0, y, B_, 'white_wool')
    b.set(0, 1, B_ - 1, slab('dark_oak')), b.set(-1, 1, B_ - 1, 'potted_bamboo'), b.set(1, 1, B_ - 1, 'candle[candles=2,lit=true,waterlogged=false]')
    for x in (-8, 8):
        for z in (18, 20, 23):
            b.set(x, 1, z, 'red_carpet' if x < 0 else 'blue_carpet')
    for z in (20, 21, 22):
        b.set(8, 2, z, 'air')
    b.set(-7, 1, 24, 'barrel[facing=up,open=false]'), b.set(-8, 1, 24, 'barrel[facing=up,open=false]'), b.set(7, 1, 24, 'chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=true,slot_2_occupied=false,slot_3_occupied=true,slot_4_occupied=false,slot_5_occupied=true]')
    for x in (-4, 4):
        b.set(x, 4, 21, lamp('true'))

    # Trees round it: cedars, and cherries by the yard.
    trees = []
    for _ in range(5000):
        x, z = R.randint(-X + 2, X - 2), R.randint(Z0 + 2, Z1 - 2)
        if abs(x) < 11 and z > -7 or abs(x) < 5 or abs(z + 10) < 2 or abs(x) < 14 and z > 11 or any(math.hypot(x - a, z - c) < 4.6 for a, c in trees):
            continue
        trees.append((x, z))
    for i, (x, z) in enumerate(trees):
        cherry = i % 3 == 0 or (abs(x), z) in ((12, 0),)
        m = 'cherry' if cherry else 'spruce'
        h = R.randint(5, 7) if cherry else R.randint(10, 13)
        fill(x, 0, z, x, h - 1, z, log(m + '_log'))
        for y in range(3 if cherry else 4, h + 2):
            r = (3.3 - 1.05 * abs(y - h + 0.6) if cherry else (h + 1 - y) * 0.36 + (0.9 if y % 2 else 0.2))
            for a in range(-4, 5):
                for c in range(-4, 5):
                    if math.hypot(a, c) < min(3.6, r) + R.uniform(-0.3, 0.3) and abs(x + a) <= X and Z0 <= z + c <= Z1 and b.get(x + a, y, z + c) == 'air' and not (abs(x + a) <= 12 and 11 <= z + c):
                        b.set(x + a, y, z + c, leaf(m))
        if cherry:
            for _ in range(9):
                a, c = R.randint(-3, 3), R.randint(-3, 3)
                if abs(x + a) <= X and Z0 <= z + c <= Z1 and b.get(x + a, 0, z + c) == 'air' and not yard(x + a, z + c) and z + c < 13:
                    b.set(x + a, 0, z + c, f'pink_petals[facing=north,flower_amount={R.randint(1, 4)}]')

    # The dummies, in straw; and the log on its frame. (The scene has its own, that can be cut.)
    for x, z in ((0, 3), (-2, 5), (1, 6), (-1, 8), (1, 10), (-6, 9), (6, 8), (5, 2)):
        b.set(x, 0, z, fence('spruce')), b.set(x, 1, z, log('hay_block'))
    for x in (-1, 1):
        fill(x, 0, 12, x, 1, 12, fence('spruce')), b.set(x, 2, 12, log('stripped_spruce_log', 'x'))
    b.set(0, 2, 12, log('stripped_spruce_log', 'x')), b.set(0, 1, 12, log('stripped_oak_log', 'z'))
    b.set(-7, 0, 11, 'barrel[facing=up,open=false]'), b.set(-7, 1, 11, slab('spruce')), b.set(7, 0, 11, log('hay_block', 'x')), b.set(7, 0, 10, log('hay_block', 'z'))
    lo = b.save('still_yard')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def last_crossing():
    """A crossing in a city that was fought over: broken buildings down both sides of the avenue, a signal down across it, rubble; and,
    past its far end, one room of a training hall with its walls still up. (sanctum/LastCrossing.java is staged on both.)"""
    b, R = Build(), random.Random(911)
    X, Z0, Z1 = 19, -20, 54
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    CC = lambda c: f'{c}_concrete'
    bars = lambda *on: 'iron_bars[' + ','.join(f'{d}={"true" if d in on else "false"}' for d in ('east', 'north', 'south')) + f',waterlogged=false,west={"true" if "west" in on else "false"}]'

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    RUBBLE = lambda: R.choice(['cobblestone', 'andesite', 'stone', 'gravel', 'light_gray_concrete', 'cobbled_deepslate', slab('smooth_stone'), slab('cobblestone'), slab('andesite')])
    ROAD = lambda: R.choices([CC('gray'), 'cyan_terracotta', 'gray_concrete_powder', 'cobbled_deepslate'], [16, 4, 2, 1])[0]
    fill(-X, -5, Z0, X, -2, Z1, 'stone'), fill(-X, 0, Z0, X, 30, Z1, 'air')
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            walk = abs(x) > 5 and not (-4 <= z <= 4)
            b.set(x, -1, z, 'smooth_stone' if walk and R.random() < 0.8 else 'andesite' if walk else ROAD())
    # The painted lines: a dashed one down the middle, and the crossings round the junction.
    for z in range(Z0, 34):
        if abs(z) > 7 and z % 4 < 2:
            b.set(0, -1, z, CC('white') if R.random() < 0.85 else ROAD())
    for x in range(-5, 6, 2):
        for z in (-7, -6, 6, 7):
            if R.random() < 0.88:
                b.set(x, -1, z, CC('white'))
    for z in range(-4, 5, 2):
        for x in (-8, -7, 7, 8):
            b.set(x, -1, z, CC('white'))

    # The buildings: frames of concrete with floors every four, windows mostly out, tops broken off, a corner gone.
    def tower(x0, x1, z0, z1, high, wall, face, seed):
        r = random.Random(seed)
        cx, cz = r.choice((x0, x1)), r.choice((z0, z1))
        top = {}
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                gone = max(0, 7 - math.hypot(x - cx, z - cz)) * 1.5
                top[x, z] = max(1, round(high - gone - 1.6 * abs(math.sin(x * 1.3 + seed) + math.cos(z * 1.7))))
        for (x, z), h in top.items():
            side, end = x in (x0, x1), z in (z0, z1)
            for y in range(h + 1):
                floor = y % 4 == 3
                if not (side or end):
                    if floor and r.random() < 0.93:
                        b.set(x, y, z, 'smooth_stone')
                    continue
                pillar = side and end or (side and (z - z0) % 4 == 0) or (end and (x - x0) % 4 == 0)
                if floor or pillar:
                    b.set(x, y, z, wall if r.random() < 0.9 else 'cobblestone')
                elif y == h or r.random() < 0.16:
                    b.set(x, y, z, 'air')
                elif y % 4 == 0 and y:
                    b.set(x, y, z, wall)
                elif r.random() < 0.34:
                    b.set(x, y, z, 'gray_stained_glass_pane[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('false', 'true', 'true', 'false') if side else ('true', 'false', 'false', 'true')))
                elif r.random() < 0.2:
                    b.set(x, y, z, bars('north', 'south') if side else bars('east', 'west'))
            if h > 3 and r.random() < 0.13:
                b.set(x, h + 1, z, bars())
        # What came off it lies at its foot, highest against the wall.
        for _ in range(70):
            k = abs(r.gauss(0, 1.5))
            x, z = round(face * (6.6 + -k * 0.9)) if r.random() < 0.7 else r.randint(x0, x1), r.randint(z0, z1)
            if abs(x) < 3.5 or abs(z) < 5 and abs(x) < 9:
                continue
            y = 0
            while y < 3 and b.get(x, y, z) not in ('air', None):
                y += 1
            if y == 0 or r.random() < 0.4 and 'slab' not in str(b.get(x, y - 1, z)) and y < 3:
                b.set(x, y, z, RUBBLE())

    for i, (z0, z1, hl, hr) in enumerate(((-19, -11, 12, 15), (6, 15, 16, 11), (18, 27, 10, 17), (29, 36, 14, 12))):
        tower(-18, -8, z0, z1, hl, ['light_gray_concrete', 'white_terracotta', 'bricks', 'light_gray_terracotta'][i], -1, 40 + i)
        tower(8, 18, z0, z1, hr, ['brown_terracotta', 'light_gray_concrete', 'cyan_terracotta', 'white_concrete'][i], 1, 60 + i)
    # The way out at the back, blocked by what fell across it.
    for x in range(-X, X + 1):
        for y in range(0, max(1, round(5 - abs(x) * 0.12 + R.uniform(-1.3, 1.3)))):
            b.set(x, y, 33, RUBBLE() if y == 0 or R.random() < 0.9 else 'air')
            if y < 3:
                b.set(x, y, 32, 'cobblestone' if y == 0 else RUBBLE())
    # A signal down over the kerb, and one still up; cracks in the road; a hoarding.
    for z in range(-3, 3):
        b.set(6, 0, z, log('polished_basalt', 'z'))
    b.set(6, 0, 3, 'black_concrete'), b.set(6, 0, 4, 'redstone_lamp[lit=false]')
    fill(-6, 0, 5, -6, 4, 5, 'polished_basalt[axis=y]'), b.set(-5, 4, 5, 'black_concrete'), b.set(-4, 4, 5, 'black_concrete'), b.set(-5, 3, 5, 'red_stained_glass')
    x = -5
    for z in range(8, 28):
        x += R.choice((0, 0, 1))
        if abs(x) < 6 and z % 7:
            b.set(x, -1, z, 'cobbled_deepslate')
    for x, z in ((-4, -9), (4, -11), (-3, 24), (4, 20), (5, 12), (-5, 17), (4, 26)):
        b.set(x, 0, z, RUBBLE())
    # Whatever was parked there: two cars, on their rims, roofs in.
    for x, z, c in ((-4, -14, 'white'), (4, 27, 'blue')):
        fill(x, 0, z, x + 1, 0, z + 3, CC(c)), fill(x, 1, z + 1, x + 1, 1, z + 2, slab('smooth_stone')), b.set(x, 0, z, 'black_concrete'), b.set(x + 1, 0, z + 3, 'black_concrete')

    # ---- the hall: polished boards, white walls, one side of paper; nothing in it but the floor
    fill(-7, -1, 39, 7, -1, 51, 'spruce_planks'), fill(-7, 0, 39, 7, 6, 51, 'white_terracotta'), fill(-6, 0, 40, 6, 4, 50, 'air')
    for x in range(-6, 7):
        for z in range(40, 51):
            b.set(x, -1, z, 'stripped_oak_log[axis=z]' if x % 2 else 'oak_planks'), b.set(x, 5, z, log('stripped_dark_oak_log', 'x') if z % 3 == 0 else 'spruce_planks')
    for z in range(39, 52, 3):
        for x in (-7, 7):
            fill(x, 0, z, x, 5, z, log('stripped_dark_oak_log'))
    for x in range(-6, 7, 3):
        fill(x, 0, 51, x, 5, 51, log('stripped_dark_oak_log')), fill(x, 0, 39, x, 5, 39, log('stripped_dark_oak_log'))
    for z in range(40, 51):
        if z % 3:
            for y in (1, 2, 3):
                b.set(7, y, z, 'white_stained_glass')
            b.set(8, 2, z, 'light[level=15,waterlogged=false]')
            b.set(-7, 0, z, 'spruce_planks'), b.set(7, 0, z, 'spruce_planks')
    for x, y, z in ((-4, 4, 42), (4, 4, 42), (-4, 4, 48), (4, 4, 48)):
        b.set(x, y, z, 'light[level=12,waterlogged=false]')
    b.set(0, 2, 51, 'white_wool'), b.set(0, 3, 51, 'white_wool')
    lo = b.save('last_crossing')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def pure_love():
    """The grounds of an old school in the hills, at night, after most of it has come down: a paved court with a hall broken open behind it,
    a wing down each side, and the gate and its wall at the far end. (sanctum/PureLove.java is staged down the middle of it.)"""
    b, R = Build(), random.Random(1212)
    X, Z0, Z1 = 21, -30, 46
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    stair = lambda m, f, h='bottom': f'{m}_stairs[facing={f},half={h},shape=straight,waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    POST = log('stripped_dark_oak_log')
    RUBBLE = lambda: R.choice(['cobblestone', 'andesite', 'stone_bricks', 'cracked_stone_bricks', 'deepslate_tiles', slab('deepslate_tile'), slab('dark_oak'), slab('stone_brick'), 'white_terracotta', log('stripped_dark_oak_log', 'x')])
    PAVE = lambda: R.choices(['stone_bricks', 'cracked_stone_bricks', 'andesite', 'polished_andesite', 'gravel', 'mossy_stone_bricks'], [8, 5, 5, 4, 1, 2])[0]

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -6, Z0, X, -2, Z1, 'stone'), fill(-X, 0, Z0, X, 30, Z1, 'air')
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            court = abs(x) <= 11 and -13 <= z <= 25
            path = abs(x) <= 3 and z > 25
            b.set(x, -1, z, PAVE() if court or path else R.choices(['grass_block[snowy=false]', 'coarse_dirt', 'podzol[snowy=false]'], [7, 3, 2])[0])
            if court and (x in (-11, 11) or z in (-13, 25)):
                b.set(x, -1, z, 'polished_andesite')
            elif not court and not path and z > 26 and R.random() < 0.2:
                b.set(x, 0, z, R.choice(['short_grass', 'fern']))
    # Where it has been hit already: shallow bowls in the paving, the slabs round them tipped up.
    for cx, cz, r in ((-7, 5, 2.6), (6, 12, 3.0), (7, -5, 2.2), (-5, 17, 2.4), (-8, -8, 1.8)):
        for x in range(-X, X + 1):
            for z in range(Z0, Z1 + 1):
                d = math.hypot(x - cx, z - cz) + R.uniform(-0.3, 0.3)
                if d < r:
                    b.set(x, -1, z, 'air' if d < r * 0.75 else 'cobbled_deepslate'), b.set(x, -2, z, R.choice(['cobbled_deepslate', 'gravel', 'tuff']))
                elif d < r + 0.9 and abs(x) > 2 and R.random() < 0.6:
                    b.set(x, 0, z, R.choice([slab('stone_brick'), slab('andesite'), 'cobblestone_stairs[facing=%s,half=bottom,shape=straight,waterlogged=false]' % R.choice(['north', 'south', 'east', 'west'])]))

    def hall(x0, x1, z0, z1, along, wreck):
        """Dark posts and white plaster on a stone foot, under a tiled roof; ``wreck(x, z)`` is how high it still stands there."""
        cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
        for x in range(x0 - 1, x1 + 2):
            for z in range(z0 - 1, z1 + 2):
                up = wreck(x, z) + R.uniform(-0.8, 0.8)
                inside = x0 <= x <= x1 and z0 <= z <= z1
                off = abs(x - cx) if along == 'z' else abs(z - cz)
                wide = ((x1 - x0) if along == 'z' else (z1 - z0)) / 2 + 1
                if inside:
                    b.set(x, -1, z, 'spruce_planks')
                    wall, end = x in (x0, x1), z in (z0, z1)
                    if wall or end:
                        post = wall and end or (wall and (z - z0) % 4 == 0) or (end and (x - x0) % 4 == 0)
                        for y in range(0, 9):
                            if y > up:
                                break
                            k = y % 5
                            m = POST if post else 'stone_bricks' if y == 0 else 'dark_oak_planks' if k == 4 else 'white_terracotta'
                            if not post and k in (2, 3) and ((z - z0) if wall else (x - x0)) % 4 == 2:
                                m = 'air' if R.random() < 0.6 else 'black_stained_glass'
                            b.set(x, y, z, m)
                    elif up > 4 and R.random() < 0.9:
                        b.set(x, 4, z, 'spruce_planks')
                    elif R.random() < 0.35:
                        b.set(x, 0, z, RUBBLE())
                # The roof, wherever the walls under it are still up; its beams a little further than its tiles.
                rise = (wide - off) * 0.5
                if up > 9.4:
                    b.set(x, 9 + int(rise), z, slab('deepslate_tile', 'top' if rise % 1 else 'bottom') if off > 0.6 else 'deepslate_tiles')
                    if not (inside and not (x in (x0, x1) or z in (z0, z1))):
                        for y in range(9, 9 + int(rise)):
                            if inside and b.get(x, y, z) == 'air':
                                b.set(x, y, z, 'white_terracotta')
                elif up > 8 and R.random() < 0.5:
                    b.set(x, 9 + int(rise), z, log('stripped_dark_oak_log', 'x' if along == 'z' else 'z'))

    # Behind them: the great hall, its middle fallen in (she stands up out of that). A wing on each side, one of them nearly flat.
    hall(-16, 16, -28, -17, 'x', lambda x, z: 1.2 + 0.075 * x * x)
    hall(-20, -14, -9, 22, 'z', lambda x, z: 12 - 0.13 * max(0, 9 - abs(z - 8)) ** 2 - (5 if z < -3 else 0))
    hall(14, 20, -9, 22, 'z', lambda x, z: 2.5 + 0.55 * max(0, z - 6) if z < 17 else 10.5)
    for _ in range(300):
        side = R.random()
        x, z = (R.randint(-18, 18), R.randint(-17, -13)) if side < 0.4 else (R.choice((-1, 1)) * round(13 - abs(R.gauss(0, 1.8))), R.randint(-9, 22))
        if abs(x) < 5 and z > -14 or b.get(x, -1, z) == 'air':
            continue
        y = 0
        while y < 3 and b.get(x, y, z) not in ('air', None):
            y += 1
        if y == 0 or y < 3 and R.random() < 0.35 and 'slab' not in str(b.get(x, y - 1, z)):
            b.set(x, y, z, RUBBLE())
    # The gate at the far end, and its wall; trees beyond.
    for x in range(-X, X + 1):
        if abs(x) > 3:
            fill(x, 0, 27, x, 2, 27, 'white_terracotta' if x % 5 else POST), b.set(x, 0, 27, 'stone_bricks'), b.set(x, 3, 27, slab('deepslate_tile'))
            if R.random() < 0.15:
                fill(x, 1, 27, x, 3, 27, 'air')
    for x in (-4, 4):
        fill(x, 0, 27, x, 6, 27, POST), fill(x, 0, 28, x, 4, 28, POST)
    fill(-6, 6, 27, 6, 6, 27, log('stripped_dark_oak_log', 'x'))
    for x in range(-7, 8):
        for z in (26, 27, 28):
            b.set(x, 7 if z != 27 else 8, z, slab('deepslate_tile', 'top' if z != 27 else 'bottom'))
        b.set(x, 7, 27, 'deepslate_tiles')
    LEAF = 'spruce_leaves[distance=1,persistent=true,waterlogged=false]'
    trees = []
    for _ in range(900):
        x, z = R.randint(-X + 2, X - 2), R.randint(31, Z1 - 2)
        if abs(x) < 3 or any(math.hypot(x - a, z - c) < 3.6 for a, c in trees):
            continue
        trees.append((x, z))
        h = R.randint(9, 14)
        fill(x, 0, z, x, h - 1, z, log('spruce_log'))
        for y in range(3, h + 2):
            r = (h + 2 - y) * 0.3 + (0.6 if y % 2 else 0)
            for a in range(-3, 4):
                for c in range(-3, 4):
                    if math.hypot(a, c) < min(3, r) and abs(x + a) <= X and z + c <= Z1 and b.get(x + a, y, z + c) == 'air':
                        b.set(x + a, y, z + c, LEAF)
    # A cherry that stood in the court, snapped; stone lamps, most of them out.
    fill(10, 0, 8, 10, 2, 8, log('cherry_log')), fill(7, 0, 8, 9, 0, 8, log('cherry_log', 'x'))
    for x, y, z in ((6, 0, 8), (6, 1, 8), (7, 1, 8), (6, 0, 7), (6, 0, 9), (8, 1, 8), (7, 0, 9)):
        b.set(x, y, z, 'cherry_leaves[distance=1,persistent=true,waterlogged=false]')
    for x, z, on in ((-10, -11, 1), (10, -11, 0), (-10, 1, 0), (10, 20, 1), (-10, 23, 1)):
        b.set(x, 0, z, 'stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]')
        b.set(x, 1, z, 'lantern[hanging=false,waterlogged=false]' if on else 'chiseled_stone_bricks'), b.set(x, 2, z, slab('stone_brick') if on else 'air')
    # (Enough of a moon to see a face by.)
    for x, y, z in ((-4, 6, 4), (4, 6, 4), (0, 7, -4), (0, 6, 14), (-6, 6, 20), (6, 6, 20), (0, 8, -13)):
        b.set(x, y, z, 'light[level=9,waterlogged=false]')
    lo = b.save('pure_love')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def king_takes_over():
    """One corridor of a place where people were locked up, long shut: cells down both sides, lamps down the middle of the ceiling, two
    walls across its far end and a hall behind them with its roof gone. (sanctum/KingTakesOver.java is staged down the middle of it.)"""
    b, R = Build(), random.Random(404)
    X, Z0, Z1 = 12, -17, 42
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    bars = lambda a: 'iron_bars[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    WALL = lambda: R.choices(['light_gray_concrete', 'andesite', 'stone', 'cracked_stone_bricks', 'light_gray_concrete_powder'], [14, 4, 3, 2, 2])[0]
    LOW = lambda: R.choices(['cyan_terracotta', 'gray_concrete', 'light_gray_terracotta'], [12, 2, 1])[0]
    FLOOR = lambda: R.choices(['smooth_stone', 'polished_andesite', 'andesite', 'gravel', 'cobblestone'], [10, 6, 3, 1, 1])[0]
    CEIL = lambda: R.choices(['stone', 'light_gray_concrete', 'andesite', 'cobblestone'], [6, 8, 3, 1])[0]
    RUBBLE = lambda: R.choice(['cobblestone', 'andesite', 'stone', slab('smooth_stone'), slab('cobblestone'), slab('andesite'), 'gravel'])

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -5, Z0, X, -2, Z1, 'stone'), fill(-X, -1, Z0, X, 8, Z1, WALL), fill(-X, 9, Z0, X, 24, Z1, 'air')
    # The corridor: its floor, the band of paint up to the shoulder, the beams across it.
    fill(-3, -1, Z0, 3, -1, 26, FLOOR), fill(-3, 0, Z0, 3, 5, 26, 'air'), fill(-3, 6, Z0, 3, 6, 26, CEIL)
    for z in range(Z0, 27):
        for x in (-4, 4):
            for y in range(6):
                b.set(x, y, z, LOW() if y < 2 else WALL())
        if z % 6 == 1:
            for x in range(-3, 4):
                b.set(x, 5, z, 'polished_andesite' if abs(x) > 2 or R.random() < 0.85 else 'air')
            fill(-3, 0, z, -3, 4, z, 'polished_andesite'), fill(3, 0, z, 3, 4, z, 'polished_andesite')
    for z in range(-14, 20, 6):
        b.set(0, 6, z, 'redstone_lamp[lit=false]'), b.set(-1, 6, z, 'iron_block'), b.set(1, 6, z, 'iron_block'), b.set(0, 5, z, 'light[level=10,waterlogged=false]')
    # Cells: bars, a gate standing open or lying flat, a shelf to sleep on, a slit of a window.
    for i, z in enumerate(range(-15, 16, 6)):
        for s in (-1, 1):
            x0, x1 = sorted((s * 5, s * 9))
            fill(x0, 0, z, x1, 4, z + 4, 'air'), fill(x0, -1, z, x1, -1, z + 4, FLOOR), fill(x0, 5, z, x1, 5, z + 4, CEIL)
            for zz in range(z, z + 5):
                gate = zz in (z + 2, z + 3) and (i + (s > 0)) % 3 != 1
                for y in range(4):
                    b.set(s * 4, y, zz, 'air' if gate and y < 3 or R.random() < 0.05 else bars('z'))
                b.set(s * 4, 4, zz, 'iron_block')
            b.set(s * 9, 0, z, slab('smooth_stone', 'top')), b.set(s * 9, 0, z + 1, slab('smooth_stone', 'top')), b.set(s * 9, 0, z + 2, slab('smooth_stone', 'top'))
            b.set(s * 9, 1, z, 'gray_carpet')
            b.set(s * 10, 3, z + 2, bars('z')), b.set(s * 11, 3, z + 2, 'air'), b.set(s * 12, 3, z + 2, 'air')
            if R.random() < 0.6:
                b.set(s * 8, 0, z + 4, 'cauldron')
            if R.random() < 0.4:
                b.set(s * 6, 0, z + 4, 'cobweb')
    # What has come down in it; cracks.
    for x, z in ((-3, -10), (-2, -10), (3, -5), (2, -11), (-3, 4), (3, 9), (-3, 13), (3, 15), (-2, 16), (3, -1), (-3, -4)):
        b.set(x, 0, z, RUBBLE())
    for x, z in ((-2, -10), (2, 9), (-1, 14), (1, -4)):
        b.set(x, 6, z, 'air'), b.set(x, 7, z, 'air')
    for _ in range(46):
        x, z = R.randint(-2, 2), R.randint(-15, 25)
        b.set(x, -1, z, R.choice(['cracked_stone_bricks', 'cobblestone', 'cobbled_deepslate']))
    # The way in, at the back; the two walls at the other end; the hall.
    fill(-1, 0, Z0, 1, 2, Z0, 'air')
    fill(-3, 0, 20, 3, 5, 20, WALL), fill(-3, 0, 27, 3, 5, 27, WALL), fill(-3, 0, 20, 3, 1, 20, LOW)
    fill(-10, 0, 28, 10, 12, 40, 'air'), fill(-10, -1, 28, 10, -1, 40, FLOOR)
    for x in range(-11, 12):
        for z in range(27, 42):
            if (abs(x) == 11 or z in (27, 41)) and not (z == 27 and abs(x) <= 3):
                h = 9 + round(1.6 * math.sin(x * 0.7) + 1.4 * math.cos(z * 0.9) + R.uniform(-1, 1))
                fill(x, 0, z, x, h, z, WALL)
            elif abs(x) < 11 and z > 27 and R.random() < 0.16 and (abs(x) > 4 or z > 37):
                b.set(x, 0, z, RUBBLE())
    fill(-3, 6, 27, 3, 8, 27, WALL)
    for z in (30, 34, 38):
        for x in range(-10, 11):
            if abs(x) > 5 - (z == 34) * 2 or R.random() < 0.2:
                b.set(x, 9, z, 'polished_andesite')
    for z in (13, 19, 24):
        b.set(0, 4, z, 'light[level=10,waterlogged=false]')
    for x, y, z in ((-6, 5, 30), (6, 5, 30), (0, 6, 34), (-6, 5, 38), (6, 5, 38), (0, 6, 30)):
        b.set(x, y, z, 'light[level=8,waterlogged=false]')
    lo = b.save('king_takes_over')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def detention(real):
    """What the curse has made of the inside of the detention centre: one hall that can't be in there, tier on tier of cells looking down into it,
    pipes as thick as a man where there should be sky, and the fronts of other buildings hanging out of its ceiling the wrong way up. Its floor is 37 across.

    There is one that stands in the Hush ({@code real}: curse/Lair.java, detention_centre), with the rest of the building round it, its door open and
    nobody in it; and the one a fighter finds themselves in, the same to the last stone (so nothing random may depend on which it is), its door shut:
    bearer/Bout.java puts that far under the ground for each of them, whole again each time."""
    b, R = Build(), random.Random(714)
    X, H = 18, 17
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    bars = lambda a: 'iron_bars[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    light = lambda n: f'light[level={n},waterlogged=false]'
    WALL = lambda: R.choices(['light_gray_concrete', 'andesite', 'stone', 'cracked_stone_bricks', 'light_gray_concrete_powder'], [14, 4, 3, 2, 2])[0]
    LOW = lambda: R.choices(['cyan_terracotta', 'gray_concrete', 'light_gray_terracotta'], [12, 2, 1])[0]
    FLOOR = lambda: R.choices(['smooth_stone', 'polished_andesite', 'andesite', 'cobblestone'], [12, 6, 2, 1])[0]
    DARK = lambda: R.choices(['deepslate_tiles', 'cracked_deepslate_tiles', 'gray_concrete', 'polished_deepslate'], [5, 2, 5, 3])[0]
    PIPE = lambda: R.choices(['waxed_oxidized_copper', 'waxed_weathered_copper', 'waxed_exposed_copper'], [7, 4, 1])[0]

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    E = X + 5
    # (The outermost of it is nothing a blow goes through: nobody is knocked out of there.)
    fill(-E, -4, -E, E, H + 3, E, 'reinforced_deepslate'), fill(1 - E, -3, 1 - E, E - 1, H + 2, E - 1, 'stone'), fill(-X, 0, -X, X, H, X, 'air'), fill(-X, -1, -X, X, -1, X, FLOOR)
    fill(-X, H + 1, -X, X, H + 1, X, DARK)
    # Three tiers of it on every side: a cell, a pier, a cell; the upper two with a gallery in front.
    for side in range(4):
        def put(u, y, d, m, turned=None):       # (u along the wall, d out of the hall into it)
            x, z = ((u, -X - d), (X + d, u), (-u, X + d), (-X - d, -u))[side]
            b.set(x, y, z, m)
        across = 'x' if side % 2 == 0 else 'z'
        for u in range(-X, X + 1):
            for y in range(0, H + 1):
                put(u, y, 1, LOW() if y < 2 else WALL())
        for tier, y0 in enumerate((0, 6, 12)):
            for i, u0 in enumerate(range(-16, 15, 5)):
                skew = R.choice((0, 0, 0, 1)) if tier else 0
                for u in range(u0, u0 + 4):
                    for y in range(y0, y0 + 4):
                        gone = tier and R.random() < 0.05
                        put(u, y, 1, 'air' if gone else bars(across))
                        for d in (2, 3):
                            put(u, y, d, 'air')
                        put(u, y, 4, DARK())
                    for d in (1, 2, 3):
                        put(u, y0 - 1, d, 'iron_block' if d == 1 else FLOOR())
                    put(u, y0 + 4 - skew, 1, 'iron_block')
                put(u0, y0, 3, slab('smooth_stone', 'top')), put(u0 + 1, y0, 3, slab('smooth_stone', 'top'))
                put(u0 + 3, y0, 3, 'cauldron' if R.random() < 0.5 else 'air')
                if (i + tier + side) % 3 == 0:
                    put(u0 + 2, y0 + 3, 2, light(9))
            if tier:
                for u in range(-X, X + 1):
                    for d in (0, -1):
                        put(u, y0 - 1, d, 'air' if R.random() < 0.03 else R.choice(['polished_andesite', 'andesite', slab('polished_andesite', 'top')]))
                    if abs(u) < X - 1 and R.random() > 0.07:
                        put(u, y0, -1, bars(across))
                for u in (-12, 0, 12):
                    put(u, y0 - 2, 0, light(10))
    # Eight of these hold it up, for as long as anybody lets them.
    for x, z in ((-10, -5), (-10, 4), (9, -5), (9, 4), (-5, -10), (4, -10), (-5, 9), (4, 9)):
        for y in range(0, H + 1):
            for dx in (0, 1):
                for dz in (0, 1):
                    b.set(x + dx, y, z + dz, 'polished_andesite' if y in (0, 5, 11, H) else LOW() if y < 2 else WALL())
    # Pipes: round under the ceiling, two across, and down two corners.
    def pipe(at, axis, lo, hi):
        for t in range(lo, hi + 1):
            for i, j in ((0, 0), (1, 0), (0, 1), (1, 1)):
                p = {'x': (t, at[0] + i, at[1] + j), 'y': (at[0] + i, t, at[1] + j), 'z': (at[0] + i, at[1] + j, t)}[axis]
                b.set(*p, log('polished_basalt', axis) if t % 7 == 0 else PIPE())
    pipe((15, -8), 'x', -X, X), pipe((15, 7), 'x', -X, X), pipe((-3, 13), 'z', -X, X), pipe((12, 13), 'z', -X, X)
    pipe((-X, -X), 'y', 0, H), pipe((X - 1, X - 1), 'y', 0, H)
    # Other buildings, out of the ceiling, upside down: a front with its windows, some of them lit.
    for x0, z0, w, d, h in ((-15, -15, 7, 6, 7), (8, -14, 6, 7, 5), (-14, 9, 6, 6, 5), (7, 8, 8, 6, 8), (-3, -3, 7, 6, 4)):
        brick = R.choice(['white_terracotta', 'light_gray_terracotta', 'mud_bricks'])
        for x in range(x0, x0 + w):
            for z in range(z0, z0 + d):
                for y in range(H - h + 1, H + 1):
                    edge = x in (x0, x0 + w - 1) or z in (z0, z0 + d - 1)
                    up = H - y
                    if y == H - h + 1:
                        b.set(x, y, z, slab('deepslate_tile', 'top') if edge else 'deepslate_tiles')
                    elif edge:
                        u = x if z in (z0, z0 + d - 1) else z
                        pane = up % 3 == 1 and (u - (x0 if z in (z0, z0 + d - 1) else z0)) % 2 == 1
                        b.set(x, y, z, R.choice(['yellow_stained_glass', 'gray_stained_glass', 'gray_stained_glass', 'black_stained_glass']) if pane else brick)
                    else:
                        b.set(x, y, z, light(9) if y == H - 1 else 'air')
        b.set(x0 + w // 2, H - h, z0 + d // 2, light(12))
    # Lamps on long chains, not all of them straight down any more; and something to see by.
    for x, z, n in ((-7, 0, 6), (7, 1, 7), (0, -8, 7), (1, 7, 6), (-13, -1, 9), (14, 0, 9), (0, 14, 9), (1, -14, 9)):
        for y in range(n + 1, H + 1):
            if b.get(x, y, z) == 'air':
                b.set(x, y, z, 'iron_chain[axis=y,waterlogged=false]')
        b.set(x, n, z, 'sea_lantern'), b.set(x, n - 1, z, light(14))
    for x in (-12, -4, 4, 12):
        for z in (-12, -4, 4, 12):
            if b.get(x, 3, z) == 'air':
                b.set(x, 3, z, light(9))
    for _ in range(90):
        x, z = R.randint(-17, 17), R.randint(-17, 17)
        b.set(x, -1, z, R.choice(['cracked_stone_bricks', 'cobblestone', 'cobbled_deepslate', 'gravel']))
    for _ in range(34):
        x, z = R.choice([-1, 1]) * R.randint(14, 17), R.randint(-16, 16)
        x, z = (x, z) if R.random() < 0.5 else (z, x)
        if b.get(x, 0, z) == 'air':
            b.set(x, 0, z, R.choice(['cobblestone', 'andesite', slab('smooth_stone'), slab('cobblestone'), 'cobweb']))
    # The way in, in the middle of the north side: four wide, four high.
    for x in range(-1, 3):
        for y in range(0, 4):
            for z in range(-X - 5, -X):
                b.set(x, y, z, 'air')
            if not real:
                b.set(x, y, -X - 1, 'iron_trapdoor[facing=north,half=bottom,open=true,powered=false,waterlogged=false]')
                for z in range(-X - 5, -X - 1):
                    b.set(x, y, z, 'reinforced_deepslate')
    for y in range(0, 5):
        for x in (-2, 3) if y < 4 else range(-2, 4):
            b.set(x, y, -X - 1, 'polished_deepslate')
    b.set(0, 3, -X + 1, light(11)), b.set(1, 3, -X + 1, light(11))
    if real:
        detention_outside(b, fill, E, H)
    lo = b.save('detention_centre' if real else 'detention_hall')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def detention_outside(b, fill, E, H):
    """The rest of the detention centre, as it looks from its gate: three storeys of grey concrete with slits for windows, behind a wall."""
    R = random.Random(99)
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    bars = lambda a: 'iron_bars[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    light = lambda n: f'light[level={n},waterlogged=false]'
    CON = lambda: R.choices(['light_gray_concrete', 'light_gray_concrete_powder', 'andesite', 'stone'], [16, 3, 2, 1])[0]
    LOW = lambda: R.choices(['gray_concrete', 'cyan_terracotta', 'gray_concrete_powder'], [8, 2, 2])[0]
    top, F = H + 3, -34
    for (x, y, z), m in list(b.b.items()):
        if y < -2:
            del b.b[(x, y, z)]
        elif m == 'reinforced_deepslate':
            b.b[(x, y, z)] = 'stone'
    for x in range(-E - 2, E + 3):
        for z in range(F, E + 3):
            for y in range(0, top + 7):
                if (x, y, z) not in b.b:
                    b.set(x, y, z, 'air')
    for side in range(4):
        def put(u, y, d, m):                    # (u along the wall, d out of it)
            x, z = ((u, -E - d), (E + d, u), (-u, E + d), (-E - d, -u))[side]
            b.set(x, y, z, m)
        across = 'x' if side % 2 == 0 else 'z'
        for u in range(-E, E + 1):
            pier = (u + 23) % 6 in (0, 1) or abs(u) > 21
            for y in range(0, top + 1):
                floor = y in (6, 12, 18)
                put(u, y, 0, LOW() if y < 2 or floor else CON())
                if side == 0 and -4 < u < 5 and y < 6:
                    continue                    # (the porch)
                if pier and y < top:
                    put(u, y, 1, LOW() if y < 2 else CON())
                elif floor:
                    put(u, y, 1, slab('smooth_stone', 'top'))
            put(u, top + 1, 0, 'smooth_stone' if u % 2 else slab('smooth_stone'))
            put(u, top, 1, slab('smooth_stone', 'top'))
            # A slit, high up in every cell, barred; here and there one with a light on behind it that nobody lit.
            if not pier and (u + 23) % 6 in (3, 4) and not (side == 0 and -6 < u < 7):
                for y0 in (3, 9, 15):
                    for y in (y0, y0 + 1):
                        put(u, y, 0, 'yellow_stained_glass' if R.random() < 0.05 else 'black_stained_glass'), put(u, y, 1, bars(across))
        put(-E + 2, 0, 2, light(4))
    # What is on the roof.
    fill(-E + 1, top + 1, -E + 1, E - 1, top + 1, E - 1, lambda: R.choice(['gray_concrete', 'gray_concrete', 'gray_concrete_powder']))
    for x, z, w, d, h in ((-16, -14, 7, 5, 3), (8, 6, 6, 8, 4), (-10, 10, 4, 4, 2), (12, -12, 3, 3, 2)):
        fill(x, top + 2, z, x + w - 1, top + 1 + h, z + d - 1, 'light_gray_concrete' if h > 2 else 'iron_block')
        fill(x, top + 2 + h, z, x + w - 1, top + 2 + h, z + d - 1, slab('smooth_stone'))
    for x in range(-8, 9):
        b.set(x, top + 2, 0, 'polished_basalt[axis=x]')
    # The porch: a slab on two posts, a lamp under it, a board beside the door nobody can read any more.
    fill(-5, 5, -E - 6, 6, 5, -E - 1, 'light_gray_concrete'), fill(-5, 6, -E - 6, 6, 6, -E - 1, slab('smooth_stone'))
    for x in (-5, 6):
        fill(x, 0, -E - 6, x, 4, -E - 6, 'gray_concrete')
    fill(-3, 0, -E - 1, -2, 4, -E - 1, LOW), fill(3, 0, -E - 1, 4, 4, -E - 1, LOW), fill(-1, 4, -E - 1, 2, 4, -E - 1, 'polished_deepslate')
    b.set(0, 5, -E - 3, 'sea_lantern'), b.set(1, 4, -E - 3, light(12))
    for y in (1, 2, 3):
        b.set(5, y, -E - 1, 'white_concrete'), b.set(-4, y, -E - 1, 'light_gray_concrete')
    # The doors themselves, torn off and lying in the yard: whatever it was went out this way, or in.
    for x, z in ((4, -29), (5, -29), (4, -28), (5, -28), (-4, -30), (-5, -30), (-4, -31), (-5, -31)):
        b.set(x, 0, z, 'iron_trapdoor[facing=north,half=bottom,open=false,powered=false,waterlogged=false]')
    # The passage in.
    for z in range(-E - 1, -E + 5):
        for x in (-1, 0, 1, 2):
            b.set(x, -1, z, R.choice(['smooth_stone', 'polished_andesite', 'andesite'])), b.set(x, 4, z, 'polished_deepslate')
        for y in range(0, 4):
            for x in (-1, 0, 1, 2):
                b.set(x, y, z, 'air')
            for x in (-2, 3):
                if z < -19:
                    b.set(x, y, z, LOW() if y < 2 else CON())
    b.set(0, 3, -21, light(7))
    # The yard, the wall round it with wire along the top, its gate standing open.
    for x in range(-E - 2, E + 3):
        for z in range(F, E + 3):
            if b.get(x, -1, z) or abs(x) <= E and abs(z) <= E:
                continue
            walk = -3 <= x <= 4 and z < -E
            b.set(x, -1, z, R.choice(['stone', 'andesite', 'smooth_stone']) if walk else R.choices(['gray_concrete_powder', 'gravel', 'coarse_dirt', 'grass_block[snowy=false]'], [6, 3, 2, 2])[0])
            b.set(x, -2, z, 'dirt')
            if b.get(x, 0, z) == 'air' and not walk and R.random() < 0.06:
                b.set(x, 0, z, R.choice(['dead_bush', 'short_grass', slab('cobblestone')]) if b.get(x, -1, z) in ('coarse_dirt', 'grass_block[snowy=false]') else slab('cobblestone'))
    for x in range(-E - 2, E + 3):
        gate = -3 <= x <= 4
        if not gate:
            fill(x, 0, F, x, 3, F, lambda: CON()), b.set(x, 4, F, bars('x')), b.set(x, 0, F, 'gray_concrete')
    for x in (-4, 5):
        fill(x, 0, F, x, 5, F, 'gray_concrete'), b.set(x, 6, F, 'lantern[hanging=false,waterlogged=false]')
    for z in range(F + 1, F + 5):
        for y in range(0, 4):
            b.set(-4, y, z, bars('z')), b.set(5, y, z, bars('z'))
    for z in range(F, -E - 1):
        for x in (-E - 2, E + 2):
            fill(x, 0, z, x, 3, z, lambda: CON()), b.set(x, 4, z, bars('z'))
    for x, z in ((-16, -29), (15, -30)):        # Two posts with lamps, one of them still on.
        fill(x, 0, z, x, 6, z, 'polished_basalt[axis=y]'), b.set(x, 7, z, 'sea_lantern' if x < 0 else 'black_concrete'), b.set(x, 6, z + 1, light(12 if x < 0 else 0))


def last_course():
    """A chrome and neon diner and barbershop at the end of a long pier, one table on its terrace still set: the shore and the pier
    on -z, the diner round the heart, the terrace and the open sea on +z. (sanctum/LastCourse.java is staged on it.)"""
    b, R = Build(), random.Random(1177)
    X, Z0, Z1 = 27, -25, 31
    log = lambda m, a='y': f'{m}[axis={a}]'
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    stair = lambda m, f, h='bottom', s='straight': f'{m}_stairs[facing={f},half={h},shape={s},waterlogged=false]'
    pane = lambda a, m='glass': f'{m}_pane[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    bars = lambda *on: 'iron_bars[' + ','.join(f'{d}={"true" if d in on else "false"}' for d in ('east', 'north', 'south')) + f',waterlogged=false,west={"true" if "west" in on else "false"}]'
    light = lambda n: f'light[level={n},waterlogged=false]'
    BLACK, WHITE, CHROME, PILE = 'black_concrete', 'white_concrete', 'iron_block', log('stripped_dark_oak_log')
    COPPER = lambda: R.choices(['waxed_cut_copper', 'waxed_exposed_cut_copper', 'waxed_weathered_cut_copper'], [7, 3, 1])[0]
    PLANK = lambda: R.choices(['spruce_planks', log('stripped_spruce_log', 'x'), 'dark_oak_planks', log('stripped_oak_log', 'x')], [8, 5, 2, 2])[0]
    ROCK = lambda: R.choice(['stone', 'andesite', 'tuff', 'cobblestone', 'gravel'])

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -9, Z0, X, -8, Z1, ROCK), fill(-X, -7, Z0, X, 14, Z1, 'air')
    # The sea in its rim of rock, and the shore one comes from.
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            edge = min(X - abs(x), Z1 - z, z - Z0)
            top = -1 if edge == 0 or z <= -21 else -3 if edge == 1 or z == -20 else -5 if edge == 2 or z == -19 else -8
            if top == -8 and z <= -16 and R.random() < 0.5:
                top = R.choice([-6, -5, -7])
            for y in range(-7, -5):
                b.set(x, y, z, 'water[level=0]')
            for y in range(-7, top + 1):
                b.set(x, y, z, ROCK())
            if top == -1:
                b.set(x, -1, z, R.choices(['coarse_dirt', 'gravel', 'stone', 'grass_block[snowy=false]'], [2, 3, 2, 3])[0])
                if edge and abs(x) > 4 and R.random() < 0.2:
                    b.set(x, 0, z, R.choice(['short_grass', 'fern', slab('andesite'), slab('cobblestone')]))
    # The pier: planks of every age on two long beams, a pile under them every fourth step, a chain along each side.
    for z in range(Z0, -8):
        for x in range(-2, 3):
            b.set(x, -1, z, PLANK())
            b.set(x, 0, z, 'air')
        for x in (-2, 2):
            if z > -21:
                b.set(x, -2, z, log('dark_oak_log', 'z'))
            if z % 4 == 1:
                fill(x, -7, z, x, -1, z, PILE)
                b.set(x, 0, z, PILE)
            elif z > -23:
                b.set(x, 0, z, 'iron_chain[axis=z,waterlogged=false]')
    # What it says as one comes along it. Every board stands on a pile of its own.
    fill(-3, -7, -20, -3, 5, -20, PILE), fill(3, -7, -20, 3, 5, -20, PILE), fill(-4, 4, -20, 4, 5, -20, BLACK), fill(-4, 6, -20, 4, 6, -20, lambda: COPPER() + "_slab[type=bottom,waterlogged=false]")
    b.set(0, 3, -21, light(9))
    for side, z in ((1, -16), (-1, -13), (1, -10)):
        post = side * 4
        fill(post, -7, z, post, 1, z, PILE)
        for x in range(4, 7):
            for y in range(2, 5):
                b.set(side * x, y, z, BLACK)
            b.set(side * x, 5, z, COPPER() + "_slab[type=bottom,waterlogged=false]")
        b.set(side * 5, 3, z - 1, light(10))

    # ---- what it all stands on
    for x in range(-8, 9):
        for z in range(-8, 8):
            b.set(x, -1, z, COPPER() if abs(x) == 8 or z == -8 else BLACK if (x + z) % 2 else WHITE)
            if x in (-8, -3, 3, 8) or z in (-8, 0, 7):
                b.set(x, -2, z, log('dark_oak_log', 'z' if x in (-8, -3, 3, 8) else 'x'))
    for x in range(-5, 6):
        for z in range(8, 16):
            b.set(x, -1, z, PLANK())
            if x in (-5, 0, 5):
                b.set(x, -2, z, log('dark_oak_log', 'z'))
    for x, z in [(x, z) for x in (-8, -3, 3, 8) for z in (-8, 0, 7)] + [(x, z) for x in (-5, 0, 5) for z in (11, 15)]:
        fill(x, -7, z, x, -2, z, PILE)
    # The rail round the terrace, open where one could step off the end of it.
    for z in range(8, 16):
        for x in (-5, 5):
            b.set(x, 0, z, bars('north', 'south'))
    for x in (-4, -3, 3, 4):
        b.set(x, 0, 15, bars('east', 'west'))
    for x in (-5, 5):
        b.set(x, 0, 15, CHROME)

    # ---- the diner: black below, a band of glass all round, white over it, chrome between, its corners rounded in cyan glass
    W, H = 7, 4
    for x in range(-W, W + 1):
        for z in range(-W, W + 1):
            side, end = abs(x) == W, abs(z) == W
            if not (side or end):
                continue
            if side and end:
                fill(x, 0, z, x, H - 1, z, 'cyan_stained_glass')
                continue
            along = z if side else x
            rib = along % 4 == 2 if side else abs(along) in (2, 6)
            for y in range(H):
                m = WHITE if y == 3 else BLACK if y == 0 else pane('z' if side else 'x')
                b.set(x, y, z, CHROME if rib else m)
    # (All glass toward the sea.)
    for x in range(-5, 6):
        if abs(x) != 2:
            b.set(x, 0, W, pane('x'))
    for z, f in ((-W, 'south'), (W, 'south')):
        for i, h in enumerate(('lower', 'upper')):
            b.set(0, i, z, f'waxed_copper_door[facing={f},half={h},hinge=left,open=false,powered=false]')
        b.set(0, 2, z, pane('x'))
    # Ribs, standing out from the walls.
    for z in (-6, -2, 2, 6):
        for x in (-8, 8):
            fill(x, 0, z, x, 3, z, bars('east' if x < 0 else 'west'))
    # The roof: an eave, a step back, another; and the boards at each end of it.
    fill(-8, 4, -8, 8, 4, 8, WHITE)
    for x in range(-8, 9):
        for z in range(-8, 9):
            if abs(x) == 8 or abs(z) == 8:
                b.set(x, 4, z, 'air' if abs(x) == 8 and abs(z) == 8 else slab('smooth_quartz', 'top'))
    for x in range(-6, 7):
        for z in range(-6, 7):
            e = abs(x) == 6 or abs(z) == 6
            b.set(x, 5, z, COPPER() if e else BLACK)
    for z in (-8, 8):
        fill(-6, 4, z, 6, 5, z, BLACK), fill(-6, 6, z, 6, 6, z, slab('smooth_quartz'))
        for x in (-6, 6):
            fill(x, 5, z - (1 if z > 0 else -1), x, 5, z, BLACK)
    # Over it all, a comb as long as the house, standing on its teeth.
    fill(-6, 10, 0, 6, 11, 0, BLACK)
    for x in (-6, -4, -2, 0, 2, 4, 6):
        fill(x, 7, 0, x, 9, 0, BLACK)
    for x in (-5, 5):
        fill(x, 6, 0, x, 9, 0, bars()), fill(x, 6, 1, x, 6, 1, CHROME), fill(x, 6, -1, x, 6, -1, CHROME)
    for x in (-3, 3):
        b.set(x, 8, -1, light(9)), b.set(x, 8, 1, light(9))

    # ---- inside: the counter and its stools on one hand, the barber's side on the other
    fill(-6, 0, -6, 6, 3, 6, 'air')
    for z in range(-4, 4):
        b.set(3, 0, z, CHROME if z in (-4, 3) else WHITE if z % 2 else BLACK)
        b.set(6, 0, z, CHROME if z % 3 else 'barrel[facing=west,open=false]')
        b.set(7, 1, z, WHITE), b.set(7, 2, z, 'light_blue_stained_glass')
        if z % 2 == 0:
            b.set(6, 2, z, slab('smooth_quartz'))
    for z in (-3, -1, 1, 3):
        b.set(1, 0, z, slab('red_nether_brick'))
    for z, m in ((-4, 'brewing_stand[has_bottle_0=true,has_bottle_1=true,has_bottle_2=false]'), (-2, 'cauldron'), (0, 'cake[bites=3]'), (2, 'white_candle[candles=3,lit=false,waterlogged=false]')):
        b.set(6, 1, z, m)
    b.set(3, 1, -3, 'flower_pot'), b.set(3, 1, 2, 'cyan_candle[candles=2,lit=false,waterlogged=false]')
    for z in range(-3, 3):
        b.set(-6, 0, z, slab('smooth_quartz', 'top')), b.set(-7, 1, z, WHITE), b.set(-7, 2, z, 'light_gray_stained_glass')
    for z, m in ((-3, 'pink_candle[candles=2,lit=false,waterlogged=false]'), (-1, 'potted_fern'), (1, 'cyan_candle[candles=4,lit=false,waterlogged=false]')):
        b.set(-6, 1, z, m)
    b.set(-4, 0, 0, stair('red_nether_brick', 'east')), b.set(-4, 0, -4, 'jukebox[has_record=true]')
    for z in (4, 6):
        for x in (-6, -5):
            b.set(x, 0, z, stair('red_nether_brick', 'north' if z == 4 else 'south'))
            b.set(x, 0, 5, slab('smooth_quartz', 'top'))
    for x in (-3, 3):
        for z in (-5, -1, 3):
            b.set(x, 3, z, light(13))
    # The one table, out at the end of everything, and the sign beside it.
    b.set(2, 0, 13, 'dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]'), b.set(2, 1, 13, 'white_carpet')
    fill(-4, 0, 14, -4, 1, 14, PILE), fill(-5, 2, 14, -3, 3, 14, BLACK), fill(-5, 4, 14, -3, 4, 14, slab('waxed_cut_copper'))
    b.set(-4, 2, 13, light(11)), b.set(1, 2, 12, light(9))
    lo = b.save('last_course')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def the_fever():
    """A container yard on the harbour at dusk: stacks of boxes round an open floor, a gantry crane out over the water, and the
    quay's edge, with a sunk slipway below it and deep water beside that. (sanctum/TheFever.java is staged on it.)"""
    b, R = Build(), random.Random(777)
    X, Z0, Z1, SEA = 24, -26, 46, -3
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    light = lambda n: f'light[level={n},waterlogged=false]'
    bars = lambda *on: 'iron_bars[' + ','.join(f'{d}={"true" if d in on else "false"}' for d in ('east', 'north', 'south')) + f',waterlogged=false,west={"true" if "west" in on else "false"}]'
    ROCK = lambda: R.choice(['stone', 'andesite', 'tuff', 'cobblestone', 'gravel'])
    FLOOR = lambda: R.choices(['stone', 'andesite', 'polished_andesite', 'tuff', 'cyan_terracotta', 'gravel'], [9, 6, 3, 1.5, 0.5, 0.4])[0]

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(y0, y1 + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -12, Z0, X, -11, Z1, ROCK), fill(-X, 0, Z0, X, 25, Z1, 'air')
    fill(-X, -10, Z0, X, -2, 20, 'stone')
    for x in range(-X, X + 1):
        for z in range(Z0, 21):
            b.set(x, -1, z, FLOOR())
    # The water: deep, but for the old slipway along the foot of the quay; a breakwater round it.
    for x in range(-X, X + 1):
        for z in range(21, Z1 + 1):
            edge = min(X - abs(x), Z1 - z)
            slip = -14 <= x <= 5 and z <= 31
            top = -1 if edge == 0 else -2 if edge == 1 else -4 if edge == 2 or slip else -6 if edge == 3 else -10
            for y in range(-10, 0):
                b.set(x, y, z, (R.choice(['stone_bricks', 'mossy_stone_bricks', 'cracked_stone_bricks', 'andesite']) if slip and y == -4 else ROCK()) if y <= top else 'water[level=0]' if y <= SEA else 'air')
            if edge == 0 and R.random() < 0.3:
                b.set(x, 0, z, R.choice(['cobblestone', slab('andesite'), slab('cobblestone')]))
    # The quay's face and edge: warning stripes, bollards, tyres, a ladder to get out by.
    for x in range(-X, X + 1):
        b.set(x, -1, 20, 'yellow_concrete' if (x // 2) % 2 else 'black_concrete')
        for y in range(-10, -1):
            b.set(x, y, 20, 'smooth_stone' if y == -2 else R.choice(['stone_bricks', 'stone_bricks', 'mossy_stone_bricks', 'cracked_stone_bricks']))
        if x % 6 == 5 and abs(x) > 3:
            b.set(x, 0, 19, 'polished_blackstone_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]')
    for y in range(-3, 0):
        b.set(3, y, 21, f'ladder[facing=south,waterlogged={"true" if y <= SEA else "false"}]')
    # Lines on the floor: the lane for the trucks, the crane's two rails.
    for z in range(Z0, 19):
        for x in (-6, 1):
            if z % 4 and b.get(x, -1, z) != 'gravel':
                b.set(x, -1, z, 'white_concrete' if z % 4 != 2 else 'light_gray_concrete')

    def box(x0, z0, y, col, along='z', length=7, doors=1, open_=False):
        """A container, three wide and three high, ribbed, posts at its corners, doors at one end (``doors``: 1 or -1, which)."""
        for i in range(length):
            for j in range(3):
                for k in range(3):
                    wall, end = j in (0, 2), i in (0, length - 1)
                    x, z = (x0 + j, z0 + i) if along == 'z' else (x0 + i, z0 + j)
                    if wall and end:
                        m = f'{col}_concrete'
                    elif end:
                        front = (i == length - 1) == (doors > 0)
                        m = f'{col}_concrete' if not front else f'{col}_wool' if k == 1 else f'{col}_concrete'
                    elif k == 2:
                        m = f'{col}_concrete' if i % 2 else f'{col}_wool'
                    elif wall:
                        m = f'{col}_concrete' if i % 2 else f'{col}_wool'
                    else:
                        m = 'air'
                    if open_ and end and not wall and (i == length - 1) == (doors > 0) and k < 2:
                        m = 'air'
                    b.set(x, y + k, z, m)
        # The locking bars on its doors.
        i = length if doors > 0 else -1
        for k in range(3):
            x, z = (x0 + 1, z0 + i) if along == 'z' else (x0 + i, z0 + 1)
            if not open_ and b.get(x, y + k, z) == 'air':
                b.set(x, y + k, z, bars('north' if doors > 0 else 'south') if along == 'z' else bars('west' if doors > 0 else 'east'))

    # The three he goes through, side by side, and what stands on them.
    box(8, 3, 0, 'red'), box(12, 3, 0, 'blue', doors=-1), box(16, 3, 0, 'orange')
    box(8, 3, 3, 'light_gray', doors=-1), box(12, 3, 3, 'green'), box(16, 3, 3, 'cyan'), box(12, 3, 6, 'red')
    # The right side: one lying along x with its doors to the lane, and more behind.
    box(8, -6, 0, 'red', 'x', doors=-1), box(8, -6, 3, 'orange', 'x', doors=-1), box(16, -6, 0, 'cyan', 'x'), box(16, -6, 3, 'white', 'x')
    box(8, -10, 0, 'blue', 'x', doors=-1), box(16, -10, 0, 'green', 'x'), box(8, -10, 3, 'light_gray', 'x', doors=-1), box(8, -10, 6, 'red', 'x'), box(16, -10, 3, 'red', 'x')
    box(8, -14, 0, 'green', 'x', doors=-1), box(16, -14, 0, 'orange', 'x'), box(8, -14, 3, 'cyan', 'x')
    # The island between the lane and the open floor.
    box(2, -14, 0, 'cyan', length=8), box(2, -14, 3, 'orange', length=8, doors=-1)
    # The left side: a wall of them.
    for z, cols in ((-16, 'green red'), (-8, 'blue light_gray orange'), (0, 'light_gray blue'), (8, 'red green')):
        for i, col in enumerate(cols.split()):
            box(-11, z, 3 * i, col, doors=1 if i % 2 else -1)
    for z, cols in ((-15, 'orange cyan blue'), (-7, 'red green cyan red'), (1, 'orange white green'), (9, 'cyan blue')):
        for i, col in enumerate(cols.split()):
            box(-15, z, 3 * i, col, doors=1 if i % 2 else -1)
    for z, cols in ((-14, 'red blue orange green'), (-6, 'cyan orange blue'), (2, 'green red light_gray'), (10, 'blue orange')):
        for i, col in enumerate(cols.split()):
            box(-19, z, 3 * i, col)
    # Across the back, a way in left between them.
    for x, cols in ((-22, 'orange cyan'), (-14, 'blue red green'), (4, 'light_gray orange cyan'), (12, 'red green')):
        for i, col in enumerate(cols.split()):
            box(x, -23, 3 * i, col, 'x', doors=-1 if x > 0 else 1)
    # A fence outside all of it, on the land side.
    for x in range(-X, X + 1):
        if abs(x) > 2:
            for y in (0, 1, 2):
                b.set(x, y, Z0, bars('east', 'west'))
    for side in (-1, 1):
        for z in range(Z0, 20):
            for y in (0, 1, 2):
                if b.get(side * X, y, z) == 'air':
                    b.set(side * X, y, z, bars('north', 'south'))
        fill(side * 3, 0, Z0, side * 3, 4, Z0, 'gray_concrete')
    fill(-3, 5, Z0, 3, 5, Z0, 'yellow_concrete')

    # The crane: four legs astride the quay, two girders out over the water, its cab, and one box still hanging.
    RED, STEEL = 'red_concrete', 'light_gray_concrete'
    for x in (-7, 6):
        for z in (12, 18):
            fill(x, 0, z, x, 15, z, RED), fill(x, 0, z - 1, x, 0, z + 1, 'polished_deepslate')
        fill(x, 9, 13, x, 9, 17, RED), fill(x, 15, 11, x, 15, 19, RED)
        for i in range(5):
            b.set(x, 10 + i, 13 + i, STEEL)
    for z in (12, 18):
        fill(-6, 15, z, 5, 15, z, RED)
    for x in (-3, 2):
        fill(x, 16, -2, x, 16, 40, lambda: RED)
        for z in range(-2, 41, 3):
            b.set(x, 17, z, bars())
            b.set(x, 16, z, 'white_concrete')
    for z in (-2, 5, 12, 18, 25, 32, 40):
        fill(-3, 16, z, 2, 16, z, RED)
    fill(-6, 11, 11, -4, 14, 13, STEEL), fill(-6, 12, 10, -4, 13, 10, 'light_blue_stained_glass'), fill(-5, 12, 11, -5, 13, 12, 'air')
    fill(-1, 16, 36, 0, 16, 38, STEEL)
    for x, z in ((-1, 36), (0, 38)):
        fill(x, 12, z, x, 15, z, 'iron_chain[axis=y,waterlogged=false]')
    box(-2, 34, 9, 'orange')

    # Odds and ends: drums, pallets, crates by the quay (where he is thrown the second time), cones, a forklift's worth of boxes.
    for x, z in ((-2, 16), (-1, 16), (0, 16), (1, 16), (-1, 17), (0, 17), (2, 17)):
        b.set(x, 0, z, R.choice(['barrel[facing=up,open=false]', 'spruce_planks', 'stripped_oak_log[axis=x]']))
    for x, z in ((-1, 16), (0, 17), (0, 16)):
        b.set(x, 1, z, R.choice(['barrel[facing=up,open=false]', 'spruce_planks']))
    for x, z in ((-7, 9), (5, 11), (7, 10), (-7, -2), (5, 2), (21, 8), (22, 2), (21, -1), (7, -17), (-5, -18), (-6, -18), (21, 14)):
        if b.get(x, 0, z) == 'air':
            b.set(x, 0, z, R.choice(['barrel[facing=up,open=false]', 'cauldron', slab('spruce')]))
    for x, z in ((14, 14), (15, 14), (14, 15), (18, 16), (10, 15)):
        fill(x, 0, z, x, R.randint(0, 1), z, 'spruce_planks')
    # Floodlights on masts, and enough light over the floor and the water to see faces by.
    for x, z in ((-6, -17), (22, 11), (6, -20), (22, -18), (-22, 18), (18, 18)):
        if b.get(x, 0, z) == 'air':
            fill(x, 0, z, x, 9, z, 'gray_concrete'), fill(x - 1, 10, z, x + 1, 10, z, 'sea_lantern'), fill(x - 1, 11, z, x + 1, 11, z, slab('polished_deepslate'))
    for x, y, z, n in ((-2, 6, -20, 9), (-2, 6, -12, 10), (-3, 5, -4, 11), (-3, 5, 4, 12), (-2, 5, 11, 11), (3, 5, 6, 11), (6, 5, -9, 11), (6, 5, -2, 11), (11, 2, 1, 7), (21, 4, 6, 10), (21, 4, -12, 9),
                       (0, 2, 23, 9), (-6, 1, 26, 10), (0, 1, 28, 10), (6, 1, 25, 10), (12, 1, 28, 9), (0, 2, 35, 8), (-14, 2, 30, 8), (2, 8, 16, 9)):
        if b.get(x, y, z) == 'air':
            b.set(x, y, z, light(n))
    for x, y, z in ((8, -6, 25), (10, -8, 27), (6, -4, 24)):
        b.set(x, y, z, 'light[level=8,waterlogged=true]')
    lo = b.save('the_fever')
    print('heart', [-lo[0], -lo[1], -lo[2]])


def sweetest_satisfaction():
    """A wide avenue in the middle of a city nobody lives in any more (Sendai, whose streets are lined with trees): four lanes down +z,
    office blocks and shops shoulder to shoulder on both sides, every one of them hit already, and one across the far end.
    (sanctum/SweetestSatisfaction.java is staged down the middle of it; what the beam does to it is done on the screen.)"""
    b, R = Build(), random.Random(1959)
    X, Z0, Z1, H = 22, -36, 52, 27
    slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
    log = lambda m, a='y': f'{m}[axis={a}]'
    pane = lambda a, m='gray_stained_glass': f'{m}_pane[east=%s,north=%s,south=%s,waterlogged=false,west=%s]' % (('true', 'false', 'false', 'true') if a == 'x' else ('false', 'true', 'true', 'false'))
    ROAD = lambda: R.choices(['gray_concrete', 'gray_concrete_powder', 'cobbled_deepslate', 'gravel'], [30, 7, 1, 1])[0]
    WALK = lambda: R.choices(['smooth_stone', 'polished_andesite', 'andesite', 'stone_bricks'], [9, 6, 2, 1])[0]
    RUBBLE = lambda: R.choice(['cobblestone', 'andesite', 'light_gray_concrete', 'stone', 'gray_concrete', slab('smooth_stone'), slab('cobblestone'), slab('andesite'), slab('stone_brick'), 'gravel'])

    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    b.set(x, y, z, m() if callable(m) else m)

    fill(-X, -4, Z0, X, -2, Z1, 'stone'), fill(-X, 0, Z0, X, H, Z1, 'air')
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            a = abs(x)
            m = ROAD() if a <= 6 else 'polished_andesite' if a == 7 else WALK()
            if a == 0 and z % 6 < 3 and z not in range(-17, -10):
                m = 'white_concrete' if R.random() < 0.85 else 'light_gray_concrete'
            if a == 3 and z % 8 < 3:
                m = 'white_concrete' if R.random() < 0.6 else 'light_gray_concrete'
            # A crossing at each end of the first block.
            if a <= 6 and (-27 <= z <= -24 or 22 <= z <= 25) and x % 2 == 0:
                m = 'white_concrete' if R.random() < 0.85 else ROAD()
            b.set(x, -1, z, m)

    # ---- the buildings: (side, z0, z1, floors, wall, band, kind); four blocks to a floor
    def block(side, z0, z1, floors, wall, band, kind, gone):
        """A street front with its rooms behind it. ``gone(z, y)``: how much of it is missing there (over 1: all of it)."""
        xf, xb = side * 10, side * X
        x0, x1 = sorted((xf, xb))
        top = floors * 4
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                for y in range(0, top + 1):
                    hole = gone(z, y) + 0.05 * (abs(x) - 10) * (-1 if y < 6 else 0.4) + R.uniform(-0.22, 0.22)
                    if hole > 1:
                        continue
                    front, end, k = x == xf, z in (z0, z1), y % 4
                    m = None
                    if k == 0 and y > 0:
                        m = band() if front or end else 'smooth_stone'
                    elif front:
                        bay = (z - z0) % 4
                        if y < 4:
                            m = wall() if bay == 0 or end else (pane('z') if y < 3 else 'black_concrete') if R.random() < 0.55 else None
                        elif kind == 'glass':
                            m = 'gray_concrete' if bay == 0 else 'light_blue_stained_glass' if R.random() < 0.62 else 'cyan_stained_glass' if R.random() < 0.3 else None
                        elif kind == 'flats':
                            m = wall() if bay in (0, 1) else pane('z') if R.random() < 0.5 else None
                        else:
                            m = wall() if bay == 0 or k == 1 else pane('z') if R.random() < 0.5 else None
                    elif end or x == xb:
                        m = wall()
                    elif abs(x) == 16 and (z - z0) % 5 == 2:
                        m = 'light_gray_concrete'
                    if m:
                        b.set(x, y, z, m)
        # Balconies on the flats; a parapet, tanks and vents on whatever roof is left.
        if kind == 'flats':
            for y in range(4, top, 4):
                for z in range(z0 + 1, z1):
                    if gone(z, y) < 0.8:
                        b.set(side * 9, y, z, slab('smooth_stone')), b.set(side * 9, y + 1, z, pane('z', 'light_gray_stained_glass') if R.random() < 0.8 else 'air')
        for z in range(z0, z1 + 1):
            for x in range(x0, x1 + 1):
                if b.get(x, top, z) not in ('air', None):
                    if x in (x0, x1) or z in (z0, z1):
                        b.set(x, top + 1, z, slab('smooth_stone'))
                    elif R.random() < 0.05 and top + 2 < H:
                        b.set(x, top + 1, z, R.choice(['iron_block', 'light_gray_concrete', 'cauldron']))

    CON = lambda: R.choices(['light_gray_concrete', 'stone', 'andesite'], [14, 2, 1])[0]
    TILE = lambda: R.choices(['white_terracotta', 'light_gray_terracotta', 'white_concrete'], [10, 2, 2])[0]
    BRICK = lambda: R.choices(['bricks', 'brown_terracotta', 'granite'], [12, 2, 1])[0]
    DARK = lambda: R.choices(['gray_concrete', 'polished_deepslate', 'deepslate_tiles'], [10, 2, 2])[0]
    WHITE = lambda: R.choices(['smooth_quartz', 'white_concrete', 'diorite'], [8, 5, 1])[0]
    bite = lambda cz, cy, r: (lambda z, y: 1.75 - math.hypot(z - cz, (y - cy) * 0.9) / r)
    slope = lambda a, m, h: (lambda z, y: 0.5 + (y - h - a * (z - m)) / 5)
    both = lambda *f: (lambda z, y: max(g(z, y) for g in f))
    block(-1, -36, -25, 5, TILE, lambda: 'light_gray_concrete', 'flats', slope(0.8, -28, 16))
    block(-1, -24, -9, 6, DARK, lambda: 'gray_concrete', 'glass', bite(-12, 20, 7))
    block(-1, -8, 3, 4, BRICK, lambda: 'stone_bricks', 'office', slope(-0.9, -2, 14))
    block(-1, 4, 19, 6, CON, lambda: 'white_concrete', 'office', both(bite(18, 25, 6), bite(7, 6, 3)))
    block(-1, 20, 33, 5, WHITE, lambda: 'light_gray_concrete', 'flats', slope(0.5, 26, 19))
    block(-1, 34, 44, 6, DARK, lambda: 'gray_concrete', 'glass', bite(40, 26, 5))
    block(1, -36, -22, 6, CON, lambda: 'white_concrete', 'office', bite(-24, 24, 7))
    block(1, -21, -10, 4, WHITE, lambda: 'smooth_quartz', 'flats', slope(1.0, -14, 13))
    block(1, -9, 6, 5, TILE, lambda: 'light_gray_concrete', 'office', both(bite(-7, 18, 6), bite(3, 7, 3)))
    block(1, 7, 18, 6, DARK, lambda: 'gray_concrete', 'glass', slope(-0.8, 14, 23))
    block(1, 19, 32, 4, BRICK, lambda: 'stone_bricks', 'office', bite(31, 15, 5))
    block(1, 33, 44, 6, CON, lambda: 'white_concrete', 'flats', slope(0.9, 38, 22))
    # Across the end of it, a department store, a hole already through its middle.
    for x in range(-X, X + 1):
        for z in range(46, Z1 + 1):
            for y in range(0, 23):
                hole = 1.5 - math.hypot(x - 3, (y - 21)) / 7 + R.uniform(-0.2, 0.2)
                if hole > 1:
                    continue
                k, front = y % 5, z == 46
                m = 'white_concrete' if front and (k == 0 or x % 6 == 0) else ('light_blue_stained_glass' if R.random() < 0.7 else None) if front else 'smooth_stone' if k == 0 else 'light_gray_concrete' if z == Z1 or abs(x) == X else None
                if m:
                    b.set(x, y, z, m)
    fill(-6, 11, 45, 6, 13, 45, 'red_concrete'), fill(-5, 12, 45, 5, 12, 45, lambda: R.choice(['white_concrete', 'white_concrete', 'red_concrete']))

    # ---- signs: hung out from the fronts, one over the other, the way they are; some hanging by a corner
    for side, z, y0, y1, m, l in ((-1, -20, 4, 9, 'red_concrete', 'white_concrete'), (-1, -5, 4, 8, 'yellow_concrete', 'black_concrete'), (-1, 9, 5, 11, 'blue_concrete', 'white_concrete'), (-1, 24, 4, 9, 'white_concrete', 'red_concrete'),
                                  (1, -30, 5, 11, 'green_concrete', 'white_concrete'), (1, -17, 4, 8, 'white_concrete', 'blue_concrete'), (1, 2, 4, 10, 'orange_concrete', 'black_concrete'), (1, 13, 6, 12, 'magenta_concrete', 'white_concrete'), (1, 27, 4, 8, 'red_concrete', 'yellow_concrete')):
        for y in range(y0, y1 + 1):
            for x in (8, 9):
                b.set(side * x, y, z, l if y0 < y < y1 and (x + y) % 2 else m)
    # Awnings over the shops.
    for side, z0, z1, m in ((-1, -7, -1, 'red_wool'), (-1, 10, 15, 'green_wool'), (1, -19, -13, 'blue_wool'), (1, 21, 27, 'orange_wool')):
        for z in range(z0, z1 + 1):
            if R.random() < 0.8:
                b.set(side * 9, 3, z, m if z % 2 else 'white_wool')

    # ---- the street's own things: trees, lights, wires, machines, cars
    LEAF = 'azalea_leaves[distance=1,persistent=true,waterlogged=false]'
    for i, (x, z) in enumerate(((-8, -31), (8, -28), (-8, -15), (8, -6), (-8, 6), (8, 9), (-8, 21), (8, 29), (-8, 38), (8, 40))):
        if i in (3, 6):                                       # snapped off
            fill(x, 0, z, x, 1, z, log('oak_log')), fill(x + (1 if x < 0 else -1) * 1, 0, z + 1, x + (1 if x < 0 else -1) * 1, 0, z + 4, log('oak_log', 'z'))
            continue
        fill(x, 0, z, x, 6, z, log('oak_log'))
        for y in range(5, 10):
            r = (1.6, 2.6, 2.7, 2.2, 1.2)[y - 5]
            for p in range(-3, 4):
                for q in range(-3, 4):
                    if math.hypot(p, q) < r and R.random() < 0.62 and b.get(x + p, y, z + q) == 'air' and abs(x + p) <= 9:
                        b.set(x + p, y, z + q, LEAF)
    for x, z in ((-7, -22), (7, -13), (-7, -1), (7, 17), (-7, 30)):
        fill(x, 0, z, x, 7, z, 'iron_bars[east=false,north=false,south=false,waterlogged=false,west=false]')
        s = 1 if x < 0 else -1
        b.set(x, 8, z, 'gray_concrete'), b.set(x + s, 8, z, slab('polished_deepslate')), b.set(x + 2 * s, 8, z, slab('smooth_quartz'))
    # Traffic lights over the first crossing: one still up, one down in the road.
    fill(7, 0, -22, 7, 6, -22, 'gray_concrete'), fill(3, 6, -22, 6, 6, -22, 'gray_concrete')
    for x, m in ((3, 'red_concrete'), (4, 'yellow_concrete'), (5, 'green_concrete')):
        b.set(x, 6, -22, m)
    for x, z, m in ((-9, -10, 'red_concrete'), (-9, -11, 'white_concrete'), (9, 0, 'blue_concrete'), (9, 18, 'red_concrete'), (-9, 17, 'white_concrete')):
        b.set(x, 0, z, m), b.set(x, 1, z, 'glass'), b.set(x, 2, z, slab('smooth_quartz'))

    def car(x, z, along, m, wreck=0):
        """Four and a half long, two wide: cabin set back, wheels under it."""
        for i in range(5):
            for w in range(2):
                p, q = (x + w, z + i) if along == 'z' else (x + i, z + w)
                b.set(p, 0, q, 'black_concrete' if i in (0, 4) and R.random() < 0.3 * wreck else m)
                if i in (1, 2, 3):
                    b.set(p, 1, q, slab('smooth_stone') if wreck > 1 else 'black_stained_glass' if i != 2 else 'gray_stained_glass')
                    if wreck < 1:
                        b.set(p, 2, q, slab('smooth_quartz' if m == 'white_concrete' else 'polished_deepslate'))
    car(4, -33, 'z', 'white_concrete'), car(-6, -20, 'z', 'red_concrete', 1), car(5, 1, 'z', 'white_concrete', 2), car(-6, 12, 'z', 'blue_concrete', 1), car(2, 19, 'x', 'yellow_concrete', 1), car(4, 30, 'z', 'black_concrete'), car(-5, 35, 'z', 'white_concrete', 2)
    # A bus on its side against the left-hand shops.
    fill(-9, 0, 25, -7, 2, 33, lambda: R.choices(['green_concrete', 'white_concrete'], [3, 2])[0])
    for z in (26, 28, 30, 32):
        b.set(-8, 2, z, 'black_stained_glass'), b.set(-7, 1, z, 'black_stained_glass')

    # ---- what has come down already; craters; reinforcing rods. The middle of the road stays clear: they need it.
    for cx, cz, r in ((-4, -15, 2.0), (4, 12, 2.4), (-3, 27, 2.6), (5, -10, 1.6)):
        for x in range(cx - 4, cx + 5):
            for z in range(cz - 4, cz + 5):
                d = math.hypot(x - cx, z - cz) + R.uniform(-0.3, 0.3)
                if d < r and abs(x) > 1:
                    b.set(x, -1, z, 'air' if d < r * 0.7 else 'cobbled_deepslate'), b.set(x, -2, z, R.choice(['cobbled_deepslate', 'gravel', 'coarse_dirt']))
                elif d < r + 0.9 and abs(x) > 2 and b.get(x, 0, z) == 'air' and R.random() < 0.5:
                    b.set(x, 0, z, slab(R.choice(['smooth_stone', 'andesite', 'cobblestone'])))
    for _ in range(420):
        side, z = R.choice((-1, 1)), R.randint(Z0 + 1, 44)
        x = side * round(10 - abs(R.gauss(0, 2.1)))
        if abs(x) < 4 or b.get(x, -1, z) == 'air':
            continue
        y = 0
        while y < 3 and b.get(x, y, z) not in ('air', None):
            y += 1
        if y == 0 or y < 3 and R.random() < 0.3 and b.get(x, y - 1, z) in ('cobblestone', 'andesite', 'light_gray_concrete', 'stone', 'gray_concrete', 'gravel'):
            b.set(x, y, z, RUBBLE())
    for _ in range(26):
        x, z = R.choice((-1, 1)) * R.randint(4, 9), R.randint(-30, 40)
        if b.get(x, 0, z) == 'air' and b.get(x, -1, z) != 'air':
            b.set(x, 0, z, 'iron_bars[east=false,north=false,south=false,waterlogged=false,west=false]')
    # (Shade under the fronts is deep: enough light to see faces by.)
    for z in range(-32, 44, 8):
        for x in (-5, 5):
            if b.get(x, 5, z) == 'air':
                b.set(x, 5, z, 'light[level=8,waterlogged=false]')
    lo = b.save('sweetest_satisfaction')
    print('heart', [-lo[0], -lo[1], -lo[2]])


if __name__ == '__main__':
    evening_line()
    old_collection()
    broken_mile()
    last_lesson()
    seven_palms()
    still_yard()
    last_crossing()
    pure_love()
    king_takes_over()
    detention(False)
    detention(True)
    last_course()
    the_fever()
    sweetest_satisfaction()
