#!/usr/bin/env python3
"""Mahito's textures: the flesh palette (client/mahito/Flesh), the soul beast's skin (client/mahito/SoulBeastRenderer) and his
emblem on the select screen. Run: python3 tools/gen_mahito_assets.py [--preview FILE]"""
import math
import os
import random
import sys

from PIL import Image

TEX = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'textures')


def mix(a, b, k):
    return tuple(a[i] + (b[i] - a[i]) * k for i in range(3))


def rgba(c, shade=1.0):
    return tuple(max(0, min(255, round(v * shade))) for v in c) + (255,)


# ------------------------------------------------------------------ flesh: a column per kind, eight shades of each
KINDS = [(168, 74, 78), (112, 34, 44), (206, 128, 122), (84, 22, 58), (232, 224, 208), (22, 12, 16), (222, 206, 160), (132, 28, 44)]


def flesh():
    img = Image.new('RGBA', (8, 8))
    for x, c in enumerate(KINDS):
        for y in range(8):
            k = 0.86 + 0.28 * ((y * 5) % 8) / 7 if x not in (4, 5) else 0.95 + 0.07 * (y % 3) / 2
            img.putpixel((x, y), rgba(c, k))
    img.save(os.path.join(TEX, 'entity', 'flesh.png'))


def soul():
    """A soul knocked loose (client/mahito/LooseSoul): pale, and seen through."""
    img = Image.new('RGBA', (8, 8))
    for x in range(8):
        for y in range(8):
            c = mix((38, 104, 214), (150, 236, 255), ((x * 3 + y * 5) % 8) / 7) if (x + y) % 5 else (236, 252, 255)
            img.putpixel((x, y), tuple(round(v) for v in c) + (175,))
    img.save(os.path.join(TEX, 'entity', 'soul.png'))


# ------------------------------------------------------------------ the beast: the boxes of SoulBeastRenderer.layer()
# name: (u, v, width, height, depth)
BOXES = {'hips': (0, 44, 10, 6, 8), 'chest': (0, 0, 16, 14, 11), 'hump': (54, 0, 10, 6, 9), 'head': (0, 25, 9, 9, 9), 'jaw': (36, 25, 8, 4, 8),
         'big': (72, 16, 7, 13, 8), 'fore': (68, 38, 10, 15, 10), 'claw': (108, 38, 2, 6, 3), 'thin': (102, 0, 3, 10, 3),
         'thinfore': (114, 0, 3, 9, 3), 'rleg': (36, 44, 7, 10, 7), 'lleg': (36, 61, 5, 10, 5)}
SKIN, BRUISE, PINK, DEEP = (150, 146, 150), (104, 92, 116), (176, 132, 134), (74, 54, 68)
WHITE, BLACK, TOOTH, GUM, THREAD, LIP = (228, 222, 206), (20, 14, 18), (212, 198, 156), (120, 36, 50), (44, 34, 44), (96, 44, 56)


def faces(b):
    u, v, w, h, d = BOXES[b]
    return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
            'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}


def noise(x, y, s):
    r = lambda i, j: random.Random(i * 7349 + j * 9151 + s * 101).random()  # noqa: E731
    i, j = math.floor(x), math.floor(y)
    fx, fy = x - i, y - j
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    return (r(i, j) * (1 - fx) + r(i + 1, j) * fx) * (1 - fy) + (r(i, j + 1) * (1 - fx) + r(i + 1, j + 1) * fx) * fy


def beast():
    img = Image.new('RGBA', (128, 96), (0, 0, 0, 0))
    rnd = random.Random(4)
    for n, b in enumerate(BOXES):
        for f, (x0, y0, w, h) in faces(b).items():
            for x in range(w):
                for y in range(h):
                    a = noise(x / 3.1 + n * 9, y / 3.3 + len(f) * 5, n)
                    c = mix(SKIN, BRUISE, max(0, (a - 0.5) * 1.7))
                    c = mix(c, PINK, max(0, (noise(x / 2.4, y / 2.1 + n * 3, n + 50) - 0.58) * 2.2))
                    vein = abs(noise(x / 2.7 + 40, y / 4.2 + n, n + 9) - 0.5)
                    if vein < 0.035:
                        c = mix(c, DEEP, 0.75)
                    shade = {'top': 1.1, 'bottom': 0.62, 'front': 1.0, 'back': 0.9}.get(f, 0.94)
                    if f not in ('top', 'bottom'):
                        shade *= 1.06 - 0.26 * y / max(1, h - 1)
                    # Its hands and feet are worn raw.
                    if b in ('fore', 'rleg', 'lleg', 'thinfore') and f not in ('top', 'bottom') and y > h * 0.7:
                        c = mix(c, GUM, 0.35)
                    img.putpixel((x0 + x, y0 + y), rgba(c, shade * (0.95 + 0.1 * rnd.random())))

    def put(b, f, x, y, c, k=1.0):
        x0, y0, w, h = faces(b)[f]
        if 0 <= x < w and 0 <= y < h:
            img.putpixel((x0 + x, y0 + y), rgba(c, k))

    def eye(b, f, x, y, w, h, px, py):
        for i in range(-1, w + 1):
            for j in range(-1, h + 1):
                rim = i in (-1, w) or j in (-1, h)
                if rim and i in (-1, w) and j in (-1, h):
                    continue
                put(b, f, x + i, y + j, DEEP if rim else WHITE)
        put(b, f, x + px, y + py, BLACK)

    def seam(b, f, pts):
        for i, (x, y) in enumerate(pts):
            put(b, f, x, y, THREAD)
            if i % 2 == 0:
                put(b, f, x, y - 1, THREAD, 1.5)
                put(b, f, x, y + 1, THREAD, 1.5)

    # The face: one eye far too big, the other slipped down the cheek, and the mouth torn across to the jaw hinge.
    eye('head', 'front', 1, 1, 3, 3, 1, 2)
    eye('head', 'front', 6, 4, 2, 1, 0, 0)
    for x in range(9):
        put('head', 'front', x, 7, LIP)
        put('head', 'front', x, 8, TOOTH if x % 2 == 0 else GUM)
    for f in ('left', 'right'):
        for x in range(9):
            put('head', f, x, 8, GUM if x % 2 else TOOTH)
    for x in range(8):
        for f in ('front', 'left', 'right'):
            put('jaw', f, x, 0, TOOTH if x % 2 else GUM)
            put('jaw', f, x, 1, LIP)
        for y in range(8):
            put('jaw', 'top', x, y, GUM if 0 < x < 7 else LIP, 0.8)
            put('head', 'bottom', x, y, GUM, 0.6)
    seam('head', 'front', [(4, 0), (5, 1), (5, 2), (6, 2), (7, 2), (8, 1)])
    # Somebody else is still in the chest: an eye, a mouth, and the seam where they were joined.
    eye('chest', 'front', 10, 3, 2, 2, 0, 1)
    eye('chest', 'back', 4, 5, 3, 2, 2, 0)
    for x in range(3, 10):
        put('chest', 'front', x, 8, BLACK)
        put('chest', 'front', x, 7, TOOTH if x % 2 else LIP)
        put('chest', 'front', x, 9, TOOTH if x % 2 == 0 else LIP)
    seam('chest', 'front', [(x, 11 + (x % 3 == 0)) for x in range(16)])
    seam('chest', 'back', [(8, y) for y in range(0, 14)])
    seam('big', 'front', [(x, 3) for x in range(7)])
    seam('big', 'right', [(x, 3) for x in range(8)])
    seam('thin', 'front', [(x, 6) for x in range(3)])
    eye('hump', 'top', 5, 3, 2, 2, 1, 1)
    eye('fore', 'front', 6, 4, 2, 1, 1, 0)
    x0, y0, w, h = BOXES['claw'][:2] + (10, 9)
    for f in ('front', 'back', 'left', 'right', 'bottom', 'top'):
        fx, fy, w, h = faces('claw')[f]
        for x in range(w):
            for y in range(h):
                img.putpixel((fx + x, fy + y), rgba(mix(TOOTH, DEEP, 0.75 - 0.7 * y / max(1, h - 1)), 0.95))
    img.save(os.path.join(TEX, 'entity', 'soul_beast.png'))


# ------------------------------------------------------------------ his emblem: a stitched open palm
def emblem():
    rows = [
        '................................',
        '..........##....##..............',
        '.........#pp#..#pp#..##.........',
        '.........#pp#..#pp#.#pp#........',
        '.........#pp#..#pp#.#pp#........',
        '....##...#pp#..#pp#.#pp#........',
        '...#pp#..#pp#..#pp#.#pp#........',
        '...#pp#..#ss#..#pp#.#pp#........',
        '...#ppp#.#pp#..#pp#.#pp#........',
        '....#pp#.#pp#..#pp##ss#.........',
        '....#pp#.#pp####pp##pp#.........',
        '....#ppp##pppppppp##pp#.........',
        '.....#pp##ppppppppppppp#........',
        '.....#ppppppppppppppppp#...##...',
        '.....#ppppp######pppppp#..#pp#..',
        '......#ppp#wwwwww#ppppp#.#ppp#..',
        '......#pp#wwbbbbww#ppppp#pppp#..',
        '......#pp#wbbiibbw#ppppppppp#...',
        '......#pp#wbbiibbw#pppppppp#....',
        '......#pp#wwbbbbww#ppppppp#.....',
        '......#ppp#wwwwww#ppppppp#......',
        '......#pppp######ppppppp#.......',
        '.......#ppppppppppppppp#........',
        '.......#pppppppppppppp#.........',
        '........#pppppppppppp#..........',
        '........#ssssssssssss#..........',
        '........#pppppppppppp#..........',
        '.........#pppppppppp#...........',
        '.........#pppppppppp#...........',
        '.........#pppppppppp#...........',
        '..........##########............',
        '................................']
    pal = {'#': 0x1E242A, 'p': 0xC9D2D8, 's': 0x3E4650, 'w': 0xF4F6F4, 'b': 0x5E92B4, 'i': 0x10161C}
    img = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        assert len(row) == 32, (y, len(row))
        for x, ch in enumerate(row):
            if ch in pal:
                c = pal[ch]
                k = 1.04 - 0.18 * y / 31 if ch == 'p' else 1
                img.putpixel((x, y), rgba((c >> 16, c >> 8 & 255, c & 255), k))
    # The stitches: short threads across the seams.
    for x in range(9, 21, 3):
        for y in (24, 26):
            img.putpixel((x, y), rgba((62, 70, 80)))
    img.save(os.path.join(TEX, 'gui', 'portrait', 'mahito.png'))


flesh()
soul()
beast()
emblem()
if '--preview' in sys.argv:
    a = Image.open(os.path.join(TEX, 'entity', 'soul_beast.png')).resize((1024, 768), 0)
    b = Image.open(os.path.join(TEX, 'gui', 'portrait', 'mahito.png')).resize((384, 384), 0)
    c = Image.open(os.path.join(TEX, 'entity', 'flesh.png')).resize((384, 384), 0)
    o = Image.new('RGBA', (1410, 780), (70, 90, 70, 255))
    o.paste(a, (0, 0), a)
    o.paste(b, (1024, 0), b)
    o.paste(c, (1024, 390), c)
    o.save(sys.argv[sys.argv.index('--preview') + 1])
