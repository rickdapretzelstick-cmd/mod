#!/usr/bin/env python3
"""The guide book's pictures: its item, and the open book its pages are drawn on. All drawn here, our own.
Run: python3 -B tools/gen_guide_assets.py"""
import json
import os
import random

from PIL import Image

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
W, H = 356, 224            # the open book (GuideScreen.W, H)
SPINE = W // 2


def save(data, *path):
    p = os.path.join(A, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def png(im, *path):
    p = os.path.join(A, 'textures', *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    im.save(p)


def c(r, g, b, a=255):
    return tuple(max(0, min(255, int(round(v)))) for v in (r, g, b)) + (a,)


FRONT, BACK, LEAVES, SPINED, RED, METAL = (0, 0, 22, 28), (22, 0, 44, 28), (0, 30, 22, 36), (44, 0, 52, 28), (0, 38, 8, 46), (10, 38, 18, 46)


def item():
    """What the book's model wears, two pixels to a step: its boards, its leaves from the side, its back, the clasp."""
    r = random.Random(9)
    im = Image.new('RGBA', (64, 64))

    def cloth(box, dark=0):
        for y in range(box[1], box[3]):
            for x in range(box[0], box[2]):
                edge = min(x - box[0], box[2] - 1 - x, y - box[1], box[3] - 1 - y)
                v = 46 + r.uniform(-3, 3) - dark + (12 if edge == 0 else 0)
                im.putpixel((x, y), c(v, v * 0.84, v * 1.42))

    cloth(FRONT)
    cloth(BACK)
    cloth(SPINED, 6)
    gold, deep = (222, 180, 96), (150, 112, 52)
    for box in (FRONT, BACK):
        x0, y0, x1, y1 = box
        for cx, sx in ((x0, 1), (x1 - 1, -1)):                       # metal corners
            for cy, sy in ((y0, 1), (y1 - 1, -1)):
                for i in range(4):
                    for j in range(4 - i):
                        im.putpixel((cx + sx * i, cy + sy * j), c(*(deep if i + j == 3 else gold)))
    for y in range(28):                                              # the ring of the Hush, and what looks out of it
        for x in range(22):
            d = ((x - 10.5) ** 2 + (y - 13.5) ** 2) ** 0.5
            if 5.2 <= d < 7.0:
                im.putpixel((x, y), c(232, 236, 248) if d < 6.4 else c(150, 154, 186))
            elif d < 1.6:
                im.putpixel((x, y), c(232, 60, 60))
            elif d < 3.0:
                im.putpixel((x, y), c(128, 22, 34))
    for y in (4, 5, 22, 23):                                         # raised bands on its back
        for x in range(SPINED[0], SPINED[2]):
            im.putpixel((x, y), c(*(gold if y % 2 == 0 else deep)))
    for y in range(LEAVES[1], LEAVES[3]):
        for x in range(LEAVES[0], LEAVES[2]):
            v = (238 if y % 2 else 204) + r.uniform(-5, 5)
            im.putpixel((x, y), c(v, v * 0.94, v * 0.80))
    for box, col in ((RED, (184, 34, 44)), (METAL, gold)):
        for y in range(box[1], box[3]):
            for x in range(box[0], box[2]):
                v = r.uniform(-9, 9) - (26 if y == box[3] - 1 else 0)
                im.putpixel((x, y), c(*(k + v for k in col)))
    return im


def boxed(a, b, faces):
    """A box from a to b; each face's piece of the picture, in its pixels."""
    return {'from': list(a), 'to': list(b), 'faces': {f: {'uv': [v / 4 for v in uv], 'texture': '#0', **more} for f, uv, more in
                                                       ((k, v[0], v[1]) if isinstance(v[0], tuple) else (k, v, {}) for k, v in faces.items())}}


def model():
    x0, x1, y0, y1 = 2.5, 13.5, 1, 15
    side, lid = (44, 0, 46, 28), (22, 0, 44, 2)
    board = lambda out, inn: {'south': out, 'north': inn, 'west': side, 'east': side, 'up': lid, 'down': lid}
    flip = lambda b: (b[2], b[1], b[0], b[3])
    return {'textures': {'0': 'jjk:item/guide_book', 'particle': 'jjk:item/guide_book'}, 'gui_light': 'front', 'elements': [
        boxed((x0, y0, 9.2), (x1, y1, 10), board(FRONT, BACK)),
        boxed((x0, y0, 5.6), (x1, y1, 6.4), {**board(BACK, flip(BACK))}),
        boxed((x0, y0, 6.4), (x0 + 0.8, y1, 9.2), {'west': SPINED, 'east': SPINED, 'up': (44, 0, 46, 6), 'down': (44, 0, 46, 6)}),
        boxed((x0 + 0.8, y0 + 0.6, 6.4), (x1 - 0.6, y1 - 0.6, 9.2), {'up': LEAVES, 'down': LEAVES, 'east': (LEAVES, {'rotation': 90})}),
        # The strap that keeps it shut, its button, and a ribbon between the leaves.
        boxed((x1 - 1.6, 6.8, 5.3), (x1 + 0.3, 9.2, 10.3), {f: RED for f in ('north', 'south', 'east', 'west', 'up', 'down')}),
        boxed((x1 - 1.3, 7.4, 10.3), (x1 - 0.1, 8.6, 10.7), {f: METAL for f in ('south', 'east', 'west', 'up', 'down')}),
        boxed((7, -0.4, 7.7), (8.2, y0 + 0.6, 7.9), {f: RED for f in ('north', 'south', 'east', 'west', 'down')}),
    ], 'display': {
        'gui': {'rotation': [24, 32, 0], 'translation': [0, 0, 0], 'scale': [0.98, 0.98, 0.98]},
        'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]},
        'fixed': {'rotation': [0, 180, 0], 'scale': [0.9, 0.9, 0.9]},
        # Held to be read: in front of whoever has it, its cover to their face, leaning back.
        'thirdperson_righthand': {'rotation': [38, 0, 0], 'translation': [0, 3, 1.5], 'scale': [0.5, 0.5, 0.5]},
        'thirdperson_lefthand': {'rotation': [38, 0, 0], 'translation': [0, 3, 1.5], 'scale': [0.5, 0.5, 0.5]},
        'firstperson_righthand': {'rotation': [-24, 0, 0], 'translation': [-8.96, 4.4, 0], 'scale': [0.42, 0.42, 0.42]},
        'firstperson_lefthand': {'rotation': [-24, -14, 0], 'translation': [0, 3.4, 0], 'scale': [0.42, 0.42, 0.42]}}}


def book():
    r = random.Random(5)
    im = Image.new('RGBA', (512, 256))
    # The cover, a little of it all round.
    for y in range(H):
        for x in range(W):
            corner = min(x, W - 1 - x) + min(y, H - 1 - y)
            if corner < 3:
                continue
            edge = min(x, W - 1 - x, y, H - 1 - y)
            if edge == 0:
                im.putpixel((x, y), c(14, 11, 20))
            elif edge < 6:
                v = 40 + r.uniform(-3, 3) + (10 if edge == 1 else 0)
                im.putpixel((x, y), c(v, v * 0.86, v * 1.35))
    # Its corners, in red cloth.
    for cx in (0, W - 1):
        for cy in (0, H - 1):
            for i in range(16):
                for j in range(16 - i):
                    x, y = (i if cx == 0 else cx - i), (j if cy == 0 else cy - j)
                    if im.getpixel((x, y))[3] and min(x, W - 1 - x, y, H - 1 - y) > 0:
                        v = r.uniform(-8, 8) - (30 if i + j == 15 else 0)
                        im.putpixel((x, y), c(150 + v, 30 + v * 0.4, 36 + v * 0.4))
    # The leaves under the open ones, then the two pages.
    for y in range(6, H - 6):
        for x in range(6, W - 6):
            side = min(x - 6, W - 7 - x)
            low = H - 7 - y
            if side < 4 or low < 4:
                k = min(side, low)
                v = 214 if k % 2 else 176
                im.putpixel((x, y), c(v, v * 0.94, v * 0.80))
                continue
            d = abs(x - SPINE + 0.5)                    # how far from the fold
            shade = 1 - 0.34 * max(0, 1 - d / 13) ** 1.6 - 0.06 * max(0, 1 - side / 20)
            v = 243 * shade + r.uniform(-1.6, 1.6)
            im.putpixel((x, y), c(v, v * 0.955, v * 0.845))
    for y in range(6, H - 6):
        im.putpixel((SPINE - 1, y), c(122, 108, 88))
        im.putpixel((SPINE, y), c(104, 92, 76))
    # A few fibres in the paper.
    for _ in range(150):
        x, y = r.randrange(14, W - 14), r.randrange(10, H - 14)
        if abs(x - SPINE) < 14:
            continue
        for i in range(r.randrange(2, 5)):
            p = im.getpixel((x + i, y))
            im.putpixel((x + i, y), c(p[0] - 7, p[1] - 8, p[2] - 10))
    return im


# The six, head and shoulders. h hair, H its light, s skin, S its shade, e eyes, w their whites, b brows, c clothes, C their light,
# x and X what is theirs alone.
FACES = {
    'gojo': ({'h': (214, 222, 236), 'H': (248, 250, 255), 's': (244, 212, 186), 'S': (214, 174, 150), 'x': (26, 26, 34), 'X': (52, 52, 66), 'c': (30, 32, 48), 'C': (54, 58, 82)}, """
....H..H..H.....
...HHhHHhHH.H...
..HHHHHHHHHHH...
..hHHHHHHHHHHh..
..hHHhHHHhHHHh..
..hHhHHhHHhHHh..
..hXXXXXXXXXXh..
..hxxxxxxxxxxh..
...xxxxxxxxxx...
...ssssssssss...
...ssssssssss...
....sssSSsss....
.....ssssss.....
...cCCCCCCCCc...
..cccCccccCccc..
.cccccccccccccc.
"""),
    'yuji': ({'h': (220, 122, 126), 'H': (246, 164, 164), 'x': (96, 60, 48), 's': (240, 200, 168), 'S': (208, 160, 130), 'e': (126, 78, 42), 'w': (250, 250, 250), 'b': (150, 76, 74), 'c': (28, 30, 46), 'C': (178, 40, 46)}, """
......H..H......
...H.HHHHHH.H...
...HHHhHHhHHH...
..HHHHHHHHHHHh..
..hHhHHhHHhHHh..
..hhshhHhhshhh..
..xssssssssssx..
..xsbbssssbbsx..
...swessssews...
...ssssssssss...
...ssssssssss...
....sssSSsss....
.....ssssss.....
..CCCCcccCCCCC..
.CCCCCCcCCCCCCC.
.cccCCCCCCCCccc.
"""),
    'yuta': ({'h': (26, 27, 38), 'H': (52, 56, 78), 's': (240, 214, 200), 'S': (206, 172, 162), 'e': (52, 68, 116), 'w': (250, 250, 250), 'b': (26, 27, 38), 'x': (196, 160, 172), 'c': (206, 210, 220), 'C': (242, 244, 250)}, """
......hh.h......
...hhhhhhhhhh...
..hhHhhHhhHhhh..
..hhhhhhhhhhhh..
..hHhhHhhhhHhh..
..hhhhshhshhhh..
..hhshsshsshhh..
..hssbssssbssh..
..hswessssewsh..
...sxxssssxxs...
...ssssssssss...
....sssSSsss....
.....ssssss.....
...CCCcssccCC...
..CCCCCccCCCCC..
.cCCCCCcCCCCCCc.
"""),
    'hakari': ({'h': (34, 30, 34), 'H': (214, 186, 108), 's': (226, 180, 142), 'S': (190, 142, 108), 'e': (70, 48, 40), 'w': (250, 250, 250), 'b': (34, 30, 34), 'x': (120, 92, 76), 'c': (110, 34, 84), 'C': (226, 226, 232)}, """
....H.HH.HH.....
...HHHHHHHHHH...
...HHHHHHHHHH...
..hHHHhHHhHHHh..
..hhhhhhhhhhhh..
..hhssssssssHh..
..hsssssssssSh..
..hbbbssssbbbh..
...swessssews...
...ssssssssss...
...ssssssssss...
...xsxxSSxxsx...
....xxxxxxx.....
..ccCCssssCCcc..
.cccCCCssCCCccc.
.ccccCCCCCCcccc.
"""),
    'ryu': ({'h': (26, 28, 40), 'H': (62, 70, 100), 's': (222, 176, 136), 'S': (186, 138, 104), 'e': (48, 116, 160), 'w': (250, 250, 250), 'b': (26, 28, 40), 'x': (120, 84, 64), 'c': (40, 44, 60), 'C': (92, 154, 214)}, """
...hhhhhhhhhh...
..hHHHHHHHHHhh..
.hHhhhhhhhhhHhh.
.hhhHHHHHHHhhhh.
.hhhhhhhhhhhhhh.
..hhhhhhhhhhhh..
..hssssssssssh..
..hbbbssssbbbh..
...swessssews...
...ssssssssss...
...xssssSsssx...
....xssSSssx....
.....ssssss.....
...cCcssssCc....
..cccCcssCcccc..
.ccccCcccCccccc.
"""),
    'miwa': ({'h': (96, 150, 206), 'H': (146, 194, 236), 's': (246, 218, 198), 'S': (216, 178, 160), 'e': (62, 112, 176), 'w': (250, 250, 250), 'b': (74, 116, 164), 'c': (24, 26, 38), 'C': (246, 246, 250), 'x': (40, 44, 62)}, """
.....hhhhhh.....
...hhHHHHHHhh...
..hHHHhHHHhHHh..
..hHhHHHhHHHHh..
.hHHhHHhHHhHHhh.
.hHshhshhshhsHh.
.hHssssssssssHh.
.hHsbbssssbbsHh.
.hhswessssewshh.
.hhssssssssssHh.
.hHssssssssssHh.
.hH.ssSSSsss.Hh.
.hh..ssssss..hh.
.hhccCCssCCcchh.
.hcccxCCCCxccch.
.ccccxxCxxxcccc.
"""),
}


def face(ink, rows):
    im = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows.split()):
        for x, ch in enumerate(row):
            if ch != '.':
                im.putpixel((x, y), ink[ch] + (255,))
    return im


def main():
    for who, (ink, rows) in FACES.items():
        png(face(ink, rows), 'gui', 'guide', who + '.png')
    png(item(), 'item', 'guide_book.png')
    png(book(), 'gui', 'guide', 'book.png')
    save({'model': {'type': 'minecraft:model', 'model': 'jjk:item/guide_book'}}, 'items', 'guide_book.json')
    save(model(), 'models', 'item', 'guide_book.json')


main()
