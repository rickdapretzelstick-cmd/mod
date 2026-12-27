#!/usr/bin/env python3
"""The people and things of the sanctums' scenes (docs/SANCTUMS_PROMPT.md): the looks of our own unnamed people, and the props
only a scene has. Run: python3 tools/gen_sanctum_assets.py [preview.png]"""
import json
import os
import random
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_film_skins as films  # noqa: E402
from gen_film_skins import Skin  # noqa: E402

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
films.OUT = os.path.join(ASSETS, 'textures/entity/sanctum')


# ------------------------------------------------------------------ The Old Collection: three students, all grown
def student_a():
    """She found it: a long dark plait of hair, a cream cardigan over a dark green dress."""
    s = Skin('student_a', slim=True)
    s.face(0xE9C3A2, 0x4A3222, 0x2C1E1A)
    s.hair(0x33211D, (5, 3, 2, 1, 2, 2, 3, 5), 8, 8)
    for y in range(0, 9):
        for x in (3, 4, 5):
            s.px('jacket', 'back', x, y, 0x33211D, 0.95 - 0.03 * y)
    green, cream = 0x2F4A3E, 0xE6D8BC
    s.fill('body', green, fold=0.1), s.fill('jacket', cream, 'right left back', fold=0.1), s.arms(cream, fold=0.12)
    for y in range(12):
        for x in (0, 1, 6, 7):
            s.px('jacket', 'front', x, y, cream, 1.0 - 0.02 * y)
    s.legs(0x26242C, fold=0.08)
    for l in ('rpants', 'lpants'):
        s.fill(l, green, 'right front left back', rows=(0, 5), fold=0.12)
    s.hands(0xE9C3A2), s.shoes(0x5A3626)
    return s.save()


def student_b():
    """He laughs when he is nervous: curly fair hair, round glasses, a rust-red jumper."""
    s = Skin('student_b')
    s.face(0xF2CFB4, 0x3F6A8C, 0xA9783E)
    # (Thin wire: beside the eyes, and over the nose.)
    for x in (0, 3, 4, 7):
        s.px('hat', 'front', x, 4, 0x6E5A3C)
    s.hair(0xC99A55, (3, 3, 2, 3, 2, 3, 2, 3), 5, 6, dark=0xA87A3C)
    red = 0x9C4A2C
    s.fill('body', red, noise=0.1, fold=0.06), s.arms(red, noise=0.1, fold=0.06), s.legs(0x3C4458, fold=0.1)
    for x in range(8):
        s.px('body', 'front', x, 10, 0x7C3820), s.px('body', 'front', x, 11, 0x7C3820)
    for x in (2, 3, 4, 5):
        s.px('body', 'front', x, 0, 0xF1EEE6)
    s.hands(0xF2CFB4), s.shoes(0xD8D2C4, 0x6A665C)
    return s.save()


def student_c():
    """He wants it gone: dark skin, close-cropped hair, a grey coat buttoned to the neck."""
    s = Skin('student_c')
    s.face(0x8A5A3C, 0x2A1A14, 0x1C1412, mouth=0x7A4A32)
    s.hair(0x1C1614, (1, 1, 1, 1, 1, 1, 1, 1), 3, 4)
    coat = 0x5A5F68
    s.fill('body', coat, fold=0.1), s.arms(coat, fold=0.1), s.legs(0x24262E, fold=0.08)
    for part in ('jacket',):
        s.fill(part, coat, 'right front left back', fold=0.1)
        for y in range(12):
            s.px(part, 'front', 4, y, 0x3E424A)
            if y % 3 == 1:
                s.px(part, 'front', 3, y, 0xC8B070)
        for x in range(8):
            s.px(part, 'front', x, 0, 0x7A2E36), s.px(part, 'front', x, 1, 0x8C3640)
            s.px(part, 'back', x, 0, 0x7A2E36)
    for l in ('rpants', 'lpants'):
        s.fill(l, coat, 'right front left back', rows=(0, 4), fold=0.1)
    s.hands(0x8A5A3C), s.shoes(0x17161A)
    return s.save()


# ------------------------------------------------------------------ Evening Line Station: her, and the rest of the train
def commuter_her():
    """Always a book: a mustard coat to the knee, a teal scarf, dark red hair to the shoulder."""
    s = Skin('commuter_her', slim=True)
    s.face(0xF0CDB2, 0x3E6B58, 0x5A2A20, lash=0x3A1C18)
    s.hair(0x7A3426, (5, 3, 2, 2, 1, 2, 4, 6), 8, 8, dark=0x5E2619)
    coat, teal = 0xD49A2C, 0x1F7A78
    s.fill('body', coat, fold=0.08), s.fill('jacket', coat, 'right left front back', fold=0.1), s.arms(coat, fold=0.1), s.legs(0x2A2A36, fold=0.06)
    for y in range(3, 12):
        s.px('jacket', 'front', 4, y, 0xA87418)
        if y % 3 == 1:
            s.px('jacket', 'front', 5, y, 0x4A3010)
    for l in ('rpants', 'lpants'):
        s.fill(l, coat, 'right front left back', rows=(0, 6), fold=0.12)
    for face, w in (('front', 8), ('back', 8), ('right', 4), ('left', 4)):
        for x in range(w):
            for y in (0, 1):
                s.px('jacket', face, x, y, teal, 1.0 - 0.12 * ((x + y) % 3 == 0) - 0.08 * y)
    for y in range(2, 7):
        s.px('jacket', 'front', 2, y, teal, 0.92), s.px('jacket', 'front', 1, y, teal, 1.04 if y % 2 else 0.86)
    s.hands(0xF0CDB2), s.shoes(0x6A3A22)
    return s.save()


def commuter(name, slim, skin, eye, brow, hair, fringe, sides, coat, legs, shirt, shoes, long=False, tie=None):
    s = Skin(name, slim=slim)
    s.face(skin, eye, brow)
    s.hair(hair, fringe, *sides)
    s.fill('body', coat, fold=0.1), s.fill('jacket', coat, 'right left back', fold=0.1), s.arms(coat, fold=0.1), s.legs(legs, fold=0.08)
    for y in range(6):
        for x in range(3 - (y < 2), 5 + (y < 2)):
            s.px('body', 'front', x, y, shirt)
        if tie:
            s.px('body', 'front', 4, y, tie)
    if long:
        for l in ('rpants', 'lpants'):
            s.fill(l, coat, 'right front left back', rows=(0, 5), fold=0.12)
    s.hands(skin), s.shoes(shoes)
    return s.save()


def commuters():
    """Three grown people on their way home, who want off this train."""
    return [commuter('commuter_a', False, 0xD9A67E, 0x3A2A1E, 0x2A2420, 0x8A8780, (2, 1, 1, 1, 1, 1, 2, 2), (4, 5), 0x2E3440, 0x2A2E38, 0xE8E6DE, 0x1C1A1A, tie=0x7A2A2E),
            commuter('commuter_b', True, 0x9A6A48, 0x2A1C14, 0x1E1612, 0x201816, (2, 2, 1, 1, 1, 1, 2, 3), (6, 7), 0x6E2F3C, 0x33303A, 0xD8CFC0, 0x2A2022, long=True),
            commuter('commuter_c', False, 0xEFCDB4, 0x4A5A3A, 0x6A4A2A, 0x6A4626, (3, 3, 2, 2, 2, 3, 3, 3), (5, 6), 0x4A5E46, 0x4C4438, 0xC8B48A, 0x4A3626)]


# ------------------------------------------------------------------ The Broken Mile: her, and what waits there
def mile_her():
    """She lights the lanterns: a grown woman in a red raincoat to the knee, its hood down, short black hair, yellow boots."""
    s = Skin('mile_her', slim=True)
    s.face(0xE2B48E, 0x5A3A22, 0x1E1614, lash=0x1A1210)
    s.hair(0x1D1A20, (3, 2, 1, 1, 2, 3, 4, 5), 6, 7, dark=0x141218)
    red, dark = 0xC4262E, 0x8E1820
    s.fill('body', red, fold=0.05), s.fill('jacket', red, 'right left front back', fold=0.07), s.arms(red, fold=0.07), s.legs(0x2C3444, fold=0.06)
    for y in range(12):
        s.px('jacket', 'front', 4, y, dark)
        if y % 3 == 1:
            s.px('jacket', 'front', 3, y, 0xF0E2C0)
    # (The hood, folded down between the shoulders.)
    for x in range(1, 7):
        for y in range(4):
            s.px('jacket', 'back', x, y, dark, 1.12 - 0.09 * y)
    for x in (0, 1, 2, 5, 6, 7):
        s.px('jacket', 'front', x, 0, dark, 1.1)
    for l in ('rpants', 'lpants'):
        s.fill(l, red, 'right front left back', rows=(0, 6), fold=0.1)
    s.hands(0xE2B48E), s.shoes(0xE0B030, 0x9A7418)
    return s.save()


# ------------------------------------------------------------------ Seven Palms: two friends, four who wish they had stayed home
def palm_people():
    """All grown. A tall easy man in a flowered shirt; a woman in a white sundress and a straw hat; and the hired help: dark caps
    and scarves over the face, short sleeves, tattooed in plain bands."""
    made = []
    s = Skin('palm_one')
    s.face(0xB87E58, 0x3A2A1E, 0x1E1614), s.hair(0x2A1E1A, (2, 1, 1, 1, 1, 1, 1, 2), 3, 4)
    shirt = 0xE0683C
    s.fill('body', 0xF2EEE4), s.fill('jacket', shirt, 'right left front back', fold=0.05), s.arms(0xB87E58), s.legs(0xD8CDB0, fold=0.05)
    for a in ('rsleeve', 'lsleeve'):
        s.fill(a, shirt, 'top right front left back', rows=(0, 5), fold=0.05)
    for part in ('jacket', 'rsleeve', 'lsleeve'):
        for face in 'front back right left'.split():
            for i in range(7):
                x, y = s.rnd.randrange(8), s.rnd.randrange(12 if part == 'jacket' else 5)
                s.px(part, face, x, y, 0xF8E6B0), s.px(part, face, x + 1, y, 0x3E8E6A)
    for y in range(12):
        s.px('jacket', 'front', 3, y, 0xF2EEE4), s.px('jacket', 'front', 4, y, 0xE4DECF)
    for l in ('rleg', 'lleg'):
        s.fill(l, 0xB87E58, 'right front left back', rows=(7, 12))
    s.shoes(0x5A3E28)
    made.append(s.save())
    s = Skin('palm_two', slim=True)
    s.face(0xF0CDB2, 0x3E6A5A, 0x5A3A22, lash=0x3A2418), s.hair(0x6E4426, (0, 1, 1, 1, 1, 1, 1, 0), 8, 9)
    straw = 0xE4C67C
    s.fill('hat', straw, 'top', noise=0.1)
    for f in 'front back right left'.split():
        for x in range(8):
            s.px('hat', f, x, 0, straw), s.px('hat', f, x, 1, 0x3C6EA8), s.px('hat', f, x, 2, straw, 0.88)
    s.fill('body', 0xF6F4EE, fold=0.04), s.fill('jacket', 0xF6F4EE, 'right left front back', fold=0.06), s.arms(0xF0CDB2), s.legs(0xF0CDB2)
    for l in ('rpants', 'lpants'):
        s.fill(l, 0xF6F4EE, 'right front left back', rows=(0, 7), fold=0.1)
        for f in 'right front left back'.split():
            for x in range(4):
                s.px(l, f, x, 6, 0x8FB8DC)
    for x in (3, 4):
        s.px('jacket', 'front', x, 0, 0xF0CDB2)
    s.shoes(0xC49A62)
    made.append(s.save())
    for name, skin, vest, cap, scarf in (('palm_oar', 0xC99468, 0x32363E, 0x1C1E24, 0x8E2C2C), ('palm_net', 0x8E6242, 0x4A3A34, 0x2A2018, 0x2E4A56), ('palm_three', 0xE2BA98, 0x2C3A34, 0x16201C, 0x5A5A60), ('palm_four', 0x74503A, 0x5A5648, 0x22201A, 0x6A4A20)):
        s = Skin(name)
        s.face(skin, 0x1E1814, 0x1A1410), s.hair(0x1A1614, (1, 1, 1, 1, 1, 1, 1, 1), 3, 4)
        s.fill('hat', cap, 'top', noise=0.05)
        for f in 'front back right left'.split():
            for x in range(8):
                for y in range(2 if f == 'front' else 3):
                    s.px('hat', f, x, y, cap, 1.05 - 0.05 * y)
                for y in (5, 6, 7):
                    s.px('hat', f, x, y, scarf, 1.05 - 0.07 * (y - 5) - 0.12 * ((x + y) % 3 == 0))
        s.fill('body', vest, fold=0.08), s.fill('jacket', vest, 'right left front back', fold=0.1), s.arms(skin), s.legs(0x2A2C32, fold=0.07)
        for a in ('rarm', 'larm'):
            s.fill(a, vest, 'top right front left back', rows=(0, 3), fold=0.06)
            for f in 'right front left back'.split():
                for x in range(4):
                    s.px(a, f, x, 6, 0x2A3A44), s.px(a, f, x, 8, 0x2A3A44)
        s.shoes(0x18181C)
        made.append(s.save())
    return made


def plain(name, base, grain=0.06, line=None):
    r, im = random.Random(name), Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            k = 1 + r.uniform(-grain, grain) - (0.12 if line and x % line == 0 else 0)
            im.putpixel((x, y), tuple(max(0, min(255, int((base >> c & 255) * k))) for c in (16, 8, 0)) + (255,))
    texture(name, im)


def palm_things():
    """An oar (as it is swung), the dark glasses in the hand, and the blindfold folded on a table."""
    A = 'src/main/resources/assets/jjk/'
    plain('oar_wood', 0xB98A54, 0.08, 4), plain('oar_blue', 0x3E7FB4, 0.06), plain('shade_glass', 0x14161E, 0.1), plain('shade_wire', 0x2C2E36, 0.05), plain('cloth_black', 0x17181D, 0.14, 5)
    # (Held by its end, the blade up: along the item's own y.)
    model('oar', [cube([7.3, -4, 7.3], [8.7, 20, 8.7], 'a'), cube([5.4, 18, 7.6], [10.6, 30, 8.4], 'b'), cube([6.2, 29.9, 7.65], [9.8, 31.4, 8.35], 'b'), cube([6.6, -5, 7], [9.4, -4, 9], 'a')], a='oar_wood', b='oar_blue')
    model('shades', [cube([2.6, 6.6, 7.7], [7, 10, 8.1], 'a'), cube([9, 6.6, 7.7], [13.4, 10, 8.1], 'a'), cube([7, 9, 7.6], [9, 9.6, 8.1], 'b'),
                     cube([2.3, 9, 8.1], [2.8, 9.6, 15], 'b'), cube([13.2, 9, 8.1], [13.7, 9.6, 15], 'b')], a='shade_glass', b='shade_wire')
    model('folded_cloth', [cube([3.5, 0, 5], [12.5, 1.1, 11], 'a'), cube([3.8, 1.1, 5.2], [12.3, 2.1, 10.7], 'a'), cube([3.6, 2.1, 5.1], [12.0, 2.9, 10.9], 'a'), cube([12.0, 0.4, 6.2], [14.6, 0.9, 7.6], 'a')], a='cloth_black')
    for name, shown in (('oar', {'thirdperson_righthand': {'rotation': [0, 0, 0], 'translation': [0, 5, 1], 'scale': [1.1, 1.1, 1.1]}}),
                        ('shades', {'thirdperson_righthand': {'rotation': [70, 0, 0], 'translation': [0, 1.5, 0.5], 'scale': [0.55, 0.55, 0.55]}})):
        p = A + f'models/item/sanctum/{name}.json'
        with open(p) as f:
            d = json.load(f)
        d['display'] = shown
        save(d, 'models/item/sanctum', name + '.json')


def lesson_rival():
    """The one across the clearing: a tall figure in a long ash-grey coat, hood up, a plain white mask with one dark slit."""
    s = Skin('lesson_rival')
    s.fill('head', 0x2A2A30, noise=0.04), s.fill('hat', 0x5A5D66, 'top right left back', fold=0.08)
    for y in range(1, 8):
        for x in range(1, 7):
            s.px('head', 'front', x, y, 0xE9E6DE, 1.04 - 0.03 * y)
    for x in range(1, 7):
        s.px('head', 'front', x, 4, 0x16141A)
    for x in range(8):
        s.px('hat', 'front', x, 0, 0x4C4F58)
    for y in range(8):
        s.px('hat', 'front', 0, y, 0x4C4F58), s.px('hat', 'front', 7, y, 0x4C4F58)
    coat, dark = 0x646872, 0x3C3F48
    s.fill('body', dark, fold=0.05), s.fill('jacket', coat, 'right left front back', fold=0.1), s.arms(coat, fold=0.1), s.legs(0x26272E, fold=0.05)
    for y in range(12):
        s.px('jacket', 'front', 3, y, dark), s.px('jacket', 'front', 4, y, dark, 0.8)
    for l in ('rpants', 'lpants'):
        s.fill(l, coat, 'right front left back', rows=(0, 9), fold=0.12)
    s.hands(0x1E1E24), s.shoes(0x1B1B20)
    return s.save()


def crossing_foe():
    """The one at the crossing: tall, unhurried; ash hair swept straight back, a long wine-red coat open over
    black. Grown; nobody's likeness."""
    s = Skin('crossing_foe')
    s.face(0xCFA184, 0xB8862E, 0x8A8782, mouth=0x8C5A4A)
    s.hair(0xA9A6A0, (1, 0, 0, 1, 1, 0, 0, 1), 4, 7, dark=0x7E7B76)
    coat, black = 0x5A1E28, 0x1C1B20
    s.fill('body', black, fold=0.06), s.fill('jacket', coat, 'right left back', fold=0.12), s.arms(coat, fold=0.12), s.legs(black, fold=0.06)
    for y in range(12):
        for x in (0, 1, 6, 7):
            s.px('jacket', 'front', x, y, coat, 1.0 - 0.02 * y)
        s.px('jacket', 'front', 2, y, 0xB08A4A, 0.95)
        s.px('jacket', 'front', 5, y, 0xB08A4A, 0.95)
    for l in ('rpants', 'lpants'):
        s.fill(l, coat, 'right left back', rows=(0, 9), fold=0.12)
    s.hands(0xCFA184), s.shoes(0x121216)
    return s.save()


def court_foe():
    """The one in the court: long black hair, a high-collared coat the green of old bronze, bone buttons, pale eyes. Grown;
    nobody's likeness."""
    s = Skin('court_foe')
    s.face(0xD8BCA4, 0x6FE0B0, 0x1A1C20, mouth=0x8A5A58)
    s.hair(0x17191E, (4, 2, 1, 1, 0, 1, 3, 5), 8, 8, dark=0x0C0D10)
    coat, dark = 0x2C4A40, 0x14201D
    s.fill('body', dark, fold=0.06), s.fill('jacket', coat, fold=0.12), s.arms(coat, fold=0.12), s.legs(dark, fold=0.08)
    s.fill('jacket', 0x0E0F13, 'back', rows=(0, 7), fold=0.15)
    for y in range(12):
        s.px('jacket', 'front', 4, y, dark, 1.0)
        if y % 3 == 1:
            s.px('jacket', 'front', 3, y, 0xE4DAC2)
    for x in range(8):
        s.px('jacket', 'front', x, 0, 0x3E6A5A), s.px('jacket', 'front', x, 8, 0x5A3A22)
    for l in ('rpants', 'lpants'):
        s.fill(l, coat, 'right left back', rows=(0, 8), fold=0.14)
    s.hands(0xD8BCA4), s.shoes(0x0E1012)
    return s.save()


def lesson_wounds():
    """What the fight did to whoever wears it, over any skin: cloth torn open, dirt, dried blood round the tears. And the same as
    light, for when it mends."""
    rnd = random.Random(41)
    hurt, light = Image.new('RGBA', (64, 64), (0, 0, 0, 0)), Image.new('RGBA', (64, 64), (0, 0, 0, 0))
    s = Skin('x')

    def put(part, face, x, y, c, a, glow=0):
        u, v, w, h = s.rect(part, face)
        if 0 <= x < w and 0 <= y < h:
            if a >= hurt.getpixel((u + x, v + y))[3]:
                hurt.putpixel((u + x, v + y), (c >> 16 & 255, c >> 8 & 255, c & 255, a))
            if glow > light.getpixel((u + x, v + y))[3]:
                light.putpixel((u + x, v + y), (200, 240, 255, glow))

    def tear(part, face, x, y, dx, dy, n):
        for i in range(n):
            px, py = round(x + dx * i), round(y + dy * i)
            for a in (-1, 0, 1):
                for b in (-1, 0, 1):
                    if a or b:
                        put(part, face, px + a, py + b, 0x5A1418 if rnd.random() < 0.7 else 0x3A1012, rnd.choice((0, 120, 170)), 70)
            put(part, face, px, py, 0x240A0C, 235, 255)

    tear('jacket', 'front', 1, 1, 0.75, 1, 8), tear('jacket', 'front', 6, 8, -0.6, 0.5, 4), tear('jacket', 'back', 6, 1, -0.6, 1, 8)
    tear('rsleeve', 'front', 0, 3, 0.7, 0.8, 4), tear('rsleeve', 'right', 1, 6, 0.5, 0.9, 4), tear('lsleeve', 'front', 3, 1, -0.6, 0.9, 5), tear('lsleeve', 'left', 2, 7, -0.5, 0.8, 3)
    tear('rpants', 'front', 0, 4, 0.7, 0.8, 4), tear('lpants', 'front', 3, 1, -0.5, 1, 6), tear('lpants', 'left', 1, 5, 0.6, 0.8, 3)
    tear('hat', 'front', 6, 1, -0.4, 1, 3), tear('hat', 'left', 1, 2, 0.6, 0.7, 3)
    for y in range(5, 8):
        put('hat', 'front', 6, y, 0x5A1418, 170 - 20 * (y - 5), 60)
    put('hat', 'front', 2, 7, 0x5A1418, 150, 60)
    for part in ('jacket', 'rsleeve', 'lsleeve', 'rpants', 'lpants'):
        for face in 'front back right left'.split():
            for _ in range(16):
                put(part, face, rnd.randrange(8), rnd.randrange(12), 0x2E2620, rnd.choice((60, 90, 120)))
    hurt.save(os.path.join(films.OUT, 'lesson_wounds.png')), light.save(os.path.join(films.OUT, 'lesson_mending.png'))
    leaf = Image.new('RGBA', (8, 8), (0, 0, 0, 0))
    for y in range(8):
        for x in range(8):
            if abs(x - y) <= 1.6 - abs(x + y - 7) / 5 * 0.9 + 0.4:
                f = 1.15 if x == y else rnd.uniform(0.8, 1)
                leaf.putpixel((x, y), (min(255, int(190 * f)), int(128 * f), int(58 * f), 255))
    leaf.save(os.path.join(films.OUT, 'lesson_leaf.png'))


def save(data, *path):
    path = os.path.join(ASSETS, *path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(data, f, separators=(',', ':'))
        f.write('\n')


def texture(name, im):
    path = os.path.join(ASSETS, 'textures/item/sanctum', name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path)


def paper(name, base, ink, seed, seal=False):
    """Old paper, stained and creased, with columns of writing nobody could read: strokes, not letters."""
    r, im = random.Random(seed), Image.new('RGBA', (32, 32))
    for x in range(32):
        for y in range(32):
            k = 1 + r.uniform(-0.05, 0.05) - 0.10 * ((x * 5 + y * 3) % 23 == 0) - 0.08 * (y % 11 == 0)
            if (x - 23) ** 2 + (y - 9) ** 2 < 30 + r.randint(-6, 6):
                k -= 0.12
            im.putpixel((x, y), tuple(max(0, min(255, int((base >> c & 255) * k))) for c in (16, 8, 0)) + (255,))
    for col in (4, 11, 18, 25):
        for y in range(3, 29):
            for x in range(col, col + 4):
                if r.random() < (0.42 if (y // 4 + x) % 3 else 0.12):
                    im.putpixel((x, y), (ink >> 16, ink >> 8 & 255, ink & 255, 255))
    if seal:
        for x in range(9, 23):
            for y in range(9, 23):
                d = max(abs(x - 15.5), abs(y - 15.5))
                if d > 5 or r.random() < 0.55:
                    im.putpixel((x, y), (168, 32, 30, 255))
    texture(name, im)


def cord():
    im = Image.new('RGBA', (32, 32))
    for x in range(32):
        for y in range(32):
            k = 0.75 + 0.25 * ((x + y) % 4 < 2)
            im.putpixel((x, y), (int(122 * k), int(30 * k), int(34 * k), 255))
    texture('cord', im)


def cube(lo, hi, tex, turn=None):
    e = {'from': lo, 'to': hi, 'faces': {f: {'uv': [0, 0, 16, 16], 'texture': '#' + tex} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}
    if turn:
        e['rotation'] = {'origin': [8, 8, 8], 'axis': turn[0], 'angle': turn[1]}
    return e


def model(name, elements, **tex):
    t = {k: 'jjk:item/sanctum/' + v for k, v in tex.items()}
    save({'textures': dict(t, particle=t['a']), 'elements': elements}, 'models/item/sanctum', name + '.json')
    save({'model': {'type': 'minecraft:model', 'model': 'jjk:item/sanctum/' + name}}, 'items', name + '.json')


def bundle():
    """Five wrappings, one inside the other: each thinner, turned a little against the one over it, tied its own way."""
    papers = ('paper_a', 'paper_b', 'paper_c', 'paper_b', 'paper_seal')
    for i, p in enumerate(papers):
        w, h, l = 3.9 - 0.62 * i, 3.0 - 0.45 * i, 7.2 - 0.75 * i
        a = (22.5, 0, -22.5, 0, 22.5)[i] / 3
        lo, hi = [8 - w, 8 - h, 8 - l], [8 + w, 8 + h, 8 + l]
        parts = [cube(lo, hi, 'a'), cube([8 - w * 0.72, 8 - h - 0.35, 8 - l * 0.96], [8 + w * 0.72, 8 + h + 0.35, 8 + l * 0.96], 'a')]
        for z in ((-0.5, 0.45) if i % 2 == 0 else (0.0,)):
            parts.append(cube([8 - w - 0.25, 8 - h - 0.5, 8 + z * l - 0.35], [8 + w + 0.25, 8 + h + 0.5, 8 + z * l + 0.35], 'c'))
        if i < 4:
            parts.append(cube([7.65, 8 - h - 0.5, 8 - l - 0.25], [8.35, 8 + h + 0.5, 8 + l + 0.25], 'c'))
        if i in (0, 2, 4):
            parts.append(cube([8 - w * 0.55, 8 + h + 0.36, 8 - w * 0.55], [8 + w * 0.55, 8 + h + 0.62, 8 + w * 0.55], 's'))
        for e in parts:
            e['rotation'] = {'origin': [8, 8, 8], 'axis': 'y', 'angle': round(a, 2)}
        model(f'bundle_{i}', parts, a=p, c='cord', s='paper_seal')
    # A sheet once it is off: three folds of it, never flat.
    for n, p in (('a', 'paper_a'), ('b', 'paper_b'), ('c', 'paper_c')):
        model('sheet_' + n, [dict(cube([1, 7.9, 0], [6.2, 8.1, 16], 'a'), rotation={'origin': [6.2, 8, 8], 'axis': 'z', 'angle': -16}),
                             cube([6.2, 7.9, 0.5], [10.4, 8.1, 15.5], 'a'),
                             dict(cube([10.4, 7.9, 0], [15, 8.1, 16], 'a'), rotation={'origin': [10.4, 8, 8], 'axis': 'z', 'angle': 24})], a=p)


def solids():
    """What the scenes' cut things are made of (client/sanctum/Solid): bark-stripped wood, straw, rope, a fresh cut; each 32 x 128."""
    r = np.random.default_rng(12)
    im = np.zeros((128, 128, 3))
    y, x = np.mgrid[0:128, 0:32]
    lines = np.repeat(r.random((1, 32)), 128, 0) * 0.5 + 0.5 * np.repeat(np.repeat(r.random((16, 32)), 8, 0), 1, 1)
    im[:, :32] = np.array([150, 112, 70]) * (0.74 + 0.42 * lines)[..., None] * (1 - 0.35 * ((x + (y // 40) * 7) % 19 == 0))[..., None]
    straw = np.repeat(r.random((32, 32)), 4, 0)
    im[:, 32:64] = np.array([212, 178, 92]) * (0.66 + 0.5 * straw)[..., None] * (1 - 0.3 * (y % 32 < 1))[..., None]
    im[:, 64:96] = np.array([128, 92, 54]) * (0.7 + 0.4 * (((x + y * 2) % 6) / 5))[..., None]
    d = np.hypot(x - 15.5, (y % 32) - 15.5)
    im[:, 96:] = np.array([226, 194, 140]) * (0.86 + 0.14 * np.sin(d * 1.7 + 0.6 * np.sin(np.arctan2(y % 32 - 15.5, x - 15.5) * 3)))[..., None] * (1 - 0.3 * (d < 1.4))[..., None]
    im *= 0.94 + 0.12 * r.random((128, 128, 1))
    Image.fromarray(np.clip(im, 0, 255).astype(np.uint8)).convert('RGBA').save(os.path.join(ASSETS, 'textures/entity/sanctum/solids.png'))


def finger_held():
    """The finger as the scene shows it in the hand: between the fingertips, its face to whoever looks at them."""
    import json
    A = 'src/main/resources/assets/jjk/'
    json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjk:item/cursed_finger'}, 'display': {
        'thirdperson_righthand': {'rotation': [0, 0, 45], 'translation': [0, 0, 0.6], 'scale': [0.42, 0.42, 0.42]}}},
        open(A + 'models/item/sanctum/finger_held.json', 'w'), indent=2)
    json.dump({'model': {'type': 'minecraft:model', 'model': 'jjk:item/sanctum/finger_held'}}, open(A + 'items/finger_held.json', 'w'), indent=2)


if __name__ == '__main__':
    made = [student_a(), student_b(), student_c(), commuter_her(), *commuters(), mile_her(), lesson_rival(), *palm_people()]
    palm_things()
    lesson_wounds()
    paper('paper_a', 0xC9B07E, 0x4A3A2A, 3)
    paper('paper_b', 0xB89A68, 0x3A2C22, 5)
    paper('paper_c', 0xD6C498, 0x5A2A24, 8)
    paper('paper_seal', 0xD9CBA2, 0x6A1C1C, 13, seal=True)
    cord()
    bundle()
    finger_held()
    solids(), crossing_foe(), court_foe()
    if len(sys.argv) > 1:
        films.preview(made, sys.argv[1])
    print('sanctum assets written')
