#!/usr/bin/env python3
"""The other five places an item rests in (docs/RESTS.md, rest/Rest.java; Yuji's is gen_rests.py): templates, pedestals, the items as far out as they
are, what comes off them, and how each takes one's sight. Run: python3 -B tools/gen_rest_places.py [--looks]  (--looks: no templates)

A place's own coordinates: y 0 is where feet stand on the ground outside, one comes in along +z, and what it is about is in the middle."""
import json
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

import item_models
from gen_lairs import LEAVES, filler, joined, light, log, slab, stair, wall
from gen_sanctums import Build

RES = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'src/main/resources/assets/jjk')
PEDESTAL = lambda n: f'jjk:sealed_pedestal[look={n}]'
CANDLE = lambda c, n, lit: f'{c}[candles={n},lit={"true" if lit else "false"},waterlogged=false]'


def ground(b, R, X, Z0, Z1, H, top, under='dirt'):
    fill = filler(b)
    fill(-X, -4, Z0, X, -2, Z1, under), fill(-X, 0, Z0, X, H, Z1, 'air'), fill(-X, -1, Z0, X, -1, Z1, top)
    return fill


def weeds(b, R, n, X, Z0, Z1, what, on=('grass_block', 'podzol', 'moss_block', 'coarse_dirt', 'rooted_dirt')):
    for _ in range(n):
        x, z = R.randint(-X, X), R.randint(Z0, Z1)
        if b.get(x, 0, z) == 'air' and b.get(x, -1, z).split('[')[0] in on:
            b.set(x, 0, z, R.choice(what))


def blindfold_rest():
    """A dome came down here, and none of it has arrived: its pieces hang where they stopped, all round what lies in the middle. Nothing gets to that."""
    b, R = Build(), random.Random(77)
    X, Z0, Z1, H = 10, -12, 10, 15
    fill = ground(b, R, X, Z0, Z1, H, lambda: R.choices(['grass_block[snowy=false]', 'calcite', 'sand', 'diorite'], [9, 2, 3, 1])[0])
    WHITE = lambda: R.choices(['smooth_quartz', 'quartz_bricks', 'calcite', 'polished_diorite'], [8, 4, 3, 2])[0]
    for x in range(-X, X + 1):
        for z in range(-9, 10):
            r = math.hypot(x, z)
            if r < 9.4:
                b.set(x, -1, z, WHITE())
            if 5.0 < r < 7.7 and not (abs(x) <= 1 and z < 0):           # Water all round it, and not a ripple.
                b.set(x, -2, z, 'light_blue_concrete' if R.random() < 0.6 else 'packed_ice'), b.set(x, -1, z, 'water[level=0]')
            elif 7.7 <= r < 8.7 and R.random() < 0.85:
                b.set(x, -1, z, 'quartz_pillar[axis=y]' if (x * z) % 5 == 0 else WHITE())
            if r < 4.9:
                b.set(x, 0, z, WHITE() if r < 4.2 else 'smooth_quartz')
                b.set(x, -1, z, WHITE())
            if 2.5 < r < 3.3:
                b.set(x, 0, z, 'light_blue_stained_glass'), b.set(x, -1, z, 'sea_lantern')
    b.set(0, 1, 0, PEDESTAL(1))
    for x in (-1, 0, 1):                                                 # The way over, and one step up.
        b.set(x, 0, -5, stair('smooth_quartz', 'south'))
        for z in range(Z0, -9):
            if R.random() < 0.8:
                b.set(x, -1, z, WHITE())
    # Seven pillars round it, each broken off at a height of its own.
    for i in range(7):
        a = math.radians(-90 + 360 / 7 * (i + 0.5))
        x, z, h = round(8.3 * math.cos(a)), round(8.3 * math.sin(a)), (7, 4, 2, 6, 7, 3, 5)[i]
        b.set(x, 0, z, 'chiseled_quartz_block')
        for y in range(1, h):
            b.set(x, y, z, 'quartz_pillar[axis=y]')
        b.set(x, h, z, 'chiseled_quartz_block' if h > 5 else slab('quartz'))
        if h > 5:
            b.set(x, h + 1, z, slab('smooth_quartz'))
    # And the dome itself: falling inward since then.
    for i in range(210):
        u, a = R.random(), R.random() * 2 * math.pi
        el = math.radians(18 + 70 * u)
        k = 7.6 - 3.4 * R.random() ** 2.2
        x, y, z = round(k * math.cos(el) * math.cos(a)), round(3.0 + k * math.sin(el) * 1.15), round(k * math.cos(el) * math.sin(a))
        if y < 4 or math.hypot(x, y - 2, z) < 3.2 or b.get(x, y, z) != 'air' or abs(x) <= 1 and z < -3 and y < 6:
            continue
        b.set(x, y, z, R.choices([WHITE(), slab('smooth_quartz', R.choice(('top', 'bottom'))), stair('quartz', R.choice(('north', 'south', 'east', 'west')), R.choice(('top', 'bottom'))), 'light_blue_stained_glass', 'tinted_glass'], [5, 5, 5, 2, 0.4])[0])
    for x, z, n in ((-3, 2, 2), (3, 2, 3), (2, -3, 1)):
        b.set(x, 1, z, CANDLE('light_blue_candle', n, False))
    weeds(b, R, 60, X, Z0, Z1, ['short_grass', 'short_grass', 'azure_bluet', 'white_tulip', 'lily_of_the_valley'])
    b.set(0, 8, 0, light(10)), b.set(0, 4, -4, light(8)), b.set(0, 3, -10, light(6))
    return b.save('blindfold_rest')


def ring_rest():
    """A bend in a road that goes nowhere at either end. Something went through the rail here, a long time ago; and behind the gap somebody has never stopped bringing flowers."""
    b, R = Build(), random.Random(31)
    X, Z0, Z1, H = 10, -12, 10, 13
    fill = ground(b, R, X, Z0, Z1, H, lambda: R.choices(['grass_block[snowy=false]', 'moss_block', 'podzol[snowy=false]', 'coarse_dirt'], [10, 4, 2, 1])[0])
    # The road.
    for x in range(-X, X + 1):
        for z in range(-11, -5):
            if R.random() < 0.96 - 0.5 * max(0, abs(x) - 7) / 3:
                b.set(x, -1, z, R.choices(['gray_concrete', 'cyan_terracotta', 'cobbled_deepslate', 'gray_concrete_powder'], [20, 3, 2, 1])[0])
            if z == -8 and x % 4 < 2:
                b.set(x, -1, z, 'yellow_concrete' if R.random() < 0.8 else 'yellow_terracotta')
        b.set(x, -1, -5, 'polished_andesite' if R.random() < 0.85 else 'andesite')
    for i in range(22):                                                  # Two tracks, over it, off it, and as far as here.
        x, z = -9 + i * 0.47, -10.4 + i * 0.36
        for o in (0, 1.9):
            p = (round(x + o * 0.3), -1, round(z + o))
            if p[2] < -5:
                b.set(*p, 'black_concrete')
            elif b.get(*p) and p[2] < -2:
                b.set(*p, 'coarse_dirt')
    # The rail, and the hole in it.
    for x in range(-X, X + 1):
        if x < -3 or x > 3:
            b.set(x, 0, -4, wall('andesite') if x % 3 == 0 else 'air')
            b.set(x, 1, -4, 'light_gray_concrete' if x % 3 else 'white_concrete')
    for x, y, z, m in ((-3, 1, -3, 'light_gray_concrete'), (-3, 0, -2, 'light_gray_concrete'), (3, 0, -3, 'light_gray_concrete'), (4, 0, -2, slab('smooth_stone')), (-4, 0, -2, slab('andesite'))):
        b.set(x, y, z, m)
    # A lamp that still burns for it, and one that doesn't.
    for x, h, lit in ((-6, 7, True), (7, 4, False)):
        b.set(x, 0, -5, 'polished_deepslate')
        for y in range(1, h):
            b.set(x, y, -5, wall('polished_deepslate'))
        if lit:
            for i in range(3):
                b.set(x + i, h, -5 + (i > 1), 'iron_chain[axis=x,waterlogged=false]' if i < 2 else 'polished_deepslate')
            b.set(x + 2, h - 1, -4, 'pearlescent_froglight[axis=y]'), b.set(x, h, -5, 'polished_deepslate')
    # Where it is kept: a round bed of flowers, a path of flat stones, candles for every year.
    for x in range(-6, 7):
        for z in range(-4, 9):
            r = math.hypot(x, z)
            if r < 1.6:
                b.set(x, -1, z, R.choice(['polished_blackstone', 'deepslate_tiles']))
            elif r < 4.3:
                b.set(x, -1, z, 'moss_block' if R.random() < 0.7 else 'podzol[snowy=false]')
            elif r < 5.4 and z > -3:
                b.set(x, -1, z, 'rooted_dirt' if R.random() < 0.3 else 'grass_block[snowy=false]')
                if R.random() < 0.75:
                    b.set(x, 0, z, R.choices(['white_tulip', 'lily_of_the_valley', 'wither_rose', 'pink_tulip', 'azure_bluet', 'poppy'], [6, 6, 4, 4, 3, 1])[0])
    for z in range(-5, -1):
        b.set(0, -1, z, 'deepslate_tiles' if z % 2 else 'moss_block')
    b.set(0, 0, 0, PEDESTAL(2))
    for i in range(11):
        a = math.radians(28 + i * 32)
        x, z = round(2.5 * math.cos(a)), round(2.5 * math.sin(a))
        if b.get(x, 0, z) == 'air' and z > -2:
            b.set(x, 0, z, CANDLE(R.choice(('candle', 'white_candle', 'pink_candle')), R.randint(1, 4), i % 3 == 0))
    # A bench for two. One half of it is gone.
    b.set(-5, 0, 1, stair('spruce', 'west')), b.set(-5, 0, 2, stair('spruce', 'west')), b.set(-5, 0, 3, slab('spruce')), b.set(-6, 0, 3, 'coarse_dirt')
    # The tree it stopped at: split down the middle, in flower on one side only.
    for y in range(0, 7):
        b.set(1, y, 7, 'cherry_wood[axis=y]')
        if y < 3:
            b.set(2, y, 7, 'cherry_wood[axis=y]' if y != 1 else 'stripped_cherry_wood[axis=y]')
    for i in range(1, 5):
        b.set(1 - i, 6 + i // 2, 7 - i // 3, 'cherry_wood[axis=x]'), b.set(1 + i, 5 + i // 2, 7, 'cherry_wood[axis=x]' if i < 4 else 'air')
    for x in range(-7, 2):
        for y in range(6, 12):
            for z in range(3, 11):
                d = math.hypot((x + 2.6) / 1.25, (y - 8.6) * 1.35, z - 6.4)
                if d < 3.4 - 0.9 * R.random() and b.get(x, y, z) == 'air':
                    b.set(x, y, z, 'cherry_leaves' + LEAVES)
    b.set(1, 0, 6, 'pale_hanging_moss[tip=true]') if False else None
    for _ in range(26):
        x, z = R.randint(-6, 5), R.randint(-3, 9)
        if b.get(x, 0, z) == 'air' and b.get(x, -1, z).split('[')[0] in ('grass_block', 'moss_block', 'podzol') and math.hypot(x, z) > 1.5:
            b.set(x, 0, z, f'pink_petals[facing={R.choice(("north", "south", "east", "west"))},flower_amount={R.randint(1, 4)}]')
    weeds(b, R, 70, X, Z0, Z1, ['short_grass', 'short_grass', 'fern', 'white_tulip', 'lily_of_the_valley'])
    b.set(0, 5, 0, light(9)), b.set(0, 3, -6, light(7))
    return b.save('ring_rest')


def ticket_rest():
    """The end of a platform with a gate nobody has come through since, and along the back of it, for some reason, machines: every one of them still
    running, every one of them one short of it."""
    b, R = Build(), random.Random(777)
    X, Z0, Z1, H = 10, -12, 10, 12
    fill = ground(b, R, X, Z0, Z1, H, lambda: R.choices(['grass_block[snowy=false]', 'gravel', 'coarse_dirt', 'andesite'], [8, 3, 3, 1])[0])
    TILE = lambda x, z: ('polished_diorite' if (x + z) % 2 else 'smooth_stone') if R.random() < 0.93 else R.choice(['diorite', 'andesite', 'cobblestone'])
    for x in range(-8, 9):
        for z in range(-6, 9):
            if abs(x) == 8 and R.random() < 0.3:
                continue
            b.set(x, -1, z, 'stone_bricks'), b.set(x, 0, z, TILE(x, z))
    for x in range(-8, 9):                                               # What one isn't to step over while a train comes in.
        b.set(x, 0, -4, 'yellow_concrete' if R.random() < 0.9 else 'yellow_terracotta')
        b.set(x, 0, -6, slab('smooth_stone', 'bottom') if abs(x) < 3 else 'smooth_stone')
    for z in range(-5, 2):
        b.set(0, 0, z, 'yellow_concrete' if z != -4 else 'yellow_glazed_terracotta[facing=north]')
    # Rails, along the front; they stop.
    for x in range(-X, X + 1):
        for z in (-10, -9, -8):
            b.set(x, -1, z, 'gravel' if x % 3 else 'dark_oak_planks')
        if -X <= x < 7 and abs(x) > 1:
            b.set(x, 0, -9, 'rail[shape=east_west,waterlogged=false]')
    b.set(8, 0, -9, 'red_concrete'), b.set(8, 1, -9, slab('smooth_stone')), b.set(7, 0, -9, 'rail[shape=east_west,waterlogged=false]')
    for x in (-1, 0, 1):
        for z in (-8, -7, -9, -10):
            b.set(x, -1, z, 'spruce_planks')
    b.set(0, 1, 0, PEDESTAL(3))
    for x in range(-3, 4):                                               # A plate of brass under it, and lamps let into the floor.
        for z in range(-3, 4):
            r = max(abs(x), abs(z))
            if r == 1 or r == 0:
                b.set(x, 0, z, 'waxed_cut_copper')
            elif r == 3 and (x + z) % 2 == 0:
                b.set(x, 0, z, R.choice(['ochre_froglight[axis=y]', 'verdant_froglight[axis=y]']))
    # The gate: two of its three ways still have their arms.
    for x in (-5, -3, 3, 5):
        b.set(x, 1, -3, 'iron_block'), b.set(x, 2, -3, slab('smooth_stone')), b.set(x, 1, -2, 'light_gray_concrete'), b.set(x, 2, -2, 'green_carpet' if x > 0 else 'red_carpet')
    b.set(-4, 1, -2, joined('iron_bars', 'east', 'west')), b.set(4, 1, -2, 'air')
    # The board over the way in, on two posts, with a clock that has stopped.
    for x in (-6, 6):
        for y in range(1, 6):
            b.set(x, y, -5, wall('polished_deepslate'))
    for x in range(-6, 7):
        if x != 4:
            b.set(x, 6, -5, 'black_concrete' if abs(x) < 6 else 'polished_deepslate')
            b.set(x, 7, -5, slab('smooth_stone'))
    for x in (-4, -3, -1, 0, 2):
        b.set(x, 6, -5, 'ochre_froglight[axis=z]' if x != 2 else 'redstone_lamp[lit=false]')
    b.set(4, 5, -5, 'iron_chain[axis=y,waterlogged=false]')
    # The machines. Three windows each: the same, the same, and not.
    G, GOLD, RED = 'lime_stained_glass', 'ochre_froglight[axis=z]', 'red_concrete'
    for i, x0 in enumerate((-7, -4, 2, 5)):
        for x in range(x0, x0 + 3):
            b.set(x, 1, 7, 'black_concrete'), b.set(x, 2, 7, 'gold_block' if x == x0 + 1 else 'red_concrete')
            b.set(x, 3, 7, ('verdant_froglight[axis=z]', 'verdant_froglight[axis=z]', 'magma_block')[x - x0] if i != 2 else ('verdant_froglight[axis=z]', 'black_stained_glass', 'black_stained_glass')[x - x0])
            b.set(x, 4, 7, R.choice((GOLD, 'yellow_stained_glass', 'orange_stained_glass'))), b.set(x, 5, 7, RED if x != x0 + 1 else GOLD)
            b.set(x, 1, 8, 'black_concrete'), b.set(x, 2, 8, 'black_concrete'), b.set(x, 3, 8, 'black_concrete'), b.set(x, 4, 8, 'black_concrete')
        b.set(x0 + 1, 1, 5, stair('dark_oak', 'north')) if i != 3 else b.set(x0, 1, 4, stair('dark_oak', 'east', 'top'))
        b.set(x0 + 2, 2, 6, 'lever[face=wall,facing=north,powered=false]')
    for y in range(1, 6):
        b.set(-1, y, 8, 'stone_bricks' if y < 4 else 'cracked_stone_bricks'), b.set(0, y, 8, 'cracked_stone_bricks' if y < 3 else 'air'), b.set(1, y, 8, 'stone_bricks' if y < 5 else 'air')
    for x, z, m in ((-7, 2, 'sunflower'), (7, 1, None), (6, 2, None), (-2, 4, None), (3, 4, None), (-6, 0, None)):
        if m is None:
            b.set(x, 1, z, R.choice(['white_carpet', 'light_gray_carpet', slab('smooth_stone')]))
    b.set(-7, 1, 3, 'barrel[facing=up,open=true]'), b.set(7, 1, 3, stair('birch', 'east')), b.set(7, 1, 4, stair('birch', 'east'))
    weeds(b, R, 60, X, Z0, Z1, ['short_grass', 'dead_bush', 'fern', slab('cobblestone')])
    b.set(0, 5, 1, light(8)), b.set(0, 3, -9, light(6))
    return b.save('ticket_rest')


def comb_rest():
    """A place to eat, twelve seats, no walls to speak of any more. Whatever went through it went through all of it, in one line, and the edges are still black."""
    b, R = Build(), random.Random(880)
    X, Z0, Z1, H = 10, -12, 11, 12
    fill = ground(b, R, X, Z0, Z1, H, lambda: R.choices(['grass_block[snowy=false]', 'coarse_dirt', 'gravel', 'podzol[snowy=false]'], [8, 4, 2, 2])[0])
    for x in range(-7, 8):
        for z in range(-5, 9):
            b.set(x, -1, z, 'stone_bricks'), b.set(x, 0, z, 'black_concrete' if (x + z) % 2 else 'white_concrete' if R.random() < 0.9 else 'white_terracotta')
    for x in (-1, 0, 1):
        b.set(x, 0, -6, stair('stone_brick', 'south'))
        for z in range(Z0, -6):
            b.set(x, -1, z, R.choice(['gravel', 'polished_andesite', 'coarse_dirt', 'andesite']))
    BRICK = lambda: R.choices(['bricks', 'mud_bricks', 'granite'], [9, 1, 1])[0]
    for x in range(-7, 8):                                               # The back wall, and a chimney that is all that stands whole.
        for y in range(1, (6, 6, 7, 6, 6, 5, 6, 6, 6, 5, 6, 4, 3, 3, 2)[x + 7]):
            b.set(x, y, 8, BRICK())
    for z in range(-5, 8):
        for x, h in ((-7, (1, 2, 2, 1, 0, 1, 2, 3, 3, 4, 4, 5, 5)[z + 5]), (7, (2, 1, 0, 0, 1, 1, 2, 1, 0, 1, 1, 2, 2)[z + 5])):
            for y in range(1, 1 + h):
                b.set(x, y, z, BRICK())
    for y in range(1, 11):
        b.set(-6, y, 7, 'bricks'), b.set(-5, y, 7, 'bricks')
        b.set(-6, y, 8, 'bricks'), b.set(-5, y, 8, 'bricks')
    b.set(-6, 11, 7, 'campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]')
    # The line: round, straight, from the front of it out through the back.
    for x in range(-4, 6):
        for y in range(0, 8):
            for z in range(1, Z1 + 1):
                cx, cy = 1 + 0.10 * z, 2.9
                d = math.hypot(x - cx, y - cy)
                if b.get(x, y, z) is None:
                    continue
                if d < 2.35 and y > 0 and z > 3:
                    b.set(x, y, z, 'air')
                elif d < 3.5 and z == 8 and b.get(x, y, z) != 'air':
                    b.set(x, y, z, R.choice(['blackstone', 'magma_block', 'basalt[axis=z]', 'blackstone']))
    for z in range(-5, Z1 + 1):
        for x in range(-4, 6):
            d = abs(x - (1 + 0.10 * z))
            if z > 3 and d < 1.9 and b.get(x, 0 if z < 9 else -1, z) is not None:
                b.set(x, 0 if z < 9 else -1, z, R.choices(['blackstone', 'magma_block', 'basalt[axis=z]', 'coal_block'], [5, 2, 4, 1])[0])
    b.set(0, 1, 0, PEDESTAL(4))
    for x in range(-2, 3):
        for z in range(-2, 3):
            if max(abs(x), abs(z)) <= 1:
                b.set(x, 0, z, 'polished_blackstone_bricks' if (x + z) % 2 else 'cracked_polished_blackstone_bricks')
    # The counter down the left, its stools; pots that have boiled dry; the cloth over the way in.
    for z in range(-3, 6):
        b.set(-5, 1, z, 'barrel[facing=east,open=false]' if z % 3 == 0 else 'stripped_dark_oak_log[axis=y]')
        b.set(-5, 2, z, slab('polished_blackstone') if z not in (0, 3) else slab('dark_oak'))
        if z % 2 and z < 5:
            b.set(-3, 1, z, 'dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]'), b.set(-3, 2, z, 'red_carpet') if z != 1 else b.set(-3, 2, z, 'air')
    b.set(-6, 1, 6, 'smoker[facing=north,lit=false]'), b.set(-6, 1, 5, 'furnace[facing=east,lit=false]'), b.set(-6, 1, 4, 'cauldron'), b.set(-6, 2, 5, 'iron_trapdoor[facing=north,half=bottom,open=false,powered=false,waterlogged=false]')
    b.set(-6, 1, 3, 'smooth_stone'), b.set(-6, 1, 2, 'cauldron'), b.set(-6, 1, 0, 'barrel[facing=up,open=false]'), b.set(-6, 1, -1, 'barrel[facing=up,open=true]'), b.set(-6, 2, 0, 'decorated_pot[cracked=false,facing=north,waterlogged=false]')
    b.set(-5, 3, -2, CANDLE('red_candle', 2, True)), b.set(-5, 3, 2, CANDLE('red_candle', 1, False))
    b.set(-5, 3, 4, 'cake[bites=3]')
    for x in (-4, 4):
        for y in range(1, 6):
            b.set(x, y, -5, log('stripped_dark_oak_log'))
    for x in range(-5, 6):
        b.set(x, 6, -5, log('stripped_dark_oak_log', 'x')), b.set(x, 7, -5, slab('dark_oak')) if x != 2 else None
        if abs(x) < 4:
            b.set(x, 5, -5, 'red_wool' if x not in (0, 3) else 'white_wool' if x == 0 else 'air')
            if x in (-3, -2, 2):
                b.set(x, 4, -5, 'red_wool')
    b.set(-4, 4, -6, 'lantern[hanging=false,waterlogged=false]') if False else None
    b.set(5, 5, -5, 'lantern[hanging=true,waterlogged=false]'), b.set(-5, 5, -5, 'lantern[hanging=true,waterlogged=false]')
    # A table on the other side, laid for one; another on its back.
    b.set(5, 1, -2, 'dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]'), b.set(5, 2, -2, 'dark_oak_pressure_plate[powered=false]'), b.set(5, 1, -3, stair('dark_oak', 'north')), b.set(5, 1, -1, stair('dark_oak', 'south'))
    b.set(5, 1, 2, 'dark_oak_trapdoor[facing=west,half=bottom,open=true,powered=false,waterlogged=false]'), b.set(6, 1, 3, stair('dark_oak', 'east', 'top'))
    for x, z, m in ((4, 7, slab('brick')), (5, 7, 'bricks'), (6, 6, slab('brick')), (-2, 7, slab('brick')), (5, 9, 'cobbled_deepslate'), (-3, 10, 'bricks')):
        b.set(x, 1 if z < 9 else 0, z, m)
    weeds(b, R, 60, X, Z0, Z1, ['short_grass', 'dead_bush', 'fern', slab('brick')])
    b.set(0, 5, 0, light(9)), b.set(0, 3, -8, light(6))
    return b.save('comb_rest')


def sword_rest():
    """A grove, and a circle raked into the sand in the middle of it. Inside that circle and as far as a blade goes past it everything that
    grew is cut: all of it at the one height, all of it at once."""
    b, R = Build(), random.Random(313)
    X, Z0, Z1, H = 11, -12, 11, 14
    fill = ground(b, R, X, Z0, Z1, H, lambda: R.choices(['grass_block[snowy=false]', 'podzol[snowy=false]', 'moss_block', 'coarse_dirt'], [8, 6, 3, 1])[0])
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            r = math.hypot(x, z)
            if r < 5.6:                                                  # Ring in ring, as from a stone into water.
                b.set(x, -1, z, 'andesite' if r < 1.5 else 'smooth_sandstone' if int(r + 0.35) % 2 else 'sand')
                b.set(x, -2, z, 'sandstone')
            elif r < 6.6:
                b.set(x, -1, z, 'light_blue_terracotta' if (x + z) % 3 == 0 else 'polished_andesite')
    for z in range(Z0, -5):
        for x in (-1, 0, 1):
            if R.random() < 0.8:
                b.set(x, -1, z, 'stone' if (x + z) % 2 else 'polished_andesite')
    b.set(0, 0, 0, PEDESTAL(5))
    # Bamboo: whole from there on; here, knee high.
    for x in range(-X, X + 1):
        for z in range(Z0, Z1 + 1):
            r = math.hypot(x, z)
            if r < 7.1 or abs(x) <= 2 and z < 0 or b.get(x, -1, z).split('[')[0] not in ('grass_block', 'podzol', 'moss_block', 'coarse_dirt') or R.random() > 0.42:
                continue
            h = 2 if r < 9.4 else R.randint(8, 13)
            for y in range(h):
                leaf = 'none' if h == 2 or y < h - 4 else 'small' if y < h - 2 else 'large'
                b.set(x, y, z, f'bamboo[age=1,leaves={leaf},stage=0]')
    for x0, z0, n, ax in ((-9, -3, 4, 'x'), (5, 6, 3, 'x'), (7, -5, 4, 'z'), (-7, 5, 3, 'z'), (3, 8, 3, 'x')):  # What came down.
        for i in range(n):
            p = (x0 + (i if ax == 'x' else 0), z0 + (i if ax == 'z' else 0))
            if math.hypot(*p) > 6.6 and abs(p[0]) < X and abs(p[1]) < X:
                b.set(p[0], 0, p[1], f'bamboo_block[axis={ax}]')
    # A gate of plain wood, and a fence to either side of it, for as far as anybody kept it up.
    for x in (-2, 2):
        for y in range(0, 4):
            b.set(x, y, -8, log('stripped_spruce_log'))
    for x in range(-3, 4):
        b.set(x, 4, -8, log('stripped_spruce_log', 'x')), b.set(x, 5, -8, slab('dark_oak')), b.set(x, 5, -9, stair('dark_oak', 'south')) , b.set(x, 5, -7, stair('dark_oak', 'north'))
    for x in (3, 4, 5, -3, -4):
        b.set(x, 0, -8, 'bamboo_mosaic'), b.set(x, 1, -8, slab('bamboo_mosaic')) if x != 5 else None
    # Who practised here: three posts bound in straw, each cut once; a rack with nothing on it; a lantern.
    for x, z, h, ax in ((-4, 4, 2, 'x'), (4, 4, 1, 'z'), (5, 0, 2, 'x')):
        for y in range(h):
            b.set(x, y, z, 'hay_block[axis=y]')
        b.set(x, h, z, slab('spruce')) if h > 1 else b.set(x + 1, 0, z + 1, f'hay_block[axis={ax}]')
    for z in (-2, -1, 0, 1):
        b.set(-5, 0, z, joined('spruce_fence', 'north', 'south')) if z in (-2, 1) else b.set(-5, 0, z, 'air')
        b.set(-5, 1, z, slab('spruce'))
    for x, z in ((-3, -5), (3, -5)):
        b.set(x, 0, z, 'stone_bricks'), b.set(x, 1, z, wall('stone_brick')), b.set(x, 2, z, 'soul_lantern[hanging=false,waterlogged=false]' if x < 0 else 'lantern[hanging=false,waterlogged=false]'), b.set(x, 3, z, slab('stone_brick'))
    b.set(2, 0, 3, 'mossy_cobblestone'), b.set(3, 0, 3, slab('mossy_cobblestone')), b.set(-2, 0, 4, slab('andesite'))
    for _ in range(60):
        x, z = R.randint(-X, X), R.randint(Z0, Z1)
        if b.get(x, 0, z) == 'air' and b.get(x, -1, z).split('[')[0] in ('grass_block', 'podzol', 'moss_block'):
            b.set(x, 0, z, R.choice(['short_grass', 'fern', 'short_grass', f'leaf_litter[facing=north,segment_amount={R.randint(1, 4)}]']))
    b.set(0, 5, 0, light(9)), b.set(0, 3, -10, light(6))
    return b.save('sword_rest')


# ------------------------------------------------------------------ models out of boxes
class Boxes:
    """A model of plain boxes, each in one of eight tones."""
    def __init__(self, seed, tones):
        self.R, self.tones, self.parts = random.Random(seed), tones, []

    def box(self, x0, y0, z0, x1, y1, z1, tone, turn=None, lit=0):
        u, v = self.R.randint(0, 11), tone * 2
        f = {s: {'uv': [u, v, u + 4, v + 2], 'texture': '#a'} for s in ('north', 'south', 'east', 'west', 'up', 'down')}
        e = {'from': [round(a, 3) for a in (x0, y0, z0)], 'to': [round(a, 3) for a in (x1, y1, z1)], 'faces': f}
        if lit:
            e['light_emission'] = lit
        if turn:
            e['rotation'] = {'origin': list(turn[2]) if len(turn) > 2 else [(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2], 'axis': turn[0], 'angle': turn[1]}
        self.parts.append(e)

    def at(self, x, y, z, wx, h, wz, tone, turn=None, lit=0):
        self.box(x - wx / 2, y, z - wz / 2, x + wx / 2, y + h, z + wz / 2, tone, turn, lit)

    def save(self, name, tex, things=(), look=None):
        """{@code things}: what is there besides (tools/item_models.py), wearing {@code look}."""
        im, R = Image.new('RGB', (16, 16)), random.Random(4)
        for x in range(16):
            for y in range(16):
                k = R.uniform(0.9, 1.08)
                im.putpixel((x, y), tuple(min(255, int(v * k)) for v in self.tones[y // 2]))
        im.save(os.path.join(RES, f'textures/item/sanctum/{tex}.png'))
        t = f'jjk:item/sanctum/{tex}'
        json.dump({'textures': {'a': t, 'particle': t} | ({'v': f'jjk:item/sanctum/v_{look}'} if look else {}), 'elements': self.parts + list(things)}, open(os.path.join(RES, f'models/item/sanctum/{name}.json'), 'w'), separators=(',', ':'))
        json.dump({'model': {'type': 'minecraft:model', 'model': f'jjk:item/sanctum/{name}'}}, open(os.path.join(RES, f'items/{name}.json'), 'w'))


def blindfold():
    """Cloth, round a head that isn't there; and about it, one in the other, the edges of something one doesn't get through."""
    T = [(24, 24, 32), (40, 42, 54), (12, 12, 18), (60, 64, 80), (170, 226, 255), (232, 250, 255), (96, 176, 240), (80, 84, 100)]
    for n in range(4):
        m, R = Boxes(3, T), random.Random(8)
        for k in range(n, 3):                                            # Cubes of light round it: outermost first to go.
            s, w, t = (7.9, 6.8, 5.7)[k], 0.16, (4, 6, 5)[k]
            c = (8, 7.0, 8.4)
            for p in (-1, 1):
                for q in (-1, 1):
                    for ax in range(3):
                        lo, hi = [0, 0, 0], [0, 0, 0]
                        o = [i for i in range(3) if i != ax]
                        lo[ax], hi[ax] = c[ax] - s, c[ax] + s
                        for i, sg in zip(o, (p, q)):
                            lo[i], hi[i] = c[i] + sg * s - w, c[i] + sg * s + w
                        m.box(*lo, *hi, t, lit=12)
        m.save(f'blindfold_{n}', 'rest_blindfold', item_models.blindfold().bake(), 'blindfold')
    m, R = Boxes(5, T), random.Random(2)
    for i in range(9):                                                   # Its edges, in bits.
        x, z, l = R.uniform(3, 13), R.uniform(3, 13), R.uniform(1.6, 4)
        m.box(x - l / 2, 8, z - 0.2, x + l / 2, 8.4, z + 0.2, R.choice((4, 5, 6)), ('y', R.choice((-45, -22.5, 0, 22.5, 45))), 7)
    m.save('blindfold_shed', 'rest_blindfold')


def ring():
    """A ring, far too small for what has hold of it: three fingers out of the stone, closed over it. One lets go at a time."""
    T = [(196, 204, 222), (238, 242, 252), (120, 128, 152), (214, 236, 255), (40, 32, 46), (22, 16, 28), (226, 214, 220), (206, 84, 168)]
    for n in range(4):
        m = Boxes(11, T)
        for k in range(n, 3):
            a = math.radians((-90, 30, 150)[k])
            for i in range(9):                                           # Up out of the cleft, out, and in over the top.
                u = i / 8
                r, y = 4.6 * math.sin(u * math.pi * 0.86) + 0.25, 0.2 + 10.9 * math.sin(u * math.pi * 0.56) + (0 if u < 0.8 else -2.2 * (u - 0.8) * 3)
                m.at(8 + r * math.cos(a), y, 8 + r * math.sin(a), 2 if i < 6 else 1.5, 1.9, 2 if i < 6 else 1.5, 6 if i == 8 else 5 if i in (3, 6) else 4)
        m.save(f'ring_{n}', 'rest_ring', item_models.moved(item_models.ring().bake(), 0.75, (0, -1.6, 0)), 'ring')
    m, R = Boxes(6, [(198, 120, 150), (226, 168, 188), (150, 84, 112), (232, 214, 206), (40, 32, 46), (22, 16, 28), (120, 96, 70), (206, 84, 168)]), random.Random(12)
    for i in range(17):                                                  # Petals, gone brown at the edge.
        x, z = R.gauss(8, 2.6), R.gauss(8, 2.6)
        m.box(x - 0.6, 8 + 0.1 * (i % 4), z - 0.45, x + 0.6, 8.15 + 0.1 * (i % 4), z + 0.45, R.choice((0, 1, 1, 2, 3, 6)), ('y', R.choice((-45, -22.5, 0, 22.5, 45))))
    m.save('ring_shed', 'rest_ring_shed')


def ticket():
    """The card, its silver half scratched off by something; three steel jaws on it. A jaw opens, and there is another seven."""
    T = [(240, 206, 62), (184, 140, 30), (196, 28, 44), (246, 244, 236), (176, 180, 192), (92, 96, 110), (40, 40, 48), (86, 236, 130)]
    for n in range(4):
        m = Boxes(21, T)
        for k in range(n, 3):                                            # The jaws: one each side, one across it.
            x = (2.9, 13.1, 8)[k]
            if k < 2:
                m.at(x, 2.0, 8, 1.9, 8.6, 2.6, 5), m.at(x, 3.0, 8, 2.1, 1.0, 2.8, 4), m.at(x, 8.6, 8, 2.1, 1.0, 2.8, 4), m.at(x, 6.0, 8, 1.1, 0.9, 3.0, 2, lit=12)
            else:
                m.at(8, 11.7, 8, 7.6, 1.8, 2.8, 5), m.at(5.2, 11.9, 8, 1.0, 1.4, 3.0, 4), m.at(10.8, 11.9, 8, 1.0, 1.4, 3.0, 4), m.at(8, 12.1, 8, 1.1, 0.9, 3.1, 2, lit=12)
        m.save(f'ticket_{n}', 'rest_ticket', item_models.moved(item_models.ticket(n), 0.84, (0, -1.5, 0)), f'ticket_{n}')
    m, R = Boxes(7, T), random.Random(3)
    m.box(4, 8, 6.6, 12, 9.4, 8.6, 5, ('y', 22.5)), m.box(5, 9.4, 7, 6, 9.9, 8.2, 4, ('y', 22.5)), m.box(8.6, 9.4, 7.2, 9.6, 9.8, 8.0, 6, ('y', 22.5))
    for i in range(14):
        x, z = R.gauss(8, 3), R.gauss(8, 3)
        m.box(x - 0.35, 8, z - 0.35, x + 0.35, 8.12, z + 0.35, R.choice((0, 3, 3, 4)), ('y', R.choice((-45, 0, 22.5))))
    m.save('ticket_shed', 'rest_ticket')


def comb():
    """It stands on its teeth in what has boiled over and burnt on, black and hard as glass, with the heat still in it. That comes away in pieces."""
    T = [(138, 82, 36), (182, 118, 54), (92, 50, 20), (216, 158, 84), (34, 22, 20), (62, 36, 24), (255, 150, 46), (112, 54, 18)]
    for n in range(4):
        m, R = Boxes(33, T), random.Random(6)
        high = (10.2, 7.4, 4.2, 0)[n]
        for i in range(0 if n == 3 else 46):
            a, u = R.random() * 2 * math.pi, R.random()
            y = high * u ** 1.3
            r = (4.4 - 2.6 * y / 11) * R.uniform(0.55, 1)
            s = R.choice((2, 2, 3)) * (1 - 0.3 * y / 11)
            hot = R.random() < 0.13
            x, z = 8 + 1.45 * r * math.cos(a), 8 + 0.8 * r * math.sin(a)
            m.at(x, max(0, y - s / 2), z, s * (0.7 if hot else 1), s, s * (0.7 if hot else 1), 6 if hot else R.choice((4, 4, 5, 5, 7)), lit=11 if hot else 0)
        m.save(f'comb_{n}', 'rest_comb', item_models.moved(item_models.comb().bake(), by=(0, -3, 0)), 'comb')
    m, R = Boxes(8, T), random.Random(4)
    for i in range(20):
        x, z, s = R.gauss(8, 2.4), R.gauss(8, 2.4), R.uniform(0.5, 1.7)
        m.at(x, 8, z, s, s * 0.7, s, 6 if i % 9 == 4 else R.choice((4, 5, 7)), ('y', R.choice((-45, 0, 22.5))), 8 if i % 9 == 4 else 0)
    m.save('comb_shed', 'rest_comb')


def sword():
    """In the rock as far as the guard, the cord it was tied in by three times round it. It is as long as it ought to be: there is that much to come out."""
    T = [(36, 44, 78), (62, 74, 120), (196, 150, 62), (238, 240, 236), (198, 206, 220), (120, 128, 146), (226, 218, 198), (70, 130, 220)]
    for n in range(4):
        m = Boxes(41, T)
        for k in range(n, 3):                                            # The cord: round the grip, round the guard, and over the rock. Paper on it.
            y, w = ((14.0, 2.6), (10.0, 2.6), (7.3, 5.4))[k]
            for j in range(3 if k < 2 else 2):
                m.at(8, y + 0.62 * j, 8, w + 0.14 * (j % 2), 0.5, w * 0.82 + 0.14 * (j % 2), 6)
            if k < 2:
                m.at(8 + w / 2 + 0.3, y - 1.9, 8, 0.5, 2.6, 0.5, 6)
            for j in range(3):                                           # (folded, zig and zag)
                m.box(8 - w / 2 - 0.15 - 0.3 * (j % 2), y - 1.0 * (j + 1), 7.4 + 0.45 * (j % 2), 8 - w / 2 - 0.3 * (j % 2), y - 1.0 * j + 0.1, 8.6 + 0.45 * (j % 2), 3)
        m.save(f'sword_{n}', 'rest_sword', item_models.moved(item_models.katana('katana_bare', True, long=20).over().bake(), by=(0, -12, 0)), 'katana_bare')
    m = Boxes(9, T)
    for i in range(30):                                                  # Cord, where it dropped, and its paper.
        a = i * 0.52
        r = 2.1 + 0.055 * i
        m.at(8 + r * math.cos(a), 8 + 0.012 * i, 8 + r * math.sin(a), 0.9, 0.55, 0.9, 6)
    m.box(10.5, 8, 6.2, 12.4, 8.2, 7.4, 3, ('y', 22.5)), m.box(11.6, 8, 7.2, 13.4, 8.2, 8.4, 3, ('y', 22.5)), m.box(4.0, 8, 9.2, 5.8, 8.2, 10.4, 3, ('y', -45))
    m.save('sword_shed', 'rest_sword')


# ------------------------------------------------------------------ the pedestals
def pedestals():
    """The same height and hold as Yuji's, each out of what its place is out of: {look: (stone, joints, what is round it, what is stuck to it, the cleft)}"""
    LOOKS = {
        1: dict(name='blindfold', stone=[(226, 226, 230), (212, 214, 222)], joint=0.9, band=[(24, 24, 32), (44, 46, 58)], slip=(20, 20, 28), mark=(60, 64, 82), cleft=[(116, 190, 244), (190, 226, 250)], lit=10),
        2: dict(name='ring', stone=[(70, 70, 76), (88, 86, 88)], joint=0.66, band=[(20, 14, 24), (46, 34, 52)], slip=(214, 150, 176), mark=(150, 84, 112), cleft=[(30, 10, 28), (54, 40, 54)], lit=0),
        3: dict(name='ticket', stone=[(150, 156, 166), (132, 138, 150)], joint=0.78, band=[(238, 196, 44), (40, 40, 46)], slip=(244, 240, 226), mark=(196, 28, 44), cleft=[(60, 200, 110), (36, 60, 48)], lit=9),
        4: dict(name='comb', stone=[(136, 72, 54), (120, 58, 44)], joint=1.35, band=[(40, 38, 42), (66, 62, 66)], slip=(226, 204, 158), mark=(54, 36, 26), cleft=[(232, 110, 30), (50, 30, 26)], lit=9),
        5: dict(name='sword', stone=[(108, 112, 108), (92, 98, 92)], joint=1.0, band=[(226, 216, 188), (182, 168, 134)], slip=(244, 244, 240), mark=(244, 244, 240), cleft=[(30, 34, 40), (64, 70, 74)], lit=0),
    }
    variants = {'look=0': {'model': 'jjk:block/sealed_pedestal'}}
    for look, L in LOOKS.items():
        R = random.Random(90 + look)
        im = Image.new('RGB', (64, 64))
        for x in range(64):
            for y in range(64):
                k = R.uniform(0.9, 1.08)
                if x < 32 and y < 32:
                    bw, bh = (8, 4) if look == 4 else (16, 8) if look != 5 else (32, 32)
                    o = bw // 2 * (y // bh % 2)
                    c = L['stone'][((x + o) // bw + y // bh) % 2]
                    if y % bh == 0 or (x + o) % bw == 0:
                        k *= L['joint']
                    if look == 5:
                        k *= 1 + 0.10 * math.sin(x * 0.5 + 2 * math.sin(y * 0.3)) + (0.12 if (x * 7 + y * 13) % 29 < 3 else 0)
                        if (x + 3 * y) % 41 < 4:
                            c = (86, 110, 70)
                    if look == 3 and 20 < y < 24:
                        c = (52, 54, 62)
                elif x >= 32 and y < 32:
                    c = L['band'][0 if (x + y) % 8 < 5 else 1]
                elif x < 32:
                    c = L['slip'] if R.random() > 0.05 else L['mark']
                else:
                    c = L['cleft'][0 if max(abs(x - 47.5), abs(y - 47.5)) < 8 else 1]
                im.putpixel((x, y), tuple(min(255, int(v * k)) for v in c))
        d = ImageDraw.Draw(im)
        if look in (3, 4):
            for x0 in (1, 9, 17, 25):
                for y in range(35, 61, 3):
                    d.line((x0 + 1, y, x0 + R.randint(3, 5), y), fill=L['mark'])
        im.save(os.path.join(RES, f'textures/block/sealed_pedestal_{L["name"]}.png'))

        def cube(x0, y0, z0, x1, y1, z1, t, turn=None, lit=0):
            dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
            u, v = {'stone': (0, 0), 'rope': (8, 0), 'paper': (0, 8), 'dark': (8, 8)}[t]
            f = {}
            for s, (a, c) in {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}.items():
                f[s] = {'uv': [8, 8, 16, 16] if t == 'dark' else [u, v, u + min(8, max(0.25, a / 2)), v + min(8, max(0.25, c / 2))], 'texture': '#all'}
            e = {'from': [x0, y0, z0], 'to': [x1, y1, z1], 'faces': f}
            if lit:
                e['light_emission'] = lit
            if turn:
                e['rotation'] = {'origin': [(x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2], 'axis': turn[0], 'angle': turn[1]}
            return e
        rim = [cube(1, 12.5, 1, 15, 15, 5, 'stone'), cube(1, 12.5, 11, 15, 15, 15, 'stone'), cube(1, 12.5, 5, 5, 15, 11, 'stone'), cube(11, 12.5, 5, 15, 15, 11, 'stone'),
               cube(5, 12.5, 5, 11, 13.6, 11, 'dark', lit=L['lit'])]
        if look == 1:                                                    # A drum, fluted; black cloth over one shoulder of it, and down.
            P = [cube(1, 0, 1, 15, 2, 15, 'stone'), cube(2, 2, 2, 14, 3.4, 14, 'stone'), cube(3.4, 3.4, 4.6, 12.6, 11.4, 11.4, 'stone'), cube(4.6, 3.4, 3.4, 11.4, 11.4, 12.6, 'stone'), cube(2.4, 11.4, 2.4, 13.6, 12.5, 13.6, 'stone'),
                 cube(3.0, 14.95, 0.8, 5.6, 15.2, 15.2, 'rope'), cube(3.0, 6.5, 0.7, 5.6, 15.1, 0.95, 'rope', ('z', -5.625)), cube(3.0, 9.0, 15.05, 5.6, 15.1, 15.3, 'rope', ('z', 5.625))]
        elif look == 2:                                                  # A kerbstone stood on end, wound about with black hair; petals.
            P = [cube(1.6, 0, 1.2, 14.6, 3, 14.8, 'stone', ('y', 2)) if False else cube(1.6, 0, 1.2, 14.6, 3, 14.8, 'stone'), cube(3, 3, 3.4, 13, 12.5, 12.6, 'stone')]
            P += [cube(3 - o, y, 3.4 - o, 13 + o, y + 0.5, 12.6 + o, 'rope', ('z', t) if t else None) for y, o, t in ((4.2, .35, 0), (5.6, .5, 0), (6.3, .3, 0), (8.0, .45, 0), (9.6, .35, 0), (10.4, .5, 0))]
            P += [cube(x, y0, 2.7, x + 0.45, y1, 3.1, 'rope', ('z', t)) for x, y0, y1, t in ((4.4, 2, 9, 5.625), (6.2, 4, 12, -5.625), (9.6, 1.4, 9.4, 11.25), (11, 5, 12, 0))]
            P += [cube(x, 15, z, x + 1.1, 15.14, z + 0.8, 'paper', ('y', a)) for x, z, a in ((1.8, 2.2, 22.5), (3.2, 11.8, -45), (12.2, 3.0, 0), (12.6, 12.4, 45), (7.4, 1.6, 22.5), (2, 7.4, 0))]
        elif look == 3:                                                  # Half of a ticket gate: steel, hazard tape, a slot, lamps.
            P = [cube(1, 0, 1, 15, 1.6, 15, 'rope'), cube(2, 1.6, 2, 14, 12.5, 14, 'stone'), cube(1.7, 4.4, 1.7, 14.3, 5.2, 14.3, 'rope'), cube(1.7, 10.4, 1.7, 14.3, 11.2, 14.3, 'rope')]
            P += [cube(4.5 + 2.7 * i, 7, 1.8, 6.1 + 2.7 * i, 8.8, 2.1, 'dark', lit=13) for i in range(3)] + [cube(4.5 + 2.7 * i, 7, 13.9, 6.1 + 2.7 * i, 8.8, 14.2, 'dark', lit=13) for i in range(3)]
            P += [cube(1.75, 6.2, 5, 2.0, 9.6, 7.2, 'paper', ('x', 11.25)), cube(14.0, 6.4, 8.4, 14.25, 9.4, 10.4, 'paper', ('x', -5.625)), cube(5, 15, 1.4, 8, 15.1, 3.2, 'paper', ('y', 11.25))]
        elif look == 4:                                                  # A stove of brick with an iron collar; orders, never filled.
            P = [cube(1, 0, 1, 15, 3, 15, 'stone'), cube(2.4, 3, 2.4, 13.6, 11.4, 13.6, 'stone'), cube(2, 11.4, 2, 14, 12.5, 14, 'rope'), cube(5, 4, 2.0, 11, 8.6, 2.5, 'rope'), cube(5.8, 4.8, 1.85, 10.2, 7.8, 2.1, 'dark', lit=11)]
            P += [cube(6.2 + i * 1.2, 4.6, 1.7, 6.6 + i * 1.2, 8, 1.9, 'rope') for i in range(4)]
            P += [cube(13.55, 5.2, 4.2, 13.75, 10.6, 6.0, 'paper', ('x', 5.625)), cube(13.55, 6.4, 7.6, 13.75, 10.8, 9.4, 'paper', ('x', -11.25)), cube(2.25, 5.6, 8, 2.45, 10.4, 9.8, 'paper', ('x', 5.625))]
        else:                                                            # A rock, that somebody has made level on top; rope round it, and folded paper.
            P = [cube(1, 0, 1.6, 15, 5, 14.4, 'stone'), cube(1.8, 0, 1, 14.0, 4, 15, 'stone'), cube(2.2, 5, 2, 14, 9, 13.8, 'stone'), cube(3, 9, 3, 13.2, 12.5, 13, 'stone'), cube(0.6, 0, 9, 4, 2.6, 15.2, 'stone', ('y', 22.5)), cube(11.4, 0, 0.6, 15.4, 3.2, 4.6, 'stone', ('y', -22.5))]
            P += [cube(2.6 - o, y, 2.5 - o, 13.6 + o, y + 0.9, 13.4 + o, 'rope') for y, o in ((9.4, .35), (10.2, .6))]
            P += [cube(x + 0.5 * (j % 2), 9.3 - 1.5 * j, 1.7, x + 1.4 + 0.5 * (j % 2), 10.8 - 1.5 * j, 1.85, 'paper') for x in (4, 7.3, 10.4) for j in range(3)]
            P += [cube(x + 0.5 * (j % 2), 9.3 - 1.5 * j, 14.1, x + 1.4 + 0.5 * (j % 2), 10.8 - 1.5 * j, 14.25, 'paper') for x in (5, 9) for j in range(3)]
        name = f'jjk:block/sealed_pedestal_{L["name"]}'
        json.dump({'textures': {'all': name, 'particle': name}, 'elements': P + rim}, open(os.path.join(RES, f'models/block/sealed_pedestal_{L["name"]}.json'), 'w'), separators=(',', ':'))
        variants[f'look={look}'] = {'model': name}
    json.dump({'variants': variants}, open(os.path.join(RES, 'blockstates/sealed_pedestal.json'), 'w'))


# ------------------------------------------------------------------ what closes in
def darks():
    """As gen_rests.dark, white to be tinted: the middle stays open longest. (The blindfold's is across: it is used the whole width of the screen.)"""
    n = 512
    y, x = (np.mgrid[0:n, 0:n] - n / 2 + 0.5) / (n / 2)
    r, a = np.hypot(x, y), np.arctan2(y, x)
    R = np.random.default_rng(8)
    out = {}
    v = np.abs(y + 0.05 * np.sin(x * 2.1) * np.sign(y))                  # Cloth, turn after turn of it, its weave and its folds.
    turns = np.clip((v - 0.30) / 0.06, 0, 1) * 0.5 + np.clip((v - 0.52) / 0.05, 0, 1) * 0.3 + np.clip((v - 0.74) / 0.04, 0, 1) * 0.2
    out['blindfold'] = np.clip(turns * (1 - 0.05 * ((np.mgrid[0:n, 0:n].sum(0) // 3) % 2)), 0, 1)
    d = np.full((n, n), 9.0)                                             # Fingers, in from every side, and the palm behind them.
    for i in range(13):
        b = 2 * math.pi * i / 13 + R.uniform(-0.14, 0.14)
        tip, w = R.uniform(0.42, 0.62), R.uniform(0.085, 0.12)
        for t in np.linspace(0, 1, 30):
            q = tip + (1.5 - tip) * t
            bb = b + 0.16 * math.sin(t * 3 + i)
            d = np.minimum(d, np.hypot(x - q * math.cos(bb), y - q * math.sin(bb)) - w * (0.35 + 0.65 * min(1, t * 5)) * (1 + 0.16 * math.sin(t * 24)))
    out['ring'] = np.maximum(np.clip(0.5 - d * 40, 0, 1), np.clip((r - 0.82) / 0.3, 0, 1))
    c = 26                                                               # Lamps going out, one after another.
    u = np.floor((x + 1) * c) / c - 1 + 0.5 / c, np.floor((y + 1) * c) / c - 1 + 0.5 / c
    h = R.random((2 * c + 2, 2 * c + 2))[np.floor((y + 1) * c).astype(int), np.floor((x + 1) * c).astype(int)]
    out['ticket'] = np.clip(np.floor(np.clip((np.maximum(np.hypot(*u), 0) - 0.42 + 0.34 * (h - 0.5)) / 0.42, 0, 1) * 4) / 3, 0, 1)
    f = np.zeros((n, n))                                                 # Smoke.
    for o, k in ((7, 1.0), (14, 0.5), (28, 0.26)):
        f += k * np.asarray(Image.fromarray(R.random((o, o)).astype(np.float32)).resize((n, n), Image.BICUBIC))
    out['comb'] = np.clip((r + 0.55 * (f / 1.76 - 0.5) - 0.40) / 0.5, 0, 1) ** 1.2
    s = np.zeros((n, n))                                                 # Cuts: straight across the corners, and what was behind them falls away.
    for i in range(14):
        b = 2 * math.pi * i / 14 + R.uniform(-0.2, 0.2)
        s = np.maximum(s, np.clip((x * math.cos(b) + y * math.sin(b) - R.uniform(0.46, 0.86)) * 46, 0, 1) * R.uniform(0.6, 1))
    out['sword'] = np.maximum(s, np.clip((r - 0.86) / 0.2, 0, 1))
    for key, al in out.items():
        edge = np.maximum(np.abs(x), np.abs(y)) > 0.985 if key != 'blindfold' else np.abs(y) > 0.985
        al = np.where(edge, 1, al)
        Image.fromarray(np.dstack([np.full((n, n, 3), 255), al * 255]).astype(np.uint8)).save(os.path.join(RES, f'textures/gui/rest_dark_{key}.png'), optimize=True)


if __name__ == '__main__':
    blindfold(), ring(), ticket(), comb(), sword(), pedestals(), darks()
    if '--looks' not in sys.argv:
        for make in (blindfold_rest, ring_rest, ticket_rest, comb_rest, sword_rest):
            lo = make()
            print('heart', [-lo[0], -lo[1], -lo[2]])
