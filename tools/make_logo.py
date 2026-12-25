#!/usr/bin/env python3
"""The CurseForge logo: one block head, half Gojo and half Sukuna, cut in two by one purple slash, over the name.
  release/curseforge/logo.png 400x400 (and logo_1024.png for anywhere bigger). Drawn at 1024 and scaled down.
  release/curseforge/banner.png 1400x400, the two of them either side of the name, for the top of the description.
  src/main/resources/assets/jjk/icon.png 128x128, the logo in the mod list.
    python3 tools/make_logo.py"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_avatar import ROOT, TITLE  # noqa: E402

S = 1024
CELL = 80                        # one pixel of the face
FX, FY = (S - 8 * CELL) // 2, 58  # the face's corner
# The faces, 8x8, painted for this size (H hair, h its shade, S skin, s its shade, W eye white, I iris, B brow, M marks).
GOJO = ["HHHHHHHH", "HHhHHHhH", "HhHHhHHH", "HSBBSBBH", "SSWISSIW", "SSSSSSSS", "SSSSsSSS", "CCSSSSCC"]
KING = ["RRRRRRRR", "RrRRRrRR", "RRrMMRrR", "RSBBSBBR", "MSWISIWS", "MMSSSSMM", "SSSSSSSS", "SSSMMSMS"]
INK = {'H': (240, 246, 255), 'h': (198, 214, 236), 'S': (250, 218, 196), 's': (222, 178, 156), 'W': (255, 255, 255), 'C': (28, 34, 62),
       'R': (240, 142, 138), 'r': (206, 100, 102), 'M': (34, 10, 18)}
EYES = {'gojo': (52, 170, 255), 'king': (222, 20, 32)}
BROW = {'gojo': (206, 222, 242), 'king': (112, 44, 48)}


def head(rows, who):
    im = Image.new('RGBA', (S, S))
    d = ImageDraw.Draw(im)
    rnd = random.Random(who)
    light = 1 if who == 'gojo' else -1
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            rgb = EYES[who] if c == 'I' else BROW[who] if c == 'B' else INK[c]
            k = 1.04 - 0.028 * y + rnd.uniform(-0.025, 0.025)
            rgb = tuple(max(0, min(255, int(v * k))) for v in rgb)
            x0, y0 = FX + x * CELL, FY + y * CELL
            d.rectangle((x0, y0, x0 + CELL - 1, y0 + CELL - 1), fill=rgb + (255,))
    # Hair stands a layer off the face: it throws a shadow down on it.
    hair = Image.new('L', (S, S))
    hd = ImageDraw.Draw(hair)
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in 'HhRr':
                hd.rectangle((FX + x * CELL, FY + y * CELL, FX + (x + 1) * CELL - 1, FY + (y + 1) * CELL - 1), fill=255)
    drop = ImageChops.offset(hair, 0, CELL // 4)
    drop = ImageChops.multiply(ImageChops.subtract(drop, hair), im.getchannel('A'))
    im.paste((20, 10, 34), (0, 0), drop.point(lambda v: v * 95 // 255))
    return im


LEAN = 0.15                      # the cut's sideways travel for each step up


def cut_x(y, off=0):
    return S / 2 + off + (FY + 4 * CELL - y) * LEAN


def glow(im, layer, radius, times=1):
    b = layer.filter(ImageFilter.GaussianBlur(radius))
    for _ in range(times):
        im.paste(ImageChops.add(im.convert('RGB'), Image.composite(b.convert('RGB'), Image.new('RGB', b.size), b.getchannel('A'))), (0, 0))


def main():
    y, x = np.mgrid[0:S, 0:S].astype(float)
    side = 1 / (1 + np.exp(-(x - S / 2 - (S * 0.38 - y) * LEAN) / 60))[..., None]
    r = np.hypot((x - S / 2) / S, (y - S * 0.40) / S)[..., None]
    a, b = np.array([22, 74, 190.]), np.array([176, 14, 30.])
    img = (a * (1 - side) + b * side) * (0.16 + 1.0 * np.exp(-(r / 0.42) ** 2))
    # Speed lines out from the face.
    ang = np.arctan2(y - S * 0.40, x - S / 2)
    rays = 0.5 + 0.5 * np.sin(ang * 34 + 2.2 * np.sin(ang * 9))
    img *= 0.80 + 0.42 * (rays ** 5 * np.clip((r[..., 0] - 0.2) * 3, 0, 1))[..., None]
    im = Image.fromarray(img.clip(0, 255).astype('uint8')).convert('RGB')

    left = Image.new('L', (S, S))
    ImageDraw.Draw(left).polygon([(-50, -50), (cut_x(-50), -50), (cut_x(S + 50), S + 50), (-50, S + 50)], fill=255)
    # The halves have slid apart along the cut.
    slide = 26
    for who, rows, mask, way in (('gojo', GOJO, left, 1), ('king', KING, ImageChops.invert(left), -1)):
        h = head(rows, who)
        h.putalpha(ImageChops.multiply(h.getchannel('A'), mask))
        h = ImageChops.offset(h, int(-way * (15 + slide * LEAN)), way * slide)
        # A black keyline and a coloured rim keep it off the background at any size.
        al = h.getchannel('A')
        rim = Image.new('RGBA', (S, S), ((90, 180, 255) if who == 'gojo' else (255, 60, 60)) + (0,))
        rim.putalpha(al.filter(ImageFilter.MaxFilter(25)))
        glow(im, rim, 26)
        im.paste((8, 6, 18), (0, 0), al.filter(ImageFilter.MaxFilter(17)))
        im.paste(h.convert('RGB'), (0, 0), al)

    # The cut itself: a long blade of light, a point at both ends.
    top, bottom = -30, 800

    def blade(width, grow=0.0):
        a, b, m = top - grow, bottom + grow, (top + bottom) / 2 + 20
        return [(cut_x(a), a), (cut_x(m) + width / 2, m), (cut_x(b), b), (cut_x(m) - width / 2, m)]
    haze = Image.new('RGBA', (S, S))
    ImageDraw.Draw(haze).polygon(blade(92, 30), fill=(168, 48, 255, 255))
    glow(im, haze, 30, 2)
    d = ImageDraw.Draw(im)
    d.polygon(blade(56, 14), fill=(116, 18, 224))
    d.polygon(blade(36, 4), fill=(206, 98, 255))
    d.polygon(blade(18), fill=(255, 248, 255))
    # Sparks struck off it, all flying the way the blade went, clear of the eyes.
    rnd = random.Random(9)
    for _ in range(22):
        y = rnd.choice((rnd.uniform(20, 250), rnd.uniform(470, 740)))
        out, size = rnd.choice((-1, 1)) * rnd.uniform(34, 230), rnd.uniform(5, 12)
        x0, x1 = cut_x(y) + out, cut_x(y) + out + math.copysign(size * 3.6, out)
        rise = size * 1.8
        d.polygon([(x0, y), (x1, y - rise - size / 2), (x1 + math.copysign(size, out), y - rise)], fill=rnd.choice(((224, 140, 255), (255, 244, 255), (176, 84, 255))))

    # The title, across the bottom.
    shade = Image.new('L', (S, S))
    ImageDraw.Draw(shade).rectangle((0, 760, S, S), fill=240)
    im.paste((8, 5, 20), (0, 0), shade.filter(ImageFilter.GaussianBlur(46)))
    def fit(text, width):
        size = 340
        while ImageFont.truetype(TITLE, size).getlength(text) > width:
            size -= 2
        return ImageFont.truetype(TITLE, size)
    words = [('UNTITLED', fit('UNTITLED', S * 0.50), 742, (214, 170, 255), 12), ('JUJUTSU', fit('JUJUTSU', S * 0.93), 892, (255, 255, 255), 15)]
    t = Image.new('RGBA', (S, S))
    for text, f, y, _, w in words:
        ImageDraw.Draw(t).text((S / 2 - 6, y), text, font=f, anchor='mm', fill=(150, 60, 255, 255), stroke_width=w, stroke_fill=(150, 60, 255, 255))
    glow(im, t, 24)
    for text, f, y, rgb, w in words:
        ImageDraw.Draw(im).text((S / 2 - 6, y), text, font=f, anchor='mm', fill=rgb, stroke_width=w, stroke_fill=(10, 6, 22))

    out = os.path.join(ROOT, 'release/curseforge')
    im.save(os.path.join(out, 'logo_1024.png'))
    im.resize((400, 400), Image.LANCZOS).save(os.path.join(out, 'logo.png'))


def banner(w=2800, h=800):
    y, x = np.mgrid[0:h, 0:w].astype(float)
    side = 1 / (1 + np.exp(-(x - w / 2 + (y - h / 2) * 0.3) / 70))[..., None]
    img = np.zeros((h, w, 3))
    for cx, col in ((w * 0.13, (22, 74, 190.)), (w * 0.87, (176, 14, 30.))):
        r, ang = np.hypot(x - cx, y - h / 2) / h, np.arctan2(y - h / 2, x - cx)
        rays = (0.5 + 0.5 * np.sin(ang * 34 + 2.2 * np.sin(ang * 9))) ** 5
        k = (0.14 + 1.05 * np.exp(-(r / 0.75) ** 2)) * (0.8 + 0.45 * rays * np.clip((r - 0.3) * 3, 0, 1))
        img += np.array(col) * k[..., None] * ((1 - side) if cx < w / 2 else side)
    im = Image.fromarray(img.clip(0, 255).astype('uint8')).convert('RGB')
    box = (FX, FY, FX + 8 * CELL, FY + 8 * CELL)
    # (Each whole here, so the half the logo cuts away is mirrored from the half it shows.)
    for who, rows, keep, cx, rim in (('gojo', GOJO, 0, 0.13, (90, 180, 255)), ('king', KING, 4, 0.87, (255, 60, 60))):
        whole = [r[:4] + r[:4][::-1] if keep == 0 else r[4:][::-1] + r[4:] for r in rows]
        if who == 'gojo':
            whole[3], whole[4] = 'HBBSSBBH', 'SWISSIWS'
        face = head(whole, who).crop(box).resize((560, 560), Image.NEAREST)
        x0, y0 = int(w * cx) - 280, h // 2 - 280
        g = Image.new('RGBA', im.size)
        ImageDraw.Draw(g).rectangle((x0 - 14, y0 - 14, x0 + 574, y0 + 574), fill=rim + (255,))
        glow(im, g, 30)
        ImageDraw.Draw(im).rectangle((x0 - 10, y0 - 10, x0 + 569, y0 + 569), fill=(8, 6, 18))
        im.paste(face.convert('RGB'), (x0, y0))
    cx = w / 2
    f1, f2 = ImageFont.truetype(TITLE, 150), ImageFont.truetype(TITLE, 330)
    while f2.getlength('JUJUTSU') > w * 0.48:
        f2 = ImageFont.truetype(TITLE, f2.size - 4)
    cut = Image.new('RGBA', im.size)
    ImageDraw.Draw(cut).polygon([(cx + 230, -40), (cx + 34, h / 2), (cx - 230, h + 40), (cx - 34, h / 2)], fill=(168, 48, 255, 255))
    glow(im, cut, 40, 2)
    d = ImageDraw.Draw(im)
    for k, rgb in ((30, (116, 18, 224)), (19, (206, 98, 255)), (9, (255, 248, 255))):
        d.polygon([(cx + 230, -40), (cx + k, h / 2), (cx - 230, h + 40), (cx - k, h / 2)], fill=rgb)
    words = [('UNTITLED', f1, h * 0.27, (214, 170, 255), 13), ('JUJUTSU', f2, h * 0.58, (255, 255, 255), 17)]
    t = Image.new('RGBA', im.size)
    for text, f, yy, _, sw in words:
        ImageDraw.Draw(t).text((cx - 6, yy), text, font=f, anchor='mm', fill=(150, 60, 255, 255), stroke_width=sw, stroke_fill=(150, 60, 255, 255))
    glow(im, t, 24)
    for text, f, yy, rgb, sw in words:
        ImageDraw.Draw(im).text((cx - 6, yy), text, font=f, anchor='mm', fill=rgb, stroke_width=sw, stroke_fill=(10, 6, 22))
    im.resize((1400, 400), Image.LANCZOS).save(os.path.join(ROOT, 'release/curseforge/banner.png'))


if __name__ == '__main__':
    main()
    banner()
    Image.open(os.path.join(ROOT, 'release/curseforge/logo_1024.png')).resize((128, 128), Image.LANCZOS).save(os.path.join(ROOT, 'src/main/resources/assets/jjk/icon.png'))
