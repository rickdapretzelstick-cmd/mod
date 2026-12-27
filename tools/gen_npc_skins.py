#!/usr/bin/env python3
"""The people of the scenes, by name, as they were assigned (docs/NPC_SKINS.md): 64x64 player skins painted by rule, into
textures/entity/sanctum/; and Rika's dark hair for "Pure Love". Any of them can be put anywhere, with no code:

    /summon mannequin ~ ~ ~ {profile:{texture:"jjk:entity/sanctum/toji",model:"wide"}}      (riko and kuroi: "slim")

Run: python3 tools/gen_npc_skins.py [preview.png]"""
import json
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_film_skins as films  # noqa: E402
from gen_film_skins import Skin  # noqa: E402

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
films.OUT = os.path.join(ASSETS, 'textures/entity/sanctum')
ROUND = 'right front left back'


def long_back(s, c, rows, narrow=0, part='jacket'):
    """Hair hanging down the back, ``rows`` pixels of it, its ends uneven."""
    for x in range(narrow, 8 - narrow):
        n = rows - s.rnd.choice((0, 0, 1, 2))
        for y in range(n):
            s.px(part, 'back', x, y, c, 1.0 - 0.03 * y + s.rnd.uniform(-0.1, 0.1) - (0.12 if x % 3 == 1 else 0))


# ------------------------------------------------------------------ Geto, three times
BLACK, GETO = 0x17161C, 0xEDCDB4


def geto_head(s, tied, loose, stitches=False):
    """His face: long narrow eyes, the one lock down past his left eye, big black studs in the ears; hair back, ``tied`` in a knot."""
    s.face(GETO, 0x4A2F5E, 0x17161C, mouth=0xB98A78)
    s.hair(BLACK, (1, 0, 0, 1, 1, 0, 1, 2), 5, 8, dark=0x0E0D12)
    # Swept back off the forehead: the hairline, and lines in it running back.
    for x in range(8):
        s.px('head', 'front', x, 0, BLACK, 1.15 if x % 3 else 0.9)
        for y in range(8):
            s.px('hat', 'top', x, y, BLACK, 1.35 if x % 3 == 0 else 0.95)
    for y in range(1, 6):
        s.px('hat', 'front', 5 if y < 3 else 6, y, BLACK, 1.25 - 0.05 * y)
    s.px('hat', 'front', 6, 1, BLACK, 1.1)
    for side, near in (('right', 4), ('left', 3)):
        for y in (4, 5):
            for x in (near, near + (1 if side == 'right' else -1)):
                s.px('head', side, x, y, GETO, 0.92)
        for y in (5, 6):
            s.px('hat', side, near, y, 0x08080A)
        s.px('hat', side, near, 5, 0x4A4A56)
    if tied:
        # The knot, high on the back of the head, and the band round it.
        for x in range(2, 6):
            for y in range(0, 4):
                s.px('hat', 'back', x, y, BLACK, 1.5 if y == 0 else 1.2 - 0.1 * y)
            s.px('hat', 'back', x, 4, 0x3C3548)
            s.px('hat', 'top', x, 0, BLACK, 1.5)
    if loose:
        long_back(s, BLACK, loose, 1)
        for side, xs in (('right', (0, 1, 2)), ('left', (5, 6, 7))):
            for x in xs:
                for y in range(5, 8):
                    s.px('hat', side, x, y, BLACK, 0.95)
    if stitches:
        # One thin scar, right round the forehead, and the thread across it.
        for x in range(8):
            s.px('head', 'front', x, 2, 0xC48A78), s.px('hat', 'front', x, 2, 0xC48A78)
        for x in (0, 2, 4, 7):
            s.px('head', 'front', x, 2, 0x5A3034), s.px('hat', 'front', x, 2, 0x5A3034)
        for side in ('right', 'left'):
            for near in range(3):
                s.px('hat', side, near if side == 'left' else 7 - near, 2, 0x5A3034 if near == 1 else 0xC48A78)


def geto_young():
    """Second year: the black school uniform, its collar high and buttoned, wide trousers gathered at the ankle."""
    s = Skin('geto_young')
    navy = 0x1E1F30
    s.fill('body', navy, fold=0.12), s.arms(navy, fold=0.12), s.legs(0x191A28, fold=0.14)
    s.fill('jacket', navy, ROUND, rows=(0, 9), fold=0.14)
    for l in ('rpants', 'lpants'):
        s.fill(l, 0x1B1C2B, ROUND, rows=(0, 9), fold=0.2)
    geto_head(s, True, 0)
    for x in range(8):
        s.px('jacket', 'front', x, 0, navy, 1.6), s.px('jacket', 'back', x, 0, navy, 1.45)
        s.px('head', 'front', x, 7, navy, 1.35)
    for y in range(1, 9):
        s.px('jacket', 'front', 4, y, 0x0D0D16)
    for y in (2, 5):
        s.px('jacket', 'front', 5, y, 0xD0A94E)
    s.hands(GETO), s.shoes(0x0C0C12)
    return s.save()


def robes(s, robe, inner, stole, trim):
    """A monk's: a wide dark robe crossed left over right, a stole over one shoulder, sash; white socks in straw sandals."""
    s.fill('body', robe, fold=0.12), s.arms(robe, fold=0.16), s.legs(robe, fold=0.16)
    s.fill('jacket', robe, ROUND, fold=0.12)
    for a in ('rsleeve', 'lsleeve'):
        s.fill(a, robe, ROUND, rows=(3, 11), fold=0.2)
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 10, trim, 0.9)
    for l in ('rpants', 'lpants'):
        s.fill(l, robe, ROUND, rows=(0, 11), fold=0.2)
    for y in range(6):
        for x in range(8):
            if abs(x - 3.5) < 2.6 - y * 0.55:
                s.px('jacket', 'front', x, y, inner if abs(x - 3.5) > 1.6 - y * 0.55 else GETO)
    # The stole: from his left shoulder across to the right hip, front and back, in patches with a paler edge.
    for f in ('front', 'back'):
        for y in range(12):
            for x in range(8):
                k = (x if f == 'front' else 7 - x) + y * 0.75
                if 6.2 <= k < 11.2:
                    edge = k < 7.0 or k >= 10.4
                    s.px('jacket', f, x, y, trim if edge or (x + 2 * y) % 5 == 0 else stole, 1.0 + s.rnd.uniform(-0.07, 0.07))
    for x in range(8):
        for f in ('front', 'back'):
            s.px('jacket', f, x, 9, trim, 0.7)
    s.hands(GETO)
    for l in ('rleg', 'lleg'):
        s.fill(l, 0xE6E0D2, ROUND, rows=(10, 12)), s.fill(l, 0xA98A54, 'bottom')
    for l in ('rleg', 'lleg'):
        s.px(l, 'front', 1, 11, 0x7A5A30), s.px(l, 'front', 2, 11, 0x7A5A30)


def geto_zero():
    """Ten years on: the same knot, the rest of it down his back now; black robes under a stole of old gold."""
    s = Skin('geto_zero')
    robes(s, 0x1D1B22, 0xE8E2D4, 0x7E6A32, 0xC2A55C), geto_head(s, True, 8)
    return s.save()


def kenjaku():
    """The one inside: the same body, stitched shut across the forehead; hair down; robes darker, the stole a bruise green."""
    s = Skin('kenjaku')
    robes(s, 0x16161B, 0xD6D0C6, 0x3C4A3C, 0x8C8A5C), geto_head(s, True, 9, stitches=True)
    return s.save()


# ------------------------------------------------------------------ with him at the shore
def riko():
    """Riko: long dark hair in a plait down her back, a white band over it, a dark sailor uniform, the red ribbon at the front."""
    s = Skin('riko', slim=True)
    skin, hair, navy, red = 0xF6D7C2, 0x23242E, 0x232A45, 0xD42A38
    s.face(skin, 0x3E6FA8, 0x23242E, lash=0x1A1A22, mouth=0xD99A90)
    s.hair(hair, (4, 2, 2, 1, 2, 2, 2, 4), 8, 8)
    for f in ('right', 'left'):
        for x in range(8):
            s.px('hat', f, x, 1, 0xF4F2EE)
    for x in range(8):
        s.px('hat', 'top', x, 5, 0xF4F2EE)
    s.fill('body', navy, fold=0.08), s.arms(navy, fold=0.1), s.legs(0x20222E, fold=0.05)
    for x in range(8):
        for y in range(4):
            if y < 3 or f != 'front':
                s.px('jacket', 'back', x, y, navy, 1.25)
        s.px('jacket', 'back', x, 3, 0xF2F2F4)
    # The collar: open at the throat, a white line round it.
    for y in range(4):
        for x in range(8):
            if abs(x - 3.5) > y * 0.9 + 0.3:
                s.px('jacket', 'front', x, y, 0xF2F2F4 if abs(x - 3.5) < y * 0.9 + 1.4 else navy, 1.0 if abs(x - 3.5) < y * 0.9 + 1.4 else 1.25)
    for x, y in ((3, 0), (4, 0)):
        s.px('body', 'front', x, y, skin)
    # The ribbon: a wide bow, a knot, two tails.
    for x, y, k in ((1, 3, .95), (2, 3, 1.1), (5, 3, 1.1), (6, 3, .95), (1, 4, .8), (2, 4, 1), (5, 4, 1), (6, 4, .8), (3, 4, .7), (4, 4, .7), (3, 3, .75), (4, 3, .75), (2, 5, .95), (5, 5, .95), (2, 6, .85), (5, 6, .85), (3, 5, 1), (4, 5, 1)):
        s.px('jacket', 'front', x, y, red, k)
    # The skirt: pleated, to the knee.
    s.fill('body', navy, ROUND, rows=(9, 12))
    for l in ('rpants', 'lpants'):
        for f in ROUND.split():
            for x in range(4):
                for y in range(7):
                    s.px(l, f, x, y, navy, (1.15 if x % 2 else 0.85) - 0.02 * y)
    for a in ('rsleeve', 'lsleeve'):
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 9, 0xF2F2F4)
    # The plait, over the shoulder of the uniform and down.
    for y in range(11):
        for x in (3, 4):
            s.px('jacket', 'back', x, y, hair, 1.35 if (x + y) % 2 else 0.85)
    s.px('jacket', 'back', 3, 10, red), s.px('jacket', 'back', 4, 10, red)
    s.hands(skin), s.shoes(0x4A2C20)
    return s.save()


def kuroi():
    """Kuroi: dark hair parted and pinned up under a white frilled band; a long black maid's dress, white collar, cuffs and apron."""
    s = Skin('kuroi', slim=True)
    skin, hair, black, white = 0xF0CDB4, 0x2B2326, 0x1C1C22, 0xF5F3EE
    s.face(skin, 0x5A4030, 0x2B2326, lash=0x1E181A, mouth=0xC08478)
    s.hair(hair, (4, 3, 2, 1, 1, 2, 3, 4), 6, 8)
    for x in range(8):
        s.px('hat', 'top', x, 6, white), s.px('hat', 'top', x, 5, white, 0.86 if x % 2 else 1), s.px('hat', 'top', x, 7, white, 1 if x % 2 else 0.86)
    for f in ('right', 'left'):
        for x in range(8):
            if (x if f == 'left' else 7 - x) in (0, 1, 2):
                s.px('hat', f, x, 0, white, 0.95)
    for x in range(2, 6):
        for y in range(3, 7):
            s.px('hat', 'back', x, y, hair, 1.5 if y == 3 else 1.1)
    s.fill('body', black, fold=0.08), s.arms(black, fold=0.1), s.legs(0x26262C)
    for x in range(8):
        s.px('jacket', 'front', x, 0, white) if x not in (3, 4) else s.px('jacket', 'front', x, 0, 0x2A2A32)
        s.px('jacket', 'back', x, 0, white, 0.94)
    s.px('jacket', 'front', 3, 1, 0x7A2430), s.px('jacket', 'front', 4, 1, 0x7A2430)
    # The apron: bib, frilled straps, a bow behind, and down over the skirt.
    for y in range(1, 12):
        for x in range(8):
            strap, bib = x in (1, 6), 2 <= x <= 5 and y >= 3
            if strap and y < 8 or bib or y >= 8 and 1 <= x <= 6:
                s.px('jacket', 'front', x, y, white, 0.9 if strap and y % 2 else 1.0 - 0.01 * y)
        for x in (1, 6):
            if y < 8:
                s.px('jacket', 'back', x, y, white, 0.9 if y % 2 else 1)
    for x in range(8):
        for f in ROUND.split():
            s.px('jacket', f, x, 8, white, 0.8)
    for x, y in ((2, 8), (5, 8), (1, 9), (2, 9), (5, 9), (6, 9), (3, 8), (4, 8), (2, 10), (5, 10), (2, 11), (5, 11)):
        s.px('jacket', 'back', x, y, white, 0.96)
    for l in ('rpants', 'lpants'):
        for f in ROUND.split():
            for x in range(4):
                for y in range(10):
                    s.px(l, f, x, y, black, 1.2 if x % 2 else 0.9)
                s.px(l, f, x, 9, white, 0.86)
        for x in range(4):
            for y in range(8):
                if x if l == 'rpants' else 3 - x:
                    s.px(l, 'front', x, y, white, 0.97 - 0.015 * y - (0.08 if y == 7 and x % 2 else 0))
    for a in ('rsleeve', 'lsleeve'):
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 9, white), s.px(a, f, x, 0, black, 1.4), s.px(a, f, x, 1, black, 1.2)
    s.hands(skin), s.shoes(0x121216)
    return s.save()


# ------------------------------------------------------------------ Toji
def toji():
    """Toji: short black hair in his eyes, the scar at the corner of his mouth, a black shirt that hides nothing, loose white trousers."""
    s = Skin('toji')
    skin, tee, pants = 0xE4BC9C, 0x18181E, 0xE9E6DD
    s.face(skin, 0x3F6B62, 0x15151A, mouth=0xA9705E)
    s.hair(0x15151A, (4, 3, 4, 2, 3, 4, 3, 4), 5, 7, dark=0x0C0C10)
    s.px('head', 'front', 5, 6, 0xC98A7C), s.px('head', 'front', 5, 7, 0xC98A7C)
    s.fill('body', tee, noise=0.04), s.arms(skin, noise=0.03), s.legs(pants, fold=0.16)
    # Under the cloth: chest, the line down the middle, the stomach in rows, the sides.
    for x in range(8):
        for y in range(9):
            k = 1.0
            if y in (1, 2):
                k = 1.7 if x in (1, 2, 5, 6) else 1.25
            if y == 3:
                k = 0.7 if x in (1, 2, 5, 6) else 1.0
            if y in (4, 6) and x in (2, 3, 4, 5):
                k = 1.6
            if y in (5, 7) and x in (2, 3, 4, 5):
                k = 0.85
            if y > 3 and x in (0, 7):
                k = 0.7
            s.px('body', 'front', x, y, tee, k)
            s.px('body', 'back', x, y, tee, 1.55 if x in (1, 2, 5, 6) and y < 5 else 0.75 if x in (3, 4) else 1.05)
    for a in ('rarm', 'larm'):
        s.fill(a, tee, 'top ' + ROUND, rows=(0, 3), noise=0.04)
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 2, tee, 0.7), s.px(a, f, x, 3, skin, 0.84)
                s.px(a, f, x, 5, skin, 1.06 if x in (1, 2) else 0.9), s.px(a, f, x, 6, skin, 0.84 if x in (0, 3) else 0.96)
    # The trousers: tied with a dark sash, full, gathered above the shoe.
    for f in ROUND.split():
        for x in range(8):
            s.px('jacket', f, x, 9, 0x24242C), s.px('jacket', f, x, 10, 0x1A1A20)
            s.px('body', f, x, 9, 0x24242C), s.px('body', f, x, 10, 0x1A1A20), s.px('body', f, x, 11, pants, 0.9)
    for y in (10, 11):
        s.px('jacket', 'front', 2, y, 0x34343E)
    for l in ('rpants', 'lpants'):
        s.fill(l, pants, ROUND, rows=(0, 9), fold=0.2)
        for f in ROUND.split():
            for x in range(4):
                s.px(l, f, x, 9, pants, 0.66)
    s.shoes(0x141418)
    return s.save()


# ------------------------------------------------------------------ for the scenes to come
def nanami():
    """Nanami: fair hair combed over, the round glasses that have no arms, a beige suit, a blue shirt, the spotted tie."""
    s = Skin('nanami')
    skin, hair, suit, shirt, tie = 0xEFCFB2, 0xDDBB6C, 0xCDB993, 0x4F7DB4, 0xE2C24A
    s.face(skin, 0x5A6A4A, 0xB8954C, mouth=0xB4806C)
    s.hair(hair, (2, 1, 1, 0, 1, 1, 2, 3), 5, 6, dark=0xB8954C)
    for x in range(8):
        for y in range(8):
            s.px('hat', 'top', x, y, hair, 1.12 if x < 5 and (x + y) % 3 else 0.92)
    for x in (1, 2, 5, 6):
        s.px('hat', 'front', x, 4, 0x2F4A3C, 1.5 if x in (1, 5) else 1.0), s.px('hat', 'front', x, 3, 0x20241F)
    for x in (3, 4):
        s.px('hat', 'front', x, 4, 0x20241F)
    s.px('head', 'front', 1, 6, skin, 0.92), s.px('head', 'front', 6, 6, skin, 0.92)
    s.fill('body', shirt, fold=0.05), s.arms(suit, fold=0.12), s.legs(suit, fold=0.12)
    s.fill('jacket', suit, 'right left back', fold=0.1)
    for y in range(12):
        gap = 1.9 - 0.13 * y if y < 8 else 0
        for x in range(8):
            d = abs(x - 3.5)
            if d > gap:
                s.px('jacket', 'front', x, y, suit, 0.82 if d < gap + 1 and y < 8 else 1.02 - 0.012 * y)
    for x in (0, 1, 6, 7):
        s.px('body', 'front', x, 0, suit)
    for x in (2, 5):
        s.px('body', 'front', x, 0, shirt, 1.3), s.px('jacket', 'front', x, 0, shirt, 1.3)
    for y in range(0, 10):
        for x in (3, 4):
            s.px('body', 'front', x, y, 0x241E14 if (x + y * 2) % 5 in (0, 3) else tie)
    s.px('jacket', 'front', 4, 8, 0x4A3A24), s.px('jacket', 'front', 4, 10, 0x4A3A24), s.px('jacket', 'front', 1, 3, shirt, 1.2)
    for a in ('rarm', 'larm'):
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 9, shirt, 1.1)
    s.hands(skin), s.belt(0x3A2A1C), s.shoes(0x4A3020)
    # (Dark leather straps, for what he carries under the jacket at his back.)
    for i in range(8):
        s.px('jacket', 'back', i, 3 + i // 2, 0x5A4028)
    return s.save()


def yuji_itadori():
    return films.yuji('yuji_itadori')


def kashimo():
    """Kashimo: pale green-white hair standing up in points, a knot of it to each side; marks on the forehead like struck lightning;
    a loose white jacket open on dark cloth, wide trousers bound at the shin."""
    s = Skin('kashimo')
    skin, hair, white, dark, teal = 0xF0D2BC, 0xCFEBDD, 0xE6E9E6, 0x232A3A, 0x3F9E9A
    s.face(skin, 0x2FB8C4, 0x8FC2B0, mouth=0xB78070)
    s.hair(hair, (3, 1, 0, 1, 0, 0, 1, 3), 6, 7, dark=0x93C7B4)
    for x in range(8):
        for y in range(8):
            s.px('hat', 'top', x, y, hair, 1.1 if (x * 2 + y) % 4 else 0.7)
        s.px('hat', 'front', x, 0, hair, 0.8 if x % 2 else 1.1)
    for f in ('right', 'left'):
        for x in (3, 4, 5) if f == 'left' else (2, 3, 4):
            for y in (0, 1, 2, 3):
                s.px('hat', f, x, y, hair, 1.12 if y == 0 else 0.98 - 0.08 * y)
            s.px('hat', f, x, 3, teal)
    # The marks: two bolts from the hairline to the brows, and one under each eye.
    for x, y in ((2, 1), (3, 2), (2, 2), (5, 1), (4, 2), (5, 2)):
        s.px('head', 'front', x, y, 0x1E5F74), s.px('hat', 'front', x, y, 0x1E5F74)
    for x in (1, 6):
        s.px('head', 'front', x, 5, 0x1E5F74)
    s.fill('body', dark, fold=0.1), s.arms(white, fold=0.14), s.legs(dark, fold=0.14)
    s.fill('jacket', white, 'right left back', fold=0.14)
    for y in range(12):
        for x in range(8):
            d = abs(x - 3.5) - (0.6 + 0.16 * y)
            if d > 0:
                s.px('jacket', 'front', x, y, teal if d < 1 else white, 1.0 - 0.012 * y)
    for x, y in ((3, 0), (4, 0), (3, 1), (4, 1), (3, 2)):
        s.px('body', 'front', x, y, skin)
    for f in ROUND.split():
        for x in range(8):
            s.px('jacket', f, x, 9, teal, 0.8), s.px('jacket', f, x, 10, teal, 0.62)
    for x, y in ((5, 10), (5, 11), (6, 11)):
        s.px('jacket', 'front', x, y, teal, 1.1)
    # A bolt down the back.
    for x, y in ((5, 1), (4, 2), (4, 3), (3, 4), (4, 4), (5, 4), (4, 5), (3, 6), (3, 7), (2, 8)):
        s.px('jacket', 'back', x, y, teal)
    for a in ('rsleeve', 'lsleeve'):
        s.fill(a, white, ROUND, rows=(2, 9), fold=0.2)
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 8, teal)
    for l in ('rpants', 'lpants'):
        s.fill(l, dark, ROUND, rows=(0, 8), fold=0.24)
    for l in ('rleg', 'lleg'):
        for f in ROUND.split():
            for x in range(4):
                for y in (8, 9):
                    s.px(l, f, x, y, white, 0.95 if (x + y) % 2 else 0.75)
    s.hands(skin), s.shoes(0x2A2420)
    return s.save()


def yuta_okkotsu():
    """Yuta: messy black hair down over the brow, eyes that have not slept; the white jacket buttoned to a high collar, dark trousers.
    (His sword, its sheath and the ring on its chain are his kit's own: YutaGearLayer.)"""
    s = Skin('yuta_okkotsu')
    skin, hair, white, dark = 0xF2D9C8, 0x1A1B24, 0xEDF0F6, 0x1D1F2B
    s.face(skin, 0x27345A, 0x20222C, mouth=0xC49A8C)
    for x in (1, 2, 5, 6):
        s.px('head', 'front', x, 5, 0xC29CA0)
    s.hair(hair, (5, 3, 4, 2, 3, 4, 3, 5), 6, 8, dark=0x12131A)
    # Uncombed: tufts lighter and darker all over it, and ends that stick out past the ears and the collar.
    for f in ('top', 'back', 'right', 'left'):
        for x in range(8):
            for y in range(8 if f == 'top' else 5):
                k = (x * 5 + y * 3 + len(f)) % 7
                if k in (0, 3):
                    s.px('hat', f, x, y, 0x343746 if k else 0x0D0E14)
    for x, y in ((1, 3), (3, 2), (5, 3), (6, 2)):
        s.px('hat', 'front', x, y, 0x2E3140)
    for x in (0, 2, 5, 7):
        s.px('hat', 'back', x, 7, hair)
    s.fill('body', white, fold=0.08), s.arms(white, fold=0.1), s.legs(dark, fold=0.14)
    s.fill('jacket', white, 'right front left back', rows=(0, 12), fold=0.09)
    for f, w in (('front', 8), ('back', 8), ('right', 4), ('left', 4)):
        for x in range(w):
            # The collar stands up; the hem has a shadow under it.
            s.px('jacket', f, x, 0, white, 1.02), s.px('jacket', f, x, 1, 0xC3C9D8), s.px('jacket', f, x, 11, 0xC9CEDB)
    for y in range(1, 12):
        s.px('jacket', 'front', 4, y, 0xB7BECE)
    for y in (3, 6, 9):
        s.px('jacket', 'front', 3, y, 0xD9B45A)                      # the swirl of the school's button
    for y in range(2, 11):
        s.px('jacket', 'back', 3 if y % 2 else 4, y, 0xD6DBE6)       # a crease down the back
    s.px('jacket', 'front', 1, 3, 0xCBD0DD), s.px('jacket', 'front', 6, 3, 0xCBD0DD)
    for a in ('rsleeve', 'lsleeve'):
        s.fill(a, white, ROUND, rows=(0, 9), fold=0.12)
        for f in ROUND.split():
            for x in range(4):
                s.px(a, f, x, 8, 0xC3C9D8)
    for l in ('rpants', 'lpants'):
        s.fill(l, dark, ROUND, rows=(0, 9), fold=0.2)
    s.hands(skin), s.shoes(0xD8DBE2, sole=0x8A8F9C)
    return s.save()


# ------------------------------------------------------------------ Rika
def rika_dark():
    """Her own model and texture, but the long strands that sweep back off her head are black. (They share no pixel with the rest.)"""
    d = json.load(open(os.path.join(ASSETS, 'models/bb/rika.bbmodel')))
    im = Image.open(os.path.join(ASSETS, 'textures/entity/rika.png')).convert('RGBA')
    k = im.width / d['resolution']['width']
    cubes = {e['uuid']: e for e in d['elements']}
    groups = {g['uuid']: g for g in d.get('groups', [])}
    done = set()

    def walk(n, hair):
        if isinstance(n, str):
            for f in cubes[n]['faces'].values() if hair else ():
                if f.get('texture') is None:
                    continue
                x0, x1 = sorted((f['uv'][0] * k, f['uv'][2] * k))
                y0, y1 = sorted((f['uv'][1] * k, f['uv'][3] * k))
                done.update((x, y) for y in range(int(y0), max(int(y0) + 1, round(y1))) for x in range(int(x0), max(int(x0) + 1, round(x1))))
            return
        g = groups.get(n['uuid'], n)
        for c in n['children']:
            walk(c, hair or 'crest' in g['name'])
    for n in d['outliner']:
        walk(n, False)
    for x, y in done:
        if x < im.width and y < im.height:
            r, g, b, a = im.getpixel((x, y))
            v = (0.3 * r + 0.59 * g + 0.11 * b) / 255
            v = v ** 2.2
            im.putpixel((x, y), (int(14 + 40 * v), int(12 + 34 * v), int(20 + 52 * v), a))
    im.save(os.path.join(films.OUT, 'rika_dark.png'), optimize=True)
    print('rika_dark', len(done), 'pixels of hair')


if __name__ == '__main__':
    made = [geto_young(), riko(), kuroi(), toji(), kenjaku(), geto_zero(), nanami(), yuji_itadori(), kashimo(), yuta_okkotsu()]
    rika_dark()
    if len(sys.argv) > 1:
        films.preview(made, sys.argv[1])
    print(len(made), 'people')
