#!/usr/bin/env python3
"""Builds where Jogo, Hanami and Dagon are to be found (docs/DISASTERS.md): templates as those of gen_lairs.py.
Run: python3 -B tools/gen_disaster_lairs.py [NAME ...]

The middle of each is kept clear: they fight over all of it, and so does whoever fights them. Feet on the ground are at y 0."""
import math
import random
import sys

from gen_lairs import LEAVES, along, filler, joined, light, log, slab, stair, wall
from gen_sanctums import Build


def cedar(b, R, x, z, h, inside, wide=1, y0=0):
    """A tall straight one with its branches high up. {inside}: where a leaf may be."""
    t = range(0, 2) if wide > 1 else range(1)
    for y in range(-1, h):
        for dx in t:
            for dz in t:
                b.set(x + dx, y0 + y, z + dz, log('spruce_log'))
    if wide > 1:
        for dx, dz in ((-1, 0), (2, 1), (0, 2), (1, -1)):
            for y in range(R.randint(1, 2)):
                b.set(x + dx, y0 + y, z + dz, 'spruce_wood[axis=y]')
    top, c = h + 2, (wide - 1) / 2
    low = int(h * 0.45)
    for y in range(low, top + 1):
        k = (y - low) / (top - low)
        r = (3.9 if wide > 1 else 2.7) * (1 - k) ** 0.8 * (0.62 if (y - low) % 3 == 2 else 1) + 0.5
        for dx in range(-5, 7):
            for dz in range(-5, 7):
                px, pz = x + dx, z + dz
                if math.hypot(dx - c, dz - c) > r + R.uniform(-0.45, 0.25) or not inside(px, pz):
                    continue
                if (b.get(px, y0 + y, pz) or 'air') == 'air':
                    b.set(px, y0 + y, pz, 'spruce_leaves' + LEAVES)


# ------------------------------------------------------------------ the road by the lake (season 1, episode 7; chapters 14 and 15)
def lakeside_road():
    """Where he stopped the car of somebody he had better left alone. The road along x (z -5..5), a lay-by down to the guard rail at z 11,
    the bank, and the lake from z 17; behind it, from z -9, the mountain with its cedars."""
    b, R = Build(), random.Random(714)
    fill = filler(b)
    X, N, S = 32, -28, 32
    inside = lambda x, z: -X <= x <= X and N <= z <= S
    EARTH = lambda: R.choices(['grass_block[snowy=false]', 'podzol[snowy=false]', 'coarse_dirt', 'moss_block'], [12, 5, 2, 2])[0]
    ASPHALT = lambda: R.choices(['gray_concrete', 'cyan_terracotta', 'gray_concrete_powder'], [40, 2, 2])[0]
    fill(-X, -9, N, X, -2, S, 'stone'), fill(-X, 0, N, X, 26, S, 'air')

    def up(x, z):
        """How high the mountain is there."""
        if z > -10:
            return 0
        return max(0, round((-10 - z) * 0.55 + 1.3 * math.sin(x * 0.21) + 0.9 * math.sin(x * 0.53 + z * 0.3)))
    for x in range(-X, X + 1):
        for z in range(N, S + 1):
            if z <= -10:
                h = up(x, z)
                for y in range(-1, h):
                    b.set(x, y, z, EARTH() if y == h - 1 else R.choice(['stone', 'dirt', 'andesite']) if z < -12 else 'stone')
                if h == 0:
                    b.set(x, -1, z, EARTH())
                if h and R.random() < 0.28:
                    b.set(x, h, z, R.choice(['fern', 'fern', 'short_grass', 'bush']))
            elif z <= 11:
                # The road and the lay-by.
                m = ASPHALT()
                if z in (-7, 5) and R.random() < 0.95 or z == -1 and x % 7 < 4:
                    m = 'white_concrete' if R.random() < 0.85 else 'light_gray_concrete'
                if z in (-9, -8):
                    m = R.choice(['gravel', 'coarse_dirt', 'andesite'])
                b.set(x, -1, z, m)
            elif z <= 17:
                y = -(z - 11)
                fill(x, y, z, x, -1, z, 'air')
                b.set(x, y - 1 if y < -1 else -2, z, R.choice(['gravel', 'coarse_dirt', 'grass_block[snowy=false]', 'stone']) if z < 16 else R.choice(['sand', 'gravel']))
                if y > -4 and R.random() < 0.4:
                    b.set(x, y if y < -1 else -1, z, 'short_grass' if z < 14 else 'air')
            else:
                deep = min(3, 1 + (z - 18) // 3)
                fill(x, -4, z, x, -1, z, 'air')
                fill(x, -4 - deep, z, x, -5, z, 'water[level=0]')
                b.set(x, -5 - deep, z, R.choice(['gravel', 'sand', 'clay']))
                # (A rim: whatever the land does there, the lake stays where it is.)
                if abs(x) == X or z == S:
                    fill(x, -9, z, x, -4, z, 'stone'), b.set(x, -3, z, R.choice(['gravel', 'moss_block', 'coarse_dirt']))
    # The rail: posts, and the band along them; a piece of it torn away.
    for x in range(-X, X + 1):
        if -5 <= x <= 1:
            continue
        b.set(x, 0, 11, wall('andesite') if x % 4 == 0 else along('iron_bars', 'x'))
        b.set(x, 1, 11, slab('smooth_stone') if x % 4 == 0 else 'air')
    b.set(-6, 0, 12, slab('smooth_stone')), b.set(2, -1, 13, along('iron_bars', 'x')), b.set(-2, -2, 14, along('iron_bars', 'z'))
    # What holds the mountain back from the road.
    for x in range(-X, X + 1):
        for y in range(0, max(1, min(3, up(x, -12)))):
            b.set(x, y, -10, R.choice(['stone_bricks', 'stone_bricks', 'mossy_stone_bricks', 'cracked_stone_bricks']))
    # Lamps: one of them out.
    for i, x in enumerate((-26, -8, 10, 27)):
        fill(x, 0, -8, x, 5, -8, wall('polished_deepslate'))
        b.set(x, 6, -8, 'polished_deepslate'), b.set(x, 6, -7, along('iron_bars', 'z'))
        b.set(x, 6, -6, 'waxed_copper_bulb[lit=%s,powered=false]' % ('false' if i == 2 else 'true'))
    # The car, where it was left: both doors open.
    cx, cz = 20, -4
    for x in range(cx - 3, cx + 4):
        for z in range(cz - 1, cz + 2):
            b.set(x, 0, z, 'black_concrete')
    for x in (cx - 2, cx + 2):
        for z in (cz - 1, cz + 1):
            b.set(x, 0, z, 'coal_block')
    for x in range(cx - 1, cx + 3):
        for z in range(cz - 1, cz + 2):
            b.set(x, 1, z, 'gray_stained_glass' if z != cz or x in (cx - 1, cx + 2) else 'black_concrete')
            b.set(x, 2, z, slab('polished_blackstone'))
    b.set(cx - 3, 0, cz - 1, 'ochre_froglight[axis=y]'), b.set(cx - 3, 0, cz + 1, 'ochre_froglight[axis=y]')
    b.set(cx, 0, cz + 2, 'iron_trapdoor[facing=west,half=bottom,open=true,powered=false,waterlogged=false]')
    # Where he came down on the road: a hole, still hot.
    for x in range(-17, -7):
        for z in range(-4, 6):
            d = math.hypot(x + 12, z - 1) + R.uniform(-0.5, 0.5)
            if d < 4.3:
                b.set(x, -1, z, 'magma_block' if d < 1.4 else R.choice(['blackstone', 'basalt[axis=y]', 'cracked_polished_blackstone_bricks']) if d < 3 else R.choice(['cobbled_deepslate', 'gray_concrete_powder', 'blackstone']))
                if 2.8 < d < 4 and R.random() < 0.35:
                    b.set(x, 0, z, slab(R.choice(['cobbled_deepslate', 'blackstone'])))
    # Cedars up the mountain; two by the water.
    spots = [(-29, -14), (-22, -17), (-27, -23), (-15, -14), (-17, -24), (-8, -18), (-2, -24), (1, -15), (8, -20), (14, -14), (16, -24), (22, -18), (28, -14), (29, -24)]
    for x, z in spots:
        cedar(b, R, x, z, R.randint(11, 15), inside, 1, up(x, z))
    for x, z in ((-28, 14), (29, 14)):
        cedar(b, R, x, z, 10, inside, 1, -3)
    # The moon is in the lake: and reeds.
    for x in range(-X, X + 1):
        if R.random() < 0.12 and b.get(x, -4, 18) == 'air':
            b.set(x, -4, 18, 'lily_pad')
    for x in (-20, 0, 18):
        b.set(x, 3, 4, light(7))
    lo = b.save('lakeside_road')
    print('heart', [-lo[0], -lo[1], -lo[2]])


# ------------------------------------------------------------------ the wood behind Jujutsu High (season 1, episodes 18 to 20; chapters 46 to 53)
def jujutsu_forest():
    """The river (z 7..13, knee deep) through the school's old cedars; a torii and its steps at the back (z -22); what has come up through the ground."""
    b, R = Build(), random.Random(1119)
    fill = filler(b)
    X, N, S = 31, -29, 29
    inside = lambda x, z: -X <= x <= X and N <= z <= S
    EARTH = lambda: R.choices(['grass_block[snowy=false]', 'moss_block', 'podzol[snowy=false]', 'rooted_dirt'], [12, 6, 4, 1])[0]
    fill(-X, -6, N, X, -2, S, 'dirt'), fill(-X, -1, N, X, -1, S, EARTH), fill(-X, 0, N, X, 30, S, 'air')
    river = lambda x: 10 + 2.2 * math.sin(x * 0.13)
    path = lambda z: 1.5 * math.sin(z * 0.2)
    for x in range(-X, X + 1):
        for z in range(N, S + 1):
            d = abs(z - river(x))
            if d < 3.6:
                b.set(x, -1, z, 'water[level=0]')
                b.set(x, -2, z, R.choice(['gravel', 'gravel', 'sand', 'stone', 'mossy_cobblestone']))
                if d > 2.5 and R.random() < 0.35 or R.random() < 0.03 or abs(x) == X:
                    b.set(x, -1, z, R.choice(['stone', 'mossy_cobblestone', 'andesite']))
            elif d < 5 and R.random() < 0.6:
                b.set(x, -1, z, R.choice(['gravel', 'stone', 'mossy_cobblestone', 'coarse_dirt']))
            elif abs(x - path(z)) < 1.8 and z < 6:
                b.set(x, -1, z, R.choice(['gravel', 'stone_bricks', 'mossy_stone_bricks', 'coarse_dirt']))
            elif R.random() < 0.2 and math.hypot(x, z) > 7:
                b.set(x, 0, z, R.choices(['fern', 'short_grass', 'moss_carpet', 'bush', 'oxeye_daisy', 'pink_tulip'], [7, 6, 6, 2, 1, 1])[0])
    # A bridge over it, as the paths up there have.
    for z in range(4, 18):
        k = min(z - 4, 17 - z)
        for x in (-1, 0, 1, 2):
            if k == 0:
                b.set(x, 0, z, stair('spruce', 'south' if z == 4 else 'north'))
            else:
                b.set(x, 0, z, 'spruce_planks')
        for x in (-2, 3):
            b.set(x, 0, z, 'spruce_planks') if k else None
            b.set(x, 1 if k else 0, z, joined('spruce_fence', 'north', 'south'))
    # The torii, and what goes up to where there is nothing any more.
    tz = -22
    for x in (-4, 4):
        b.set(x, 0, tz, 'polished_blackstone'), fill(x, 1, tz, x, 7, tz, 'red_concrete')
    fill(-5, 5, tz, 5, 5, tz, 'red_concrete'), fill(-6, 8, tz, 6, 8, tz, 'red_concrete'), fill(-7, 9, tz, 7, 9, tz, slab('polished_blackstone'))
    b.set(-7, 9, tz, 'polished_blackstone'), b.set(7, 9, tz, 'polished_blackstone'), fill(0, 6, tz, 0, 7, tz, 'black_concrete')
    for k in range(6):
        fill(-3, 0, tz - 2 - k, 3, k - 1, tz - 2 - k, 'stone_bricks') if k else None
        for x in range(-3, 4):
            b.set(x, k, tz - 2 - k, stair(R.choice(['stone_brick', 'mossy_stone_brick']), 'north'))
        for x in (-4, 4):
            fill(x, 0, tz - 2 - k, x, k + 1, tz - 2 - k, R.choice(['mossy_stone_bricks', 'stone_bricks']))
    for x, z in ((-6, -19), (6, -19), (-4, -8), (5, -8), (-5, 2), (5, 2)):
        b.set(x, 0, z, 'stone_bricks'), b.set(x, 1, z, wall('stone_brick')), b.set(x, 2, z, 'ochre_froglight[axis=y]'), b.set(x, 3, z, slab('stone_brick'))
    # Its roots have been here before you: arches of them, and a ball with the flowers still on.
    def root(x0, z0, x1, z1, h, w):
        n = int(math.hypot(x1 - x0, z1 - z0) * 2.4 + h * 2)
        for i in range(n + 1):
            k = i / n
            x, z, y = x0 + (x1 - x0) * k, z0 + (z1 - z0) * k, h * math.sin(math.pi * k) - 1
            r = w * (1 - 0.45 * k)
            for dx in range(-2, 3):
                for dy in range(-2, 3):
                    for dz in range(-2, 3):
                        p = (round(x) + dx, round(y) + dy, round(z) + dz)
                        if math.sqrt(dx * dx + dy * dy + dz * dz) < r and inside(p[0], p[2]) and p[1] >= -2:
                            b.set(*p, R.choice(['oak_wood[axis=y]', 'oak_wood[axis=x]', 'dark_oak_wood[axis=y]', 'mangrove_roots[waterlogged=false]']))
    root(-26, -8, -15, -16, 5, 1.7), root(24, -12, 14, -19, 6, 1.7), root(-24, 20, -13, 25, 4, 1.5), root(25, 1, 20, 21, 7, 1.9), root(-28, 4, -19, 0, 3.5, 1.4)
    for dx in range(-3, 4):
        for dy in range(-3, 4):
            for dz in range(-3, 4):
                d = math.sqrt(dx * dx + dy * dy + dz * dz)
                if d < 3.1:
                    b.set(22 + dx, 2 + dy, -5 + dz, R.choice(['oak_wood[axis=y]', 'oak_wood[axis=z]', 'dark_oak_wood[axis=x]', 'flowering_azalea_leaves' + LEAVES if d > 2.4 else 'oak_wood[axis=y]']))
    # The cedars. Old ones.
    for x, z in ((-28, -25), (-19, -23), (-10, -27), (11, -27), (20, -25), (28, -22), (-27, -14), (29, -2), (-20, -6), (18, -12), (-30, 2), (-22, 21), (-28, 27), (-11, 20), (10, 21), (19, 26), (28, 24), (-3, 27), (28, 11)):
        cedar(b, R, x, z, R.randint(17, 23), inside, 2)
    for x, z in ((-14, -12), (12, -20), (-15, 27), (24, -28), (14, 18)):
        cedar(b, R, x, z, R.randint(8, 11), inside)
    lo = b.save('jujutsu_forest')
    print('heart', [-lo[0], -lo[1], -lo[2]])


# ------------------------------------------------------------------ Shibuya Station (season 2, episodes 14 and 15; chapters 106 to 111)
def shibuya_station():
    """The hall at the Inokashira Line's gates where he had been eating: z -19..21, x -30..30, 12 high, its glass front to the street at z -20;
    the gates at z 14; puddles, and heaps of what he left."""
    b, R = Build(), random.Random(1031)
    fill = filler(b)
    X, N, S, H = 31, -28, 23, 12
    TILE = lambda: R.choices(['smooth_quartz', 'white_concrete', 'polished_diorite'], [9, 7, 2])[0]
    FLOOR = lambda: R.choices(['polished_diorite', 'smooth_stone', 'polished_andesite', 'diorite'], [14, 5, 2, 1])[0]
    fill(-X, -5, N, X, -2, S, 'stone'), fill(-X, 0, N, X, H + 9, S, 'air')
    # ---- the street in front
    for x in range(-X, X + 1):
        for z in range(N, -20):
            b.set(x, -1, z, 'smooth_stone' if z == -24 else R.choice(['polished_andesite', 'polished_andesite', 'andesite', 'stone_bricks']) if z > -24 else 'white_concrete' if x % 4 < 2 and z > N else 'gray_concrete')
    # ---- the hall
    fill(-X, -1, -20, X, -1, S, FLOOR), fill(-X, 0, -20, X, H, -20, TILE), fill(-X, 0, S, X, H, S, TILE), fill(-X, 0, -20, -X, H, S, TILE), fill(X, 0, -20, X, H, S, TILE)
    fill(-X, H, -20, X, H, S, 'light_gray_concrete'), fill(-X, H + 1, -20, X, H + 2, S, 'gray_concrete')
    # The yellow line for those who can't see it, and the way to walk.
    for x in range(-X + 1, X):
        b.set(x, -1, -15, 'yellow_terracotta')
    for z in range(-19, S):
        b.set(0, -1, z, 'yellow_terracotta')
    # The front: glass between white posts; the doors gone.
    for x in range(-X + 1, X):
        for y in range(0, H - 1):
            m = TILE() if x % 6 == 0 else 'light_gray_concrete' if y == 5 else ('light_blue_stained_glass' if R.random() < 0.9 else 'air')
            if abs(x) < 6 and y < 5 or abs(abs(x) - 18) < 3 and y < 4:
                m = 'air'
            b.set(x, y, -20, m)
    fill(-15, H + 3, -21, 15, H + 6, -21, 'white_concrete')
    sign = {'S': ('.##', '#..', '.#.', '..#', '##.'), 'H': ('#.#', '#.#', '###', '#.#', '#.#'), 'I': ('#', '#', '#', '#', '#'), 'B': ('##.', '#.#', '##.', '#.#', '##.'), 'U': ('#.#', '#.#', '#.#', '#.#', '###'),
            'Y': ('#.#', '#.#', '.#.', '.#.', '.#.'), 'A': ('.#.', '#.#', '###', '#.#', '#.#')}
    fill(-15, H + 2, -21, 15, H + 8, -21, 'white_concrete')
    # (One comes at it along +z: the letters run the other way from x.)
    x = 13
    for c in 'SHIBUYA':
        rows = sign[c]
        for j, row in enumerate(rows):
            for i, q in enumerate(row):
                if q == '#':
                    b.set(x - i, H + 7 - j, -21, 'blue_concrete')
        x -= len(rows[0]) + 1
    # Posts: out of the way, down both sides.
    for x in (-23, 23):
        for z in (-12, -2, 8):
            fill(x, 0, z, x + 1, H - 1, z + 1, TILE), fill(x, 3, z, x + 1, 3, z + 1, 'magenta_concrete')
    # Lights in rows: some of them are not what they were. And what hangs there to tell one the way.
    for z in range(-16, 21, 6):
        for x in range(-27, 28):
            if x % 9 < 6 and x != 0:
                b.set(x, H, z, 'sea_lantern' if R.random() < 0.85 else 'gray_stained_glass')
    for x0, c in ((-16, 'yellow_concrete'), (9, 'magenta_concrete')):
        fill(x0, 8, 2, x0 + 7, 9, 2, 'black_concrete')
        for x in range(x0 + 1, x0 + 7):
            b.set(x, 9 if x % 2 else 8, 1, 'air')
        fill(x0, 9, 2, x0 + 1, 9, 2, c), fill(x0 + 3, 8, 2, x0 + 6, 8, 2, 'white_concrete')
        for x in (x0, x0 + 7):
            b.set(x, 10, 2, 'iron_chain[axis=y,waterlogged=false]'), b.set(x, 11, 2, 'iron_chain[axis=y,waterlogged=false]')
    # The gates, and the office by them.
    for x in range(-20, 21, 3):
        if x in (-2, 1):
            continue
        fill(x, 0, 14, x, 0, 16, 'light_gray_concrete'), b.set(x, 1, 14, slab('smooth_quartz')), b.set(x, 1, 16, slab('smooth_quartz')), b.set(x, 1, 15, 'cyan_carpet')
        if x < 19 and R.random() < 0.7:
            b.set(x + 1, 0, 15, along('iron_bars', 'x'))
    fill(-30, 0, 13, -22, 3, 13, TILE), fill(-28, 1, 13, -24, 2, 13, 'glass'), fill(-22, 0, 13, -22, 3, S - 1, TILE), fill(-22, 0, 17, -22, 2, 18, 'air'), fill(-30, 4, 13, -22, 4, S - 1, 'light_gray_concrete')
    for x in range(23, 30, 2):
        fill(x, 0, S - 1, x + 1, 2, S - 1, 'gray_concrete'), b.set(x, 1, S - 1, 'cyan_stained_glass'), b.set(x + 1, 1, S - 1, 'light_gray_concrete')
    # Posters along the walls.
    for z in range(-14, 11, 8):
        for s, face in ((-X, 1), (X, -1)):
            fill(s, 2, z, s, 5, z + 3, R.choice(['light_blue_concrete', 'pink_concrete', 'lime_concrete', 'orange_concrete'])), fill(s, 3, z + 1, s, 4, z + 2, 'white_concrete')
    # The sea he has with him: puddles.
    for px, pz, r in ((-9, -6, 3.6), (8, 3, 4.3), (-14, 7, 2.8), (17, -9, 3.1), (1, -12, 2.2), (20, 8, 2.2)):
        for x in range(-X + 1, X):
            for z in range(-19, S):
                if math.hypot((x - px) * 0.8, z - pz) < r + R.uniform(-0.6, 0.4):
                    b.set(x, -1, z, 'water[level=0]'), b.set(x, -2, z, R.choice(['prismarine', 'smooth_stone', 'andesite']))
    # And whom he had for his dinner.
    for hx, hz, r, h in ((-26, -14, 4.2, 4), (26, 12, 4.4, 4), (-27, 3, 3, 2.6), (27, -4, 2.8, 2.4), (13, -17, 2.4, 1.8), (-13, 18, 3, 2.2)):
        for x in range(-X + 1, X):
            for z in range(-19, S):
                d = math.hypot(x - hx, z - hz)
                top = h * (1 - d / r) + R.uniform(-0.3, 0.6)
                for y in range(0, math.ceil(top)):
                    if (b.get(x, y, z) or 'air') == 'air':
                        b.set(x, y, z, R.choice(['bone_block[axis=x]', 'bone_block[axis=z]', 'bone_block[axis=y]', 'bone_block[axis=x]', 'dead_horn_coral_block']))
                if top > 0 and R.random() < 0.18 and (b.get(x, math.ceil(top), z) or 'air') == 'air':
                    b.set(x, math.ceil(top), z, f'skeleton_skull[powered=false,rotation={R.randrange(16)}]')
    for x in (-14, 0, 14):
        for z in (-9, 3):
            b.set(x, 6, z, light(8))
    lo = b.save('shibuya_station')
    print('heart', [-lo[0], -lo[1], -lo[2]])


if __name__ == '__main__':
    for f in (lakeside_road, jujutsu_forest, shibuya_station):
        if len(sys.argv) < 2 or f.__name__ in sys.argv[1:]:
            f()
