#!/usr/bin/env python3
"""Builds the places the curses live in (docs/LAIRS.md): the structure templates hush/HushLairs puts into the Hush.
Run: python3 -B tools/gen_lairs.py

As in gen_sanctums.py: a place's own coordinates, y 0 is where feet stand on the ground outside, one comes in along +z. The
numbers curse/Lair.java has (who stands where) are these coordinates."""
import random

from gen_sanctums import Build

slab = lambda m, t='bottom': f'{m}_slab[type={t},waterlogged=false]'
stair = lambda m, f, h='bottom': f'{m}_stairs[facing={f},half={h},shape=straight,waterlogged=false]'
log = lambda m, a='y': f'{m}[axis={a}]'
light = lambda n: f'light[level={n},waterlogged=false]'
LEAVES = '[distance=1,persistent=true,waterlogged=false]'


def joined(m, *d):
    """A pane, bars or a fence, joined on the sides {d}."""
    return f'{m}[' + ','.join(f'{k}={"true" if k in d else "false"}' for k in ('east', 'north', 'south')) + f',waterlogged=false,west={"true" if "west" in d else "false"}]'


def along(m, a):
    return joined(m, *(('east', 'west') if a == 'x' else ('north', 'south')))


def wall(m, up=True):
    return f'{m}_wall[east=none,north=none,south=none,up={"true" if up else "false"},waterlogged=false,west=none]'


def filler(b):
    def fill(x0, y0, z0, x1, y1, z1, m):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    b.set(x, y, z, m() if callable(m) else m)
    return fill


DIGIT = {'2': ('###', '..#', '###', '#..', '###'), '7': ('###', '..#', '.#.', '.#.', '.#.')}


# ------------------------------------------------------------------ the empty building in Roppongi, beside a graveyard (season 1, episode 3)
def empty_building():
    """Street z -20..-9; the building x -14..12, z -8..12, storeys every 6 (feet at 0, 6, 12, 18), roof 24; graves x -36..-16.
    Up: west end of the ground floor to the boutique; across that, and up at its east end; through the broken wall to the store room."""
    b, R = Build(), random.Random(103)
    fill = filler(b)
    X0, X1, Z0, Z1, W, E, N, S = -14, 12, -8, 12, -37, 18, -20, 17
    WALL = lambda: R.choices(['light_gray_concrete', 'stone', 'andesite', 'light_gray_terracotta', 'cracked_stone_bricks'], [22, 3, 3, 2, 1])[0]
    BARE = lambda: R.choices(['stone', 'smooth_stone', 'andesite', 'light_gray_concrete', 'cobblestone'], [6, 6, 4, 5, 1])[0]
    LINO = lambda: R.choices(['polished_diorite', 'diorite', 'polished_andesite', 'smooth_stone'], [10, 2, 3, 2])[0]
    RUBBLE = lambda: R.choice(['cobblestone', 'andesite', 'stone', slab('smooth_stone'), slab('cobblestone'), slab('andesite')])
    BOX = lambda: R.choices(['barrel[facing=up,open=false]', 'stripped_oak_wood[axis=y]', 'stripped_oak_wood[axis=x]', 'oak_planks', 'stripped_birch_wood[axis=x]'], [1, 5, 4, 3, 3])[0]

    fill(W, -5, N, E, -3, S, 'dirt')
    fill(W, -2, N, E, -2, S, 'dirt')
    fill(W, -1, N, E, -1, S, lambda: R.choices(['grass_block[snowy=false]', 'coarse_dirt', 'gravel'], [9, 2, 1])[0])
    fill(W, 0, N, E, 31, S, 'air')

    # ---- the street: the road, a kerb, a pavement, poles with their wires, a machine nobody fills
    fill(W, -1, N, E, -1, -13, lambda: R.choices(['gray_concrete', 'cyan_terracotta', 'cobbled_deepslate'], [30, 2, 1])[0])
    for x in range(W, E + 1):
        if x % 5 < 3:
            b.set(x, -1, -17, 'white_concrete' if R.random() < 0.8 else 'light_gray_concrete')
        b.set(x, -1, -12, 'smooth_stone')
        for z in (-11, -10, -9):
            b.set(x, -1, z, R.choices(['polished_andesite', 'andesite', 'stone_bricks'], [8, 2, 1])[0])
    for x in (-32, -15, 15):
        fill(x, 0, -12, x, 8, -12, wall('andesite'))
        b.set(x, 7, -13, along('dark_oak_fence', 'z')), b.set(x, 7, -11, along('dark_oak_fence', 'z'))
        b.set(x, 5, -11, 'light_gray_concrete')
    for x in range(W, E + 1):
        for z in (-13, -11):
            if b.get(x, 8, z) == 'air':
                b.set(x, 8, z, 'iron_chain[axis=x,waterlogged=false]')
    fill(8, 0, -9, 9, 1, -9, 'red_concrete'), fill(8, 1, -9, 8, 1, -9, 'gray_stained_glass')
    # What is meant to keep people out.
    for x in range(-6, 7, 2):
        b.set(x, 0, -10, 'yellow_concrete' if x % 4 == 0 else 'black_concrete') if abs(x) > 2 else None
    for x in (-5, 5):
        b.set(x, 0, -10, along('dark_oak_fence', 'x'))

    # ---- the shell of it
    for k in range(5):
        fill(X0, 6 * k - 1, Z0, X1, 6 * k - 1, Z1, BARE)
    fill(X0, -4, Z0, X1, -2, Z1, 'stone')
    for x in range(X0, X1 + 1):
        for z in range(Z0, Z1 + 1):
            ex, ez = x in (X0, X1), z in (Z0, Z1)
            if not (ex or ez):
                continue
            pier = ex and ez or ez and (x - X0) % 5 == 0 or ex and (z - Z0) % 5 == 0
            for y in range(0, 25):
                f = y % 6
                m = 'smooth_stone' if f == 5 else WALL()
                if not pier and 1 <= f <= 3 and y < 24:
                    k = R.random()
                    a = 'x' if ez else 'z'
                    m = 'air' if k < 0.24 else along('gray_stained_glass_pane', a) if k < 0.8 else 'spruce_planks' if k < 0.9 else along('glass_pane', a)
                elif f == 4 and not pier and R.random() < 0.05:
                    m = along('iron_bars', 'x' if ez else 'z')
                b.set(x, y, z, m)
    # Old rain down the front of it.
    for _ in range(26):
        x, y = R.randint(X0, X1), R.randint(8, 23)
        for d in range(R.randint(2, 6)):
            if b.get(x, y - d, Z0) in ('light_gray_concrete', 'stone', 'andesite', 'smooth_stone'):
                b.set(x, y - d, Z0, 'gray_concrete' if d == 0 else 'light_gray_terracotta')
    # On the roof: the tank on its legs, a dead air conditioner or two, and the frame of a sign with nothing in it.
    fill(X0 + 1, 24, Z0 + 1, X1 - 1, 24, Z1 - 1, 'air')
    for x in (5, 9):
        for z in (4, 8):
            fill(x, 24, z, x, 25, z, 'iron_bars[east=false,north=false,south=false,waterlogged=false,west=false]')
    fill(5, 26, 4, 9, 28, 8, lambda: R.choice(['waxed_weathered_cut_copper', 'light_gray_concrete', 'light_gray_concrete']))
    for x in (-10, -7):
        fill(x, 24, 8, x + 1, 25, 9, 'light_gray_concrete'), b.set(x, 25, 7, 'iron_trapdoor[facing=north,half=bottom,open=true,powered=false,waterlogged=false]')
    for x in range(-12, 1):
        for y in range(25, 31):
            if x in (-12, 0) or y in (25, 30) or x == -6:
                b.set(x, y, Z0, along('iron_bars', 'x'))
    # The name down the side of it, one letter a storey, all of them gone but the boxes.
    for k in range(3):
        fill(10, 7 + 6 * k, Z0 - 1, 11, 9 + 6 * k, Z0 - 1, 'white_stained_glass' if k != 1 else 'air'), fill(10, 6 + 6 * k, Z0 - 1, 11, 6 + 6 * k, Z0 - 1, 'black_concrete')

    def pillars(y):
        for x in (-7, 3):
            for z in (-2, 5):
                fill(x, y, z, x, y + 4, z, lambda: R.choices(['light_gray_concrete', 'stone'], [6, 1])[0])

    def litter(y, n, x0=X0 + 1, x1=X1 - 1, z0=Z0 + 1, z1=Z1 - 1):
        for _ in range(n):
            x, z = R.randint(x0, x1), R.randint(z0, z1)
            if b.get(x, y, z) == 'air' and b.get(x, y - 1, z) != 'air':
                b.set(x, y, z, R.choice([slab('smooth_stone'), slab('andesite'), slab('cobblestone'), 'light_gray_carpet', 'white_carpet', 'gray_carpet', 'stone_button[face=floor,facing=north,powered=false]']))

    def cables(y, n):
        for _ in range(n):
            x, z = R.randint(X0 + 2, X1 - 2), R.randint(Z0 + 2, Z1 - 2)
            for d in range(R.randint(1, 2)):
                if b.get(x, y + 4 - d, z) == 'air':
                    b.set(x, y + 4 - d, z, 'iron_chain[axis=y,waterlogged=false]')

    # ---- the ground floor: a hall with its doors gone, letter boxes, a lift that isn't coming, a desk
    fill(-2, 0, Z0, 2, 3, Z0, 'air'), fill(-2, 4, Z0, 2, 4, Z0, 'iron_block')
    for x in (-2, -1, 2):
        b.set(x, 3, Z0, along('iron_bars', 'x'))
    b.set(2, 2, Z0, along('iron_bars', 'x')), fill(-3, 4, Z0 - 2, 3, 4, Z0 - 1, slab('smooth_stone', 'top'))
    fill(-4, -1, Z0 + 1, 11, -1, 3, LINO)
    pillars(0)
    fill(-8, 0, -7, -8, 4, 2, WALL), fill(-8, 0, -2, -8, 2, -1, 'air')
    for z in range(-6, -2):
        for y in (1, 2):
            b.set(-7, y, z, 'iron_trapdoor[facing=east,half=bottom,open=%s,powered=false,waterlogged=false]' % ('false' if R.random() < .3 else 'true'))
    fill(4, 0, 6, 11, 4, 6, WALL)
    for x in (5, 9):
        fill(x, 0, 6, x + 1, 2, 6, 'iron_block'), b.set(x + 2, 1, 5, 'stone_button[face=wall,facing=north,powered=false]'), b.set(x, 3, 6, 'black_concrete'), b.set(x + 1, 3, 6, 'black_concrete')
    fill(6, 0, -4, 6, 0, 0, 'dark_oak_planks'), fill(6, 1, -4, 6, 1, 0, slab('dark_oak')), b.set(8, 0, -2, stair('dark_oak', 'east'))
    for x, z in ((10, -6), (10, -5), (11, -6), (-3, 10), (-2, 10), (-3, 11)):
        b.set(x, 0, z, BOX())
    litter(0, 46), cables(0, 7)

    # ---- up to the boutique: along the west wall
    def flight(x0, x1, z, step, y):
        """Six steps up from ({z}, {y}), {step} a step; the slab over it open."""
        for i in range(6):
            for x in range(x0, x1 + 1):
                zz = z + i * step
                b.set(x, y + 5, zz, 'air')
                for k in range(0, i):
                    b.set(x, y + k, zz, 'stone')
                b.set(x, y + i, zz, stair('stone_brick', 'south' if step > 0 else 'north'))
    flight(-13, -12, 3, 1, 0)
    fill(-11, 0, 3, -11, 4, 8, WALL), fill(-11, 0, 9, -11, 4, 9, WALL)
    for z in range(3, 9):
        b.set(-11, 6, z, along('iron_bars', 'z'))
    for x in (-13, -12):
        b.set(x, 6, 2, along('iron_bars', 'x'))

    # ---- 2F, the boutique: the window with its stage, rails with what nobody bought, mirrors, a counter; and the dummies (curse/Lair)
    y = 6
    fill(-13, 5, -7, 11, 5, 11, lambda: R.choices(['spruce_planks', 'stripped_spruce_wood[axis=x]', 'dark_oak_planks'], [12, 3, 1])[0])
    for z in range(3, 9):
        fill(-13, 5, z, -12, 5, z, 'air')
    flight(-13, -12, 3, 1, 0)
    pillars(y)
    fill(-11, y, -7, 7, y, -6, slab('smooth_quartz'))
    for x in range(-11, 8):
        if (x + 1) % 5:
            fill(x, y + 1, Z0, x, y + 3, Z0, along('glass_pane', 'x') if R.random() < 0.8 else 'air')
    for z0, zs in ((-3, 3), (1, 3), (8, 3)):
        for x0 in (-5, 4):
            if z0 == 8 and x0 == 4:
                continue
            for x in (x0, x0 + 5):
                fill(x, y, z0, x, y + 1, z0, joined('dark_oak_fence'))
            for i in range(1, 5):
                b.set(x0 + i, y + 1, z0, 'iron_chain[axis=x,waterlogged=false]')
                if R.random() < 0.55:
                    b.set(x0 + i, y, z0, R.choice(['gray_wool', 'light_gray_wool', 'black_wool', 'brown_wool']))
    fill(-10, y, 11, -5, y, 11, 'dark_oak_planks'), fill(-10, y + 1, 11, -5, y + 1, 11, slab('dark_oak'))
    for x in range(-2, 8, 3):
        fill(x, y, 11, x + 1, y + 2, 11, 'light_gray_stained_glass'), b.set(x + 2, y, 11, 'dark_oak_planks'), b.set(x + 2, y + 1, 11, 'dark_oak_planks'), b.set(x + 2, y + 2, 11, 'dark_oak_planks')
    b.set(-9, y + 1, 9, 'air'), fill(-9, y, 8, -6, y, 8, 'dark_oak_planks'), b.set(-7, y + 1, 8, 'polished_blackstone_slab[type=bottom,waterlogged=false]')
    for z in (-4, 0):  # two changing rooms on the east wall, the curtain of one half down
        fill(9, y, z, 11, y + 2, z, 'dark_oak_planks')
        for zz in (z + 1, z + 2):
            b.set(9, y + 2, zz, 'red_wool'), b.set(9, y + 1, zz, 'red_wool' if z or zz == 1 else 'air'), b.set(9, y, zz, 'air')
    fill(9, y, 3, 11, y + 2, 3, 'dark_oak_planks')
    litter(y, 30, -10, 8), cables(y, 9)

    # ---- and on up, at the far end of it
    flight(10, 11, 10, -1, 6)
    for z in range(5, 11):
        b.set(9, 12, z, along('iron_bars', 'z'))

    # ---- 3F: an office with a wall broken in; behind that the store room, and its corner
    y = 12
    pillars(y)
    fill(2, y, -7, 2, y + 4, 11, WALL)
    fill(2, y, -6, 2, y + 2, -5, 'air')  # the door it has
    HOLE = {1: (0, 3), 2: (0, 4), 3: (0, 4), 4: (0, 3), 5: (1, 3)}  # and the one somebody made
    for z, (lo, hi) in HOLE.items():
        for h in range(lo, hi):
            b.set(2, y + h, z, 'air')
    for x, z, h in ((1, 1, 1), (1, 2, 1), (0, 2, 1), (1, 4, 2), (0, 4, 1), (-1, 3, 1), (1, 5, 1), (0, 1, 1), (-2, 4, 1), (3, 5, 1), (3, 1, 1)):
        for k in range(h):
            b.set(x, y + k, z, R.choice(['cobblestone', 'andesite', 'stone']) if k < h - 1 else RUBBLE())
    for z, x in ((-3, 5), (-3, 8), (1, 8)):  # desks
        fill(x, y, z, x + 1, y, z, slab('birch', 'top')), b.set(x, y, z + 1, stair('spruce', 'north'))
    fill(4, y, -7, 7, y + 1, -7, 'light_gray_concrete')
    for x0 in (-10, -4):  # racks, half of them empty
        for z in range(-5, 4):
            if z in (-1,):
                continue
            for h in (0, 1, 2):
                b.set(x0, y + h, z, along('iron_bars', 'z') if z in (-5, 3, 0, -2) and h else BOX() if R.random() < (0.5 if h < 2 else 0.25) else slab('spruce', 'top') if h < 2 else 'air')
    # The corner: boxes as high as somebody small could pile them, room for one behind.
    for x, z, h in ((-10, 11, 2), (-10, 10, 2), (-10, 9, 1), (-11, 8, 2), (-12, 8, 1), (-9, 11, 1), (-13, 7, 1), (-9, 9, 1), (-8, 10, 1)):
        for k in range(h):
            b.set(x, y + k, z, BOX())
    b.set(-13, y, 11, 'white_carpet'), b.set(-12, y, 11, 'light_blue_carpet'), b.set(-13, y, 10, 'potted_azure_bluet')
    for x, z in ((-1, 9), (0, 9), (0, 10), (-1, 10), (1, 11), (-5, 11), (-4, 11), (-6, -7), (-5, -7), (-12, -7), (-13, -7)):
        b.set(x, y, z, BOX())
        if R.random() < 0.4:
            b.set(x, y + 1, z, BOX())
    # The window on the graves, and no glass in it any more: that is the way it goes.
    fill(X0, y, 0, X0, y + 3, 5, 'air')
    b.set(X0, y, 0, slab('smooth_stone')), b.set(X0, y, 5, 'stone'), b.set(X0, y + 3, 0, 'light_gray_concrete'), b.set(X0, y + 3, 5, 'light_gray_concrete')
    litter(y, 44), cables(y, 9)
    litter(18, 40), pillars(18)

    # ---- under that window: a lean-to, its roof halfway down
    fill(-18, 0, -1, -15, 4, 6, 'air')
    for x in (-18, -15):
        for z in (-1, 6):
            fill(x, 0, z, x, 3, z, log('dark_oak_log'))
    fill(-19, 4, -2, -15, 4, 7, lambda: R.choice(['waxed_weathered_cut_copper', 'waxed_exposed_cut_copper', 'waxed_oxidized_cut_copper']))
    fill(-17, 0, 1, -16, 0, 4, lambda: R.choice(['barrel[facing=north,open=false]', 'hay_block[axis=x]', 'dark_oak_planks'])), b.set(-16, 1, 3, 'barrel[facing=up,open=false]')

    # ---- the graves, in rows, each with its path
    for x in range(W, X0):
        for z in range(-8, S + 1):
            if x in (W, X0 - 1) or z in (-8, S):
                if x == X0 - 1 and -3 < z < 9:
                    continue
                if z == -8 and -28 <= x <= -25:
                    continue
                b.set(x, 0, z, R.choice(['stone_bricks', 'stone_bricks', 'mossy_stone_bricks'])), b.set(x, 1, z, slab('deepslate_tile'))
            elif (z + 6) % 4 == 1 or -28 <= x <= -25:
                b.set(x, -1, z, R.choice(['gravel', 'gravel', 'andesite', 'stone_bricks']))
    for s in (-29, -24):
        fill(s, 0, -8, s, 2, -8, 'stone_bricks'), b.set(s, 3, -8, slab('deepslate_tile'))
    STONES = ['polished_andesite', 'polished_diorite', 'polished_deepslate', 'andesite', 'stone_bricks']
    for z in range(-4, 16, 4):
        for x in range(-35, -19, 2):
            if -29 < x < -24 or R.random() < 0.07:
                continue
            m = R.choice(STONES)
            b.set(x, 0, z, m), b.set(x, 1, z, wall(R.choice(['andesite', 'stone_brick', 'polished_deepslate', 'diorite'])))
            if R.random() < 0.5:
                b.set(x, 2, z, wall(R.choice(['andesite', 'polished_deepslate'])))
            b.set(x, 0, z - 1, R.choice([slab('smooth_stone'), slab('andesite'), slab('stone_brick')]))
            if R.random() < 0.28:
                b.set(x, 1, z - 1, 'air'), b.set(x, 0, z - 1, R.choice(['potted_dead_bush', 'potted_white_tulip', 'candle[candles=2,lit=false,waterlogged=false]']))
            if R.random() < 0.55:  # the long boards behind
                fill(x, 0, z + 1, x, R.randint(1, 2), z + 1, joined('pale_oak_fence'))
    for x, z in ((-30, -6), (-23, -6)):  # lanterns of stone
        b.set(x, 0, z, 'stone_bricks'), b.set(x, 1, z, wall('stone_brick')), b.set(x, 2, z, 'chiseled_stone_bricks'), b.set(x, 3, z, slab('stone_brick'))
    for tx, tz, h in ((-34, 14, 6), (-21, 15, 5), (-35, -6, 5)):
        fill(tx, 0, tz, tx, h, tz, log('dark_oak_log'))
        for dx, dz, dy in ((1, 0, 3), (2, 0, 4), (-1, 0, 4), (0, -1, 3), (0, -2, 4), (1, -1, 5), (2, -3, 5), (3, 0, 5)):
            p = (tx + dx, dy, tz + dz)
            if b.get(*p) == 'air':
                b.set(*p, log('dark_oak_log', 'x' if dx else 'z'))
                for q in ((0, 1, 0), (1, 1, 0), (0, 1, -1)):
                    k = tuple(p[i] + q[i] for i in range(3))
                    if b.get(*k) == 'air' and W < k[0] < X0 - 1 and R.random() < 0.6:
                        b.set(*k, 'dark_oak_leaves' + LEAVES)
    for _ in range(190):
        x, z = R.randint(W + 1, E), R.randint(-7, S)
        if b.get(x, -1, z) == 'grass_block[snowy=false]' and b.get(x, 0, z) == 'air':
            b.set(x, 0, z, R.choice(['short_grass', 'short_grass', 'fern', 'dead_bush']))
    for x, yy, z in ((-13, 10, -7), (11, 10, -7), (-6, 10, 11), (-13, 16, 11), (1, 16, 11), (11, 16, -7), (-13, 4, -7), (11, 4, 5), (-3, 16, -7)):
        if b.get(x, yy, z) == 'air':
            b.set(x, yy, z, 'cobweb')
    # Something to see by: a tube or two that still burn, and what comes in at the windows.
    for x, yy, z in ((0, 4, -3), (-4, 10, 2), (7, 16, 2), (-6, 16, 8)):
        b.set(x, yy, z, 'waxed_copper_bulb[lit=true,powered=false]')
    for yy in (3, 9, 15):
        for x in (-10, -4, 1, 7):
            for z in (-5, 1, 7):
                if b.get(x, yy, z) == 'air':
                    b.set(x, yy, z, light(7 if yy == 3 else 10))
    # Where something waits there is light to see it by. The shop: its window still lit (but for the one), a runner down the middle, its name over the counter.
    BULB = 'waxed_copper_bulb[lit=%s,powered=false]'
    for x in (-10, -6, -1, 4, 7):
        b.set(x, 10, -6, BULB % ('false' if x == -1 else 'true'))
    for x in range(-9, 8):
        for z in (-1, 0):
            if b.get(x, 6, z) == 'air' or 'slab' in b.get(x, 6, z) or 'carpet' in b.get(x, 6, z):
                b.set(x, 6, z, 'white_carpet' if (x * 7 + z * 3) % 11 else 'air')
    fill(-11, 9, 11, -4, 10, 11, 'black_concrete')
    for x in (-10, -9, -7, -6, -5):
        b.set(x, 9, 11, 'white_concrete')
    for x, yy, z in ((-7, 10, 8), (4, 10, 7), (6, 10, 1)):
        b.set(x, yy, z, BULB % 'true')
    # The store room: one over the hole, and one over the corner that somebody small had.
    for x, yy, z in ((0, 16, 3), (-11, 16, 9), (-8, 16, -4)):
        b.set(x, yy, z, BULB % 'true')
    lo = b.save('empty_building')
    print('heart', [-lo[0], -lo[1], -lo[2]])


# ------------------------------------------------------------------ Meiji-Jingumae Station (season 2, episode 8; chapters 86 and 87)
def meiji_jingumae():
    """The avenue with its zelkovas, exits 2 and 7 (x -24..24, z -18..18); B1F, the ticket hall (feet at -8); B2F, the concourse (feet
    at -16), where the stake is that holds the curtain up: (0, -16, 0). Further down it doesn't go: that is shut."""
    b, R = Build(), random.Random(903)
    fill = filler(b)
    X, Z, HX, HZ, B1, B2 = 24, 18, 20, 13, -8, -16
    TILE = lambda: R.choices(['white_concrete', 'smooth_quartz', 'polished_diorite', 'light_gray_concrete'], [14, 8, 3, 1])[0]
    FLOOR = lambda: R.choices(['polished_diorite', 'smooth_stone', 'polished_andesite'], [12, 6, 1])[0]
    CEIL = lambda: R.choices(['light_gray_concrete', 'white_concrete'], [9, 2])[0]
    GREEN, BROWN = 'lime_concrete', 'brown_concrete'

    fill(-X, B2 - 3, -Z, X, -4, Z, 'stone')
    fill(-X, -3, -Z, X, -2, Z, 'stone')
    fill(-X, 0, -Z, X, 13, Z, 'air')

    # ---- the avenue
    for x in range(-X, X + 1):
        for z in range(-Z, Z + 1):
            a = abs(z)
            m = R.choices(['gray_concrete', 'cyan_terracotta'], [24, 1])[0] if a < 7 else 'smooth_stone' if a == 7 else R.choices(['polished_andesite', 'andesite', 'stone_bricks', 'polished_diorite'], [8, 2, 2, 1])[0]
            if a == 0 and x % 6 < 4 or a == 5 and x % 2 == 0:
                m = 'white_concrete'
            if -3 <= x <= 3 and a < 7:
                m = 'white_concrete' if z % 2 == 0 else 'gray_concrete'
            b.set(x, -1, z, m)
    for s in (-1, 1):
        for tx in (-21, -7, 8, 21):
            tz = s * 8
            h = R.randint(5, 6)
            # (A zelkova: a trunk that parts low down, and a crown like an open fan.)
            for x in range(tx - 4, tx + 5):
                for z in range(tz - 3, tz + 4):
                    for y in range(h, h + 6):
                        r = 1.4 + (y - h) * 0.8 if y < h + 4 else 3.6 - (y - h - 3) * 0.9
                        if ((x - tx) ** 2 + (z - tz) ** 2) ** 0.5 < r - R.random() * 0.9 and abs(x) <= X and abs(z) <= Z:
                            b.set(x, y, z, R.choice(['oak_leaves', 'oak_leaves', 'dark_oak_leaves', 'azalea_leaves']) + LEAVES)
            fill(tx, 0, tz, tx, h + 2, tz, log('pale_oak_log'))
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if abs(tx + dx) <= X:
                    b.set(tx + dx, h - 1 + R.randint(0, 1), tz + dz, log('pale_oak_log'))
                    b.set(tx + dx, -1, tz + dz, 'coarse_dirt')
        for lx in (-14, 15):
            fill(lx, 0, s * 8, lx, 6, s * 8, wall('polished_deepslate')), b.set(lx, 7, s * 8, 'waxed_copper_bulb[lit=true,powered=false]')
    # Two stone lanterns, as at the end of it that goes to the shrine.
    for z in (-9, 9):
        for x in (-2, 2):
            b.set(x, 0, z, 'stone_bricks'), fill(x, 1, z, x, 2, z, wall('stone_brick')), b.set(x, 3, z, 'chiseled_stone_bricks'), b.set(x, 4, z, slab('stone_brick'))

    def turned(f, s):
        """The same for the other exit: half a turn round the middle."""
        def put(x, y, z, m):
            if s < 0:
                x, z = -x, -z
                if isinstance(m, str):
                    for p, q in (('facing=east', 'facing=west'), ('facing=north', 'facing=south')):
                        m = m.replace(p, '@').replace(q, p).replace('@', q)
            b.set(x, y, z, m)
        f(put)

    # ---- B1F: the ticket hall
    fill(-HX - 1, B1 - 1, -HZ - 1, HX + 1, -3, HZ + 1, TILE), fill(-HX, B1, -HZ, HX, -4, HZ, 'air'), fill(-HX, B1 - 1, -HZ, HX, B1 - 1, HZ, FLOOR), fill(-HX, -3, -HZ, HX, -3, HZ, CEIL)
    # ---- B2F: the concourse
    fill(-HX - 1, B2 - 2, -HZ - 1, HX + 1, -10, HZ + 1, TILE), fill(-HX, B2, -HZ, HX, -11, HZ, 'air'), fill(-HX, B2 - 1, -HZ, HX, B2 - 1, HZ, FLOOR), fill(-HX, -10, -HZ, HX, -10, HZ, CEIL)
    # A stripe in the colours of the two lines, and a dark skirting, round both.
    for y0, h in ((B1, 3), (B2, 4)):
        for x in range(-HX - 1, HX + 2):
            for z in (-HZ - 1, HZ + 1):
                b.set(x, y0, z, 'gray_concrete'), b.set(x, y0 + h, z, GREEN if z < 0 else BROWN)
        for z in range(-HZ, HZ + 1):
            for x in (-HX - 1, HX + 1):
                b.set(x, y0, z, 'gray_concrete'), b.set(x, y0 + h, z, GREEN if z < 0 else BROWN)
    # Tubes in the ceilings. Over the stake they are out.
    for y, lit in ((-3, 0.8), (-10, 0.62)):
        for x in range(-18, 19, 6):
            for z in range(-HZ + 1, HZ):
                if z % 5 == 0:
                    continue
                on = R.random() < lit and not (y == -10 and abs(x) < 8 and abs(z) < 6)
                b.set(x, y, z, 'sea_lantern' if on else 'gray_stained_glass')
                if not on:
                    b.set(x, y + 1, z, 'black_concrete') if y == -3 else None
    # Pillars, clad, with the same stripe.
    for y0, top, at in ((B1, -4, [(x, z) for x in (-14, -5, 4, 13) for z in (-10, 9)]), (B2, -11, [(x, z) for x in (-14, -6, 5, 13) for z in (-8, 7)])):
        for x, z in at:
            for dx in (0, 1):
                for dz in (0, 1):
                    fill(x + dx, y0, z + dz, x + dx, top, z + dz, 'smooth_quartz'), b.set(x + dx, y0, z + dz, 'gray_concrete')
                    b.set(x + dx, y0 + 3, z + dz, GREEN if z < 0 else BROWN)

    def exit_(number):
        def f(put):
            # Eight steps down from the pavement, three wide, with a rail, a roof of glass and the number on a post.
            for i in range(9):
                for z in (-13, -12, -11):
                    for y in range(-i, 0 if i > 6 else 3):
                        put(-19 + i, y, z, 'air')
                    if i < 8:
                        put(-19 + i, -1 - i, z, stair('stone_brick', 'west'))
            for i in range(8):
                for z in (-14, -10):
                    for y in range(-1 - i, -1):
                        if y > -4 or z == -14:
                            put(-19 + i, y, z, TILE())
                if i:
                    for y in range(B1, -1 - i):
                        for z in (-13, -12, -11):
                            put(-19 + i, y, z, 'stone')
                        put(-19 + i, y, -10, TILE())
            for y in range(B1, -1):
                for z in (-13, -12, -11):
                    put(-20, y, z, 'stone')
                put(-20, y, -10, TILE())
            for x in range(-19, -11):
                for z in (-14, -10):
                    put(x, -1, z, 'smooth_stone'), put(x, 0, z, 'light_gray_concrete'), put(x, 1, z, along('light_gray_stained_glass_pane', 'x'))
                    put(x, 2, z, along('light_gray_stained_glass_pane', 'x')) if x % 3 else put(x, 2, z, 'light_gray_concrete')
                for z in range(-14, -9):
                    put(x, 3, z, 'light_gray_stained_glass' if x % 3 and z not in (-14, -10) else 'light_gray_concrete')
            for z in range(-14, -9):
                for y in (0, 1, 2):
                    put(-11, y, z, 'light_gray_concrete' if y == 0 else along('light_gray_stained_glass_pane', 'z'))
                put(-11, 3, z, 'light_gray_concrete')
            # The board over it: the blue one, and which exit this is, in black on yellow.
            for dx in range(5):
                for dy in range(7):
                    on = 0 < dx < 4 and 0 < dy < 6 and DIGIT[number][5 - dy][dx - 1] == '#'
                    put(-15 - (4 - dx) + 3, 4 + dy, -10, 'black_concrete' if on else 'yellow_concrete')
                    # (To be read from both sides.)
                    on = 0 < dx < 4 and 0 < dy < 6 and DIGIT[number][5 - dy][3 - dx] == '#'
                    put(-15 - (4 - dx) + 3, 4 + dy, -11, 'black_concrete' if on else 'yellow_concrete')
            for dx in range(2):
                for dy in range(7):
                    for z in (-10, -11):
                        put(-18 + dx, 4 + dy, z, 'blue_concrete' if dy not in (2, 3, 4) else 'white_concrete' if dy != 3 else 'light_blue_concrete')
        return f
    turned(exit_('2'), 1), turned(exit_('7'), -1)

    def gates(put):
        # The barrier: a line of gates, panels to both sides of it.
        for x in range(-HX, HX + 1):
            if -7 <= x <= 7:
                if x % 2:
                    for z in (-7, -6):
                        put(x, B1, z, 'light_gray_concrete')
                    put(x, B1 + 1, -7, 'heavy_weighted_pressure_plate[power=0]'), put(x, B1 + 1, -6, slab('smooth_quartz'))
            else:
                put(x, B1, -7, 'light_gray_concrete'), put(x, B1 + 1, -7, along('light_gray_stained_glass_pane', 'x'))
        for x in range(-6, 7):
            put(x, -5, -7, 'black_concrete' if x % 4 else GREEN if x < 0 else BROWN)
        # Machines, and the map of fares over them.
        for x in range(0, 13):
            put(x, B1, -13, 'light_gray_concrete'), put(x, B1 + 1, -13, 'waxed_copper_bulb[lit=true,powered=false]' if x % 3 == 1 else 'light_gray_concrete' if x % 3 else 'black_concrete')
            for y in (B1 + 2, B1 + 3):
                put(x, y, -14, 'white_concrete' if (x * 3 + y) % 5 else GREEN if x % 2 else BROWN)
        # Lockers.
        for z in range(-6, 7, 1):
            for y in range(3):
                if abs(z) > 2:
                    put(-20, B1 + y, z, 'barrel[facing=east,open=false]')

        # Down to B2F: from the end towards the middle, so that one comes down facing it.
        for i in range(8):
            for z in (-2, -1, 0, 1):
                if i < 7:
                    put(-15 + i, B1 - 1, z, 'air'), put(-15 + i, B1 - 2, z, 'air')
                put(-15 + i, B1 - 1 - i, z, stair('stone_brick', 'west'))
                for y in range(B2 - 1, B1 - 1 - i):
                    put(-15 + i, y, z, 'light_gray_concrete')
            for z in (-3, 2):
                if i < 7:
                    put(-15 + i, B1, z, along('light_gray_stained_glass_pane', 'x')), put(-15 + i, B1 - 1, z, 'smooth_stone')
                for y in range(B2, B1 - 1 - i):
                    put(-15 + i, y, z, TILE())
                if B1 - 1 - i > B2 - 1 and i:
                    put(-15 + i, B1 - 1 - i, z, slab('smooth_stone'))
        for z in (-3, -2, -1, 0, 1, 2):
            put(-8, B1, z, along('light_gray_stained_glass_pane', 'z'))
            for y in range(B2, B1 - 1):
                put(-16, y, z, TILE())
        for x in (-13, -12, -11, -10):  # what it says over them
            put(x, -5, -3, 'yellow_concrete' if x == -13 else 'black_concrete')
    turned(gates, 1), turned(gates, -1)

    # ---- B2F
    # The raised yellow line for those who can't see it, from stair to stair and along both sides.
    for x in range(-18, 19):
        for z in (-5, 5):
            b.set(x, B2 - 1, z, 'yellow_concrete')
    for s in (-1, 1):
        for z in range(-5, 6):
            b.set(s * 6, B2 - 1, z, 'yellow_concrete')
        # Posters, lit from behind: two out of three.
        for x0 in (-18, -11, -4, 3, 10):
            if s > 0 and x0 in (-4,):
                continue
            c = R.sample(['light_blue_concrete', 'magenta_concrete', 'orange_concrete', 'red_concrete', 'cyan_concrete', 'pink_concrete', 'purple_concrete'], 2)
            for x in range(x0, x0 + 6):
                for y in range(1, 4):
                    edge = x in (x0, x0 + 5)
                    b.set(x, B2 + y, s * (HZ + 1), 'black_concrete' if edge else c[0] if (x - x0 + y * 2) % 5 < 3 else c[1] if (x + y) % 3 else 'white_concrete')
        # Benches, a machine with drinks.
        for x0 in (-9, 7):
            fill(x0, B2, s * 12, x0 + 2, B2, s * 12, stair('spruce', 'south' if s > 0 else 'north'))
        fill(s * 19, B2, s * 11, s * 19, B2 + 2, s * 12, 'red_concrete' if s > 0 else 'blue_concrete'), fill(s * 18, B2 + 1, s * 11, s * 18, B2 + 1, s * 12, 'air')
    # On down to the platforms, B5F: the shutter is down, and it has been tried from the other side.
    for x in range(-4, 5):
        for y in range(5):
            b.set(x, B2 + y, HZ + 1, 'light_gray_concrete' if abs(x) == 4 or y == 4 else 'black_concrete')
            if abs(x) < 4 and y < 4:
                b.set(x, B2 + y, HZ, along('iron_bars', 'x')) if not (x in (1, 2) and y == 1) else b.set(x, B2 + y, HZ, 'air')
    for x in range(-4, 5):
        b.set(x, B2 + 5, HZ + 1, BROWN if x in (-3,) else 'black_concrete' if x % 2 else 'white_concrete')
    # The thirty-first of October: what people let fall when they ran.
    for x, z, m in ((-3, 10, 'carved_pumpkin[facing=east]'), (9, -10, 'carved_pumpkin[facing=south]'), (-17, 4, 'jack_o_lantern[facing=east]'), (3, 11, 'orange_carpet'), (2, 10, 'purple_carpet'),
                    (-10, 6, 'black_carpet'), (11, 5, 'white_carpet'), (16, -7, 'orange_carpet'), (-4, -10, 'brown_carpet'), (-17, -9, 'decorated_pot[cracked=true,facing=north,waterlogged=false]')):
        if b.get(x, B2, z) == 'air':
            b.set(x, B2, z, m)
    for x, z, m in ((8, -3, 'carved_pumpkin[facing=west]'), (-3, 3, 'orange_carpet'), (2, -9, 'white_carpet'), (17, 4, 'purple_carpet')):
        if b.get(x, B1, z) == 'air':
            b.set(x, B1, z, m)
    # It went in hard: the floor is broken round it.
    for x in range(-3, 4):
        for z in range(-3, 4):
            r = (x * x + z * z) ** 0.5 + R.random() * 0.9
            if r < 3.2:
                b.set(x, B2 - 1, z, 'cracked_deepslate_tiles' if r < 1.6 else R.choice(['cracked_stone_bricks', 'cobbled_deepslate', 'andesite']))
            if 1.5 < r < 2.9 and R.random() < 0.3:
                b.set(x, B2, z, R.choice([slab('andesite'), slab('cobbled_deepslate'), slab('smooth_stone')]))
    b.set(0, B2, 0, 'jjk:curtain_stake[broken=false]')
    for y0 in (B1 + 3, B2 + 4):
        for x in (-17, -10, -3, 3, 10, 17):
            for z in (-11, -4, 4, 11):
                if b.get(x, y0, z) == 'air':
                    b.set(x, y0, z, light(9 if y0 > -10 else 7))
    lo = b.save('meiji_jingumae')
    print('heart', [-lo[0], -lo[1], -lo[2]])


# ------------------------------------------------------------------ the stake on B2F
def stake():
    """An old black post driven in at a slant, bound in strips of pale cloth; and what is left of it. Cubes only, all from one small sheet."""
    import json
    import os

    from PIL import Image
    res = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'src/main/resources/assets/jjk')
    R = random.Random(31)
    im = Image.new('RGB', (16, 16))
    for x in range(16):
        for y in range(16):
            k = R.uniform(0.8, 1.2)
            c = (46, 34, 42) if x < 8 else (196, 186, 160) if y < 8 else (74, 48, 92)
            if x < 8 and (x + y // 5) % 3 == 0:
                c = (30, 21, 29)
            im.putpixel((x, y), tuple(min(255, int(v * k)) for v in c))
    im.save(os.path.join(res, 'textures/block/curtain_stake.png'))

    def cube(x, y, z, w, h, t):
        u0, v0 = {'wood': (0, 0), 'cloth': (8, 0), 'ink': (8, 8)}[t]
        f = {s: {'uv': [u0, v0, u0 + min(8, max(1, w)), v0 + min(8, max(1, h if s not in ('up', 'down') else w))], 'texture': '#all'} for s in ('north', 'south', 'east', 'west', 'up', 'down')}
        return {'from': [x - w / 2, y, z - w / 2], 'to': [x + w / 2, y + h, z + w / 2], 'faces': f}

    def post(upto):
        out = []
        for i in range(upto):
            # (Each course a little further over: it went in crooked.)
            y, lean = i * 2, 0.22 * i
            w = (6.4 if i == 0 else 5.6 - 0.14 * i) + R.choice((-0.3, 0, 0.3))
            out.append(cube(8 + lean, y, 8 - lean * 0.5, w, 2, 'wood'))
            if i in (3, 4, 8, 9, 10):
                out.append(cube(8 + lean, y + 0.3, 8 - lean * 0.5, w + 0.7, 1.4, 'cloth'))
            if i in (6, 12):
                out.append(cube(8 + lean, y + 0.5, 8 - lean * 0.5, w + 0.4, 0.9, 'ink'))
        return out
    whole = post(14) + [cube(11.2, 28, 6.4, 2.6, 1.6, 'wood'), cube(11.8, 29.6, 6.1, 1.2, 1.2, 'wood')]
    # The ends of the cloth, hanging.
    for x, y, z, h in ((11.9, 3.5, 7.0, 4), (6.1, 13, 6.9, 5), (11.6, 14, 9.8, 6), (9.4, 15, 3.9, 4)):
        whole.append(cube(x, y, z, 0.7, h, 'cloth'))
    left = post(2) + [cube(7, 4, 7, 2, 2.2, 'wood'), cube(9.6, 4, 8.6, 1.6, 1.2, 'wood'), cube(8, 4, 9.8, 1.2, 3, 'wood'), cube(13.4, 0, 4, 1.6, 1.2, 'wood'), cube(3, 0, 12.6, 2, 1, 'wood'), cube(12.5, 0, 12, 2.4, 0.5, 'cloth')]
    for name, parts in (('curtain_stake', whole), ('curtain_stake_broken', left)):
        json.dump({'textures': {'all': 'jjk:block/curtain_stake', 'particle': 'jjk:block/curtain_stake'}, 'elements': parts}, open(os.path.join(res, f'models/block/{name}.json'), 'w'), separators=(',', ':'))
    json.dump({'variants': {'broken=false': {'model': 'jjk:block/curtain_stake'}, 'broken=true': {'model': 'jjk:block/curtain_stake_broken'}}}, open(os.path.join(res, 'blockstates/curtain_stake.json'), 'w'))


if __name__ == '__main__':
    stake()
    empty_building()
    meiji_jingumae()
