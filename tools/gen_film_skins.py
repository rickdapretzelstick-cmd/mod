#!/usr/bin/env python3
"""The fighters' looks for filming only (ShowcaseFilmClientTest): 64x64 player skins painted by rule, written to the test
resources. They are not in the mod's jar: in the game everyone keeps their own skin.

    python3 tools/gen_film_skins.py [preview.png]
"""
import os
import random
import sys

from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/gametest/resources/assets/jjk-test/textures/skins')
# Part -> (u, v, w, h, d) of its box; "o" parts are the outer layer.
BOX = {'head': (0, 0, 8, 8, 8), 'hat': (32, 0, 8, 8, 8), 'body': (16, 16, 8, 12, 4), 'jacket': (16, 32, 8, 12, 4),
       'rarm': (40, 16, 4, 12, 4), 'rsleeve': (40, 32, 4, 12, 4), 'larm': (32, 48, 4, 12, 4), 'lsleeve': (48, 48, 4, 12, 4),
       'rleg': (0, 16, 4, 12, 4), 'rpants': (0, 32, 4, 12, 4), 'lleg': (16, 48, 4, 12, 4), 'lpants': (0, 48, 4, 12, 4)}


class Skin:
    def __init__(self, name, slim=False):
        self.name, self.slim, self.im = name, slim, Image.new('RGBA', (64, 64), (0, 0, 0, 0))
        self.rnd = random.Random(name)

    def rect(self, part, face):
        u, v, w, h, d = BOX[part]
        if self.slim and 'arm' in part or self.slim and 'sleeve' in part:
            w = 3
        return {'top': (u + d, v, w, d), 'bottom': (u + d + w, v, w, d), 'right': (u, v + d, d, h), 'front': (u + d, v + d, w, h),
                'left': (u + d + w, v + d, d, h), 'back': (u + 2 * d + w, v + d, w, h)}[face]

    def px(self, part, face, x, y, c, shade=1.0):
        u, v, w, h = self.rect(part, face)
        if 0 <= x < w and 0 <= y < h:
            self.im.putpixel((u + x, v + y), tuple(max(0, min(255, int(((c >> s) & 255) * shade))) for s in (16, 8, 0)) + (255,))

    def fill(self, part, c, faces='top bottom right front left back', rows=None, noise=0.06, fold=0.0):
        """Cloth, skin or hair: a little grain, darker down the sides and toward the bottom, never flat."""
        for f in faces.split():
            u, v, w, h = self.rect(part, f)
            for y in range(h):
                if rows and not rows[0] <= y < rows[1]:
                    continue
                for x in range(w):
                    s = 1 + self.rnd.uniform(-noise, noise)
                    s *= {'top': 1.08, 'front': 1.0, 'back': 0.92, 'left': 0.9, 'right': 0.9, 'bottom': 0.7}[f]
                    if h > 4:
                        s *= 1.05 - 0.14 * y / h
                    if fold and (x * 3 + y * 5) % 7 == 0:
                        s *= 1 - fold
                    self.px(part, f, x, y, c, s)

    def arms(self, c, **k):
        self.fill('rarm', c, **k), self.fill('larm', c, **k)

    def legs(self, c, **k):
        self.fill('rleg', c, **k), self.fill('lleg', c, **k)

    def face(self, skin, eye, brow, white=0xF4F6FA, mouth=None, lash=None):
        self.fill('head', skin, noise=0.02)
        for x, side in ((1, 0), (5, 1)):
            self.px('head', 'front', x + side, 4, white)
            self.px('head', 'front', x + (1 - side), 4, eye) if side else self.px('head', 'front', x + 1, 4, eye)
            for i in (0, 1):
                self.px('head', 'front', x + i, 3, brow if lash is None else lash)
        for x in (3, 4):
            self.px('head', 'front', x, 6, mouth or skin, 0.78)
            self.px('head', 'front', x, 5, skin, 0.94)

    def hair(self, c, fringe, side=6, back=8, dark=None):
        """Under and over: ``fringe`` is how far down it hangs on each of the 8 columns of the face."""
        for part in ('head', 'hat'):
            over = part == 'hat'
            self.fill(part, c, 'top', noise=0.1)
            for x in range(8):
                n = fringe[x] - (0 if over else 1)
                for y in range(max(0, n)):
                    self.px(part, 'front', x, y, c, 1.08 - 0.05 * y + self.rnd.uniform(-0.09, 0.09))
            for f in ('right', 'left'):
                for x in range(8):
                    # (the front edge of each side is shorter: sideburns)
                    near = x if f == 'left' else 7 - x
                    n = min(8, side - (2 if near < 2 else 0) + self.rnd.choice((0, 0, 1)))
                    for y in range(n):
                        self.px(part, f, x, y, dark if dark and y > 2 else c, 0.95 - 0.04 * y + self.rnd.uniform(-0.08, 0.08))
            for x in range(8):
                for y in range(min(8, back + self.rnd.choice((-1, 0, 0)))):
                    self.px(part, 'back', x, y, dark if dark and y > 4 else c, 0.92 - 0.04 * y + self.rnd.uniform(-0.08, 0.08))

    def hands(self, skin):
        for a in ('rarm', 'larm'):
            self.fill(a, skin, 'right front left back', rows=(10, 12), noise=0.02)
            self.fill(a, skin, 'bottom', noise=0.02)

    def shoes(self, c, sole=0x15151A):
        for l in ('rleg', 'lleg'):
            self.fill(l, c, 'right front left back', rows=(10, 12))
            self.fill(l, sole, 'bottom')

    def belt(self, c, buckle=None):
        self.fill('body', c, 'right front left back', rows=(11, 12), noise=0.03)
        if buckle:
            self.px('body', 'front', 3, 11, buckle), self.px('body', 'front', 4, 11, buckle)

    def save(self):
        os.makedirs(OUT, exist_ok=True)
        self.im.save(os.path.join(OUT, self.name + '.png'))
        return self


PALE, TAN = 0xF3D3BC, 0xD9A47C


def gojo():
    s = Skin('gojo')
    s.face(0xF7DDCB, 0x4FC3FF, 0xE9F1FA, lash=0xDDE8F4)
    s.hair(0xF2F6FC, (4, 3, 4, 2, 3, 4, 3, 4), 6, 7, dark=0xD5DEEA)
    navy = 0x1C2036
    s.fill('body', navy, fold=0.12), s.arms(navy, fold=0.12), s.legs(0x14172A, fold=0.1)
    # The high collar, and the zip down it.
    for x in range(8):
        s.px('head', 'front', x, 7, navy, 1.2) if x not in (3, 4) else None
        for y in (0, 1):
            s.px('body', 'front', x, y, navy, 1.45)
    for y in range(12):
        s.px('body', 'front', 4, y, 0x0C0E1A)
    s.px('body', 'front', 2, 2, 0xC9A24A)
    s.hands(0xF7DDCB), s.shoes(0x0B0C14)
    return s.save()


def yuji(name='yuji', king=False):
    s = Skin(name)
    s.face(0xEFC6A4, 0xD01A20 if king else 0x7A4A22, 0x8E4A4A)
    s.hair(0xEE9C97, (4, 3, 2, 3, 2, 3, 3, 4), 5, 6, dark=0x5C3730)
    navy = 0x20233C
    s.fill('body', navy, fold=0.12), s.arms(navy, fold=0.12), s.legs(0x181A2C, fold=0.1)
    # The red hood lying round his neck and down his back.
    for p in ('body', 'jacket'):
        s.fill(p, 0xC92A32, 'top')
        for y in range(4 if p == 'jacket' else 3):
            for x in range(8):
                if y < 2 or x in (0, 1, 6, 7):
                    s.px(p, 'front', x, y, 0xC92A32, 1.0 - 0.07 * y)
                s.px(p, 'back', x, y, 0xB4242C, 1.0 - 0.06 * y)
        for f in ('left', 'right'):
            for x in range(4):
                s.px(p, f, x, 0, 0xB4242C), s.px(p, f, x, 1, 0xA01F27)
    for y in range(3, 11):
        s.px('body', 'front', 5, y, 0xC9A24A if y in (4, 7) else 0x12142A)
    s.hands(0xEFC6A4), s.shoes(0xB92830, 0xEDEDED)
    if king:
        ink = 0x1A0A0E
        # The marks: forehead, under the eyes, chin, and bands at the wrists.
        for x, y in ((3, 2), (4, 2), (0, 5), (1, 5), (6, 5), (7, 5), (2, 6), (5, 6), (3, 7), (4, 7), (0, 3), (7, 3)):
            s.px('head', 'front', x, y, ink)
        for f in ('left', 'right'):
            for x in range(1, 5):
                s.px('head', f, x, 5, ink)
        for a in ('rarm', 'larm'):
            for f in ('right', 'front', 'left', 'back'):
                for x in range(4):
                    s.px(a, f, x, 10, ink)
        for x, y in ((1, 4), (5, 4)):
            s.px('head', 'front', x + (1 if x == 1 else 0), y, 0xE8141C)
    return s.save()


def yuta():
    s = Skin('yuta')
    s.face(0xF1D6C4, 0x2B3A5C, 0x20222C)
    for x in (1, 2, 5, 6):
        s.px('head', 'front', x, 5, 0xCDA9A6)
    s.hair(0x1B1D27, (5, 4, 3, 2, 3, 3, 4, 5), 6, 8)
    white = 0xECEFF6
    s.fill('body', white, fold=0.1), s.arms(white, fold=0.1), s.legs(0x1A1C28, fold=0.1)
    for x in range(8):
        s.px('body', 'front', x, 0, 0xC8CDDA)
    for y in range(1, 11):
        s.px('body', 'front', 4, y, 0xAEB5C6)
        s.px('body', 'front', 2, y, 0xC9A24A) if y in (3, 6, 9) else None
    # The strap his sword hangs from.
    for i in range(12):
        x = 7 - i * 8 // 12
        s.px('body', 'front', x, i, 0x2A2C38), s.px('body', 'back', 7 - x, i, 0x2A2C38)
    s.belt(0x2A2C38), s.hands(0xF1D6C4), s.shoes(0xE4E6EE, 0x3A3C48)
    return s.save()


def hakari():
    s = Skin('hakari')
    s.face(0xE3B08A, 0x2A1E1A, 0x231A18)
    for x in range(2, 6):
        s.px('head', 'front', x, 5, 0x5A4034) if x in (2, 5) else None
    s.px('head', 'front', 3, 7, 0x4A342A), s.px('head', 'front', 4, 7, 0x4A342A)
    s.hair(0xD9C08A, (3, 2, 2, 1, 1, 2, 2, 3), 5, 6, dark=0x2A2224)
    s.fill('body', 0xF0EDE6, fold=0.08), s.arms(0x3A2A58, fold=0.14), s.legs(0x1B1A24, fold=0.1)
    # The jacket hanging open over a white shirt, a gold chain.
    for p in ('body', 'jacket'):
        for y in range(12):
            for x in (0, 1, 6, 7):
                s.px(p, 'front', x, y, 0x3A2A58, 1.12 - 0.03 * y)
        s.fill(p, 0x34264F, 'back left right top', fold=0.12)
    for x, y in ((2, 1), (3, 2), (4, 2), (5, 1)):
        s.px('body', 'front', x, y, 0xF0C040)
    s.belt(0x15131C, 0xF0C040), s.hands(0xE3B08A), s.shoes(0xF0EDE6, 0x7A2FA0)
    return s.save()


def ryu():
    s = Skin('ryu')
    s.face(TAN, 0x2C5C9C, 0x15161C)
    s.hair(0x16181F, (3, 3, 4, 4, 4, 4, 3, 3), 5, 6)
    # The pompadour: lit along the roll.
    for x in range(1, 7):
        s.px('hat', 'front', x, 1, 0x3C4252), s.px('hat', 'top', x, 6, 0x343A4A)
    s.fill('body', TAN, noise=0.03), s.arms(TAN, noise=0.03), s.legs(0x26364E, fold=0.12)
    for x, y in ((3, 2), (4, 2), (3, 5), (4, 5), (3, 7), (4, 7), (1, 3), (6, 3), (2, 3), (5, 3)):
        s.px('body', 'front', x, y, TAN, 0.84)
    # A sleeveless dark vest, open.
    for p in ('body', 'jacket'):
        for y in range(11):
            for x in (0, 1, 6, 7):
                s.px(p, 'front', x, y, 0x232733, 1.15 - 0.03 * y)
        s.fill(p, 0x20242F, 'back left right top', fold=0.1)
    s.belt(0x4A2F1E, 0xD8D8E0), s.shoes(0x101218)
    for a in ('rarm', 'larm'):
        s.fill(a, 0xE8E4DA, 'right front left back', rows=(8, 10), noise=0.04)
    return s.save()


def miwa():
    s = Skin('miwa', slim=True)
    s.face(0xF9E0D0, 0x3F78C8, 0x5C86C4, lash=0x3A5688)
    blue = 0x86AEE4
    s.hair(blue, (6, 4, 3, 3, 3, 3, 4, 6), 8, 8)
    suit = 0x1B1D28
    s.fill('body', suit, fold=0.1), s.arms(suit, fold=0.1), s.legs(0x171922, fold=0.08)
    # White shirt and a dark tie in the V of the jacket.
    for y in range(5):
        for x in range(8):
            if abs(x - 3.5) < 3 - y * 0.6:
                s.px('body', 'front', x, y, 0xF4F6FA, 1 - 0.03 * y)
    for y in range(1, 5):
        s.px('body', 'front', 3, y, 0x23305A), s.px('body', 'front', 4, y, 0x1C2648)
    s.px('body', 'front', 4, 7, 0x8890A8)
    # Her long hair down her back.
    for p in ('body', 'jacket'):
        for y in range(8 if p == 'body' else 7):
            for x in range(1 if y > 4 else 0, 7 if y > 4 else 8):
                s.px(p, 'back', x, y, blue, 0.92 - 0.03 * y + s.rnd.uniform(-0.07, 0.07))
    for a in ('rarm', 'larm'):
        s.fill(a, 0xF4F6FA, 'right front left back', rows=(9, 10), noise=0.02)
    s.hands(0xF9E0D0), s.shoes(0x0D0E14)
    return s.save()


def preview(skins, out):
    """Front and back of each, put together flat."""
    sheet = Image.new('RGBA', (len(skins) * 40, 36), (92, 98, 112, 255))
    for i, s in enumerate(skins):
        for j, f in enumerate(('front', 'back')):
            x0 = i * 40 + 2 + j * 19
            aw = 3 if s.slim else 4
            for part, over, x, y in (('body', 'jacket', 4, 8), ('rarm', 'rsleeve', 4 - aw if f == 'front' else 12, 8), ('larm', 'lsleeve', 12 if f == 'front' else 4 - aw, 8),
                                     ('rleg', 'rpants', 4 if f == 'front' else 8, 20), ('lleg', 'lpants', 8 if f == 'front' else 4, 20), ('head', 'hat', 4, 0)):
                for p in (part, over):
                    u, v, w, h = s.rect(p, f)
                    t = s.im.crop((u, v, u + w, v + h))
                    sheet.paste(t, (x0 + x, 2 + y), t)
    sheet.resize((sheet.width * 7, sheet.height * 7), Image.NEAREST).convert('RGB').save(out)


if __name__ == '__main__':
    made = [gojo(), yuji(), yuji('sukuna', True), yuta(), hakari(), ryu(), miwa()]
    if len(sys.argv) > 1:
        preview(made, sys.argv[1])
    print('wrote', len(made), 'film skins')
