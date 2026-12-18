#!/usr/bin/env python3
"""CurseForge art and the mod icon, from the mod's own character emblems (32 px pixel art, scaled with
nearest-neighbour so the pixels stay crisp):
  release/curseforge/avatar.png  400x400 project avatar: title over the six emblems
  release/curseforge/banner.png  1400x400 header for the top of the description
  src/main/resources/assets/jjk/icon.png  128x128 mod icon (Mod Menu)
    python3 tools/make_avatar.py"""
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = os.path.join(ROOT, "src/main/resources/assets/jjk/textures/gui/portrait")
NAMES = ["gojo", "hakari", "yuji", "yuta", "ryu", "miwa"]
TITLE = "/usr/share/fonts/opentype/inter/InterDisplay-BlackItalic.otf"
SUB = "/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf"
PURPLE, BLUE, RED = (150, 70, 255), (70, 150, 255), (235, 40, 60)


def emblem(n, cell):
    return Image.open(os.path.join(P, n + ".png")).convert("RGBA").resize((cell, cell), Image.NEAREST)


def background(w, h, seed=3):
    """Near-black indigo, a purple/blue cursed-energy haze from the centre, faint diagonal slash lines."""
    y, x = np.mgrid[0:h, 0:w].astype(float)
    cx, cy = w / 2, h / 2
    r = np.hypot((x - cx) / w, (y - cy) / h)
    base = np.stack([np.full_like(r, 14), np.full_like(r, 8), np.full_like(r, 24)], -1)
    glow = np.exp(-(r / 0.32) ** 2)[..., None]
    tint = (x / w)[..., None]  # purple on the left drifting to blue on the right
    col = np.array(PURPLE) * (1 - tint) + np.array(BLUE) * tint
    img = base + glow * col * 0.55
    rng = np.random.default_rng(seed)
    img += rng.normal(0, 3, img.shape)  # a little grain so the gradient doesn't band
    im = Image.fromarray(np.clip(img, 0, 255).astype("uint8")).convert("RGBA")
    d = ImageDraw.Draw(im, "RGBA")
    for _ in range(9):  # thin slash marks
        x0 = rng.uniform(-0.2, 1.0) * w
        y0 = rng.uniform(0, 1) * h
        L = rng.uniform(0.15, 0.4) * w
        d.line([(x0, y0), (x0 + L, y0 - L * 0.35)], fill=(255, 255, 255, int(rng.uniform(10, 28))), width=2)
    return im


def glow_text(im, xy, text, font, fill, glow, radius, anchor="mm", stroke=0):
    layer = Image.new("RGBA", im.size)
    ImageDraw.Draw(layer).text(xy, text, font=font, fill=glow + (255,), anchor=anchor, stroke_width=stroke + 6,
                               stroke_fill=glow + (255,))
    im.alpha_composite(layer.filter(ImageFilter.GaussianBlur(radius)))
    im.alpha_composite(layer.filter(ImageFilter.GaussianBlur(radius / 3)))
    d = ImageDraw.Draw(im)
    d.text(xy, text, font=font, fill=(10, 6, 18, 255), anchor=anchor, stroke_width=stroke + 4,
           stroke_fill=(10, 6, 18, 255))
    d.text(xy, text, font=font, fill=fill, anchor=anchor)


def slash(im, a, b, width):
    """A red brush slash with a hot white core, under the title."""
    layer = Image.new("RGBA", im.size)
    d = ImageDraw.Draw(layer)
    d.line([a, b], fill=RED + (255,), width=width)
    im.alpha_composite(layer.filter(ImageFilter.GaussianBlur(width * 0.8)))
    im.alpha_composite(layer)
    d2 = ImageDraw.Draw(im)
    d2.line([a, b], fill=(255, 220, 220, 255), width=max(1, width // 4))


def avatar(size=400):
    s = 4  # draw big, then scale down for clean edges
    W = size * s
    im = background(W, W)
    cell = int(W * 0.2)
    gap = int(W * 0.06)
    x0 = (W - 3 * cell - 2 * gap) // 2
    for i, n in enumerate(NAMES):  # two rows of emblems: three above the title, three below
        row = i // 3
        y = int(W * 0.06) if row == 0 else W - int(W * 0.06) - cell
        e = emblem(n, cell)
        sh = Image.new("RGBA", e.size, (0, 0, 0, 0))
        sh.putalpha(e.getchannel("A").point(lambda a: a * 0.6))
        im.alpha_composite(sh.filter(ImageFilter.GaussianBlur(8)), (x0 + (i % 3) * (cell + gap) + 10, y + 14))
        im.alpha_composite(e, (x0 + (i % 3) * (cell + gap), y))
    slash(im, (int(W * 0.08), int(W * 0.60)), (int(W * 0.92), int(W * 0.47)), int(W * 0.022))
    glow_text(im, (W // 2, int(W * 0.47)), "JUJUTSU", ImageFont.truetype(TITLE, int(W * 0.2)),
              (255, 255, 255, 255), PURPLE, W * 0.02)
    glow_text(im, (W // 2, int(W * 0.615)), "CURSED COMBAT", ImageFont.truetype(SUB, int(W * 0.068)),
              (225, 205, 255, 255), RED, W * 0.012)
    return im.resize((size, size), Image.LANCZOS)


def banner(w=1400, h=400):
    s = 2
    W, H = w * s, h * s
    im = background(W, H, seed=7)
    cell = int(H * 0.30)
    # three emblems either side of the title in a zigzag, kept clear of the edges and the title
    spots = [(0.075, 0.30), (0.165, 0.60), (0.075, 0.82)]
    for i, n in enumerate(NAMES):
        fx, fy = spots[i % 3]
        if i >= 3:
            fx = 1 - fx
        x, y = int(W * fx - cell / 2), int(H * fy - cell / 2)
        e = emblem(n, cell)
        sh = Image.new("RGBA", e.size, (0, 0, 0, 0))
        sh.putalpha(e.getchannel("A").point(lambda a: a * 0.6))
        im.alpha_composite(sh.filter(ImageFilter.GaussianBlur(10)), (x + 12, y + 16))
        im.alpha_composite(e, (x, y))
    slash(im, (int(W * 0.29), int(H * 0.62)), (int(W * 0.71), int(H * 0.47)), int(H * 0.03))
    glow_text(im, (W // 2, int(H * 0.44)), "JUJUTSU", ImageFont.truetype(TITLE, int(H * 0.36)),
              (255, 255, 255, 255), PURPLE, H * 0.03)
    glow_text(im, (W // 2, int(H * 0.74)), "CURSED COMBAT  ·  MINECRAFT 26.3", ImageFont.truetype(SUB, int(H * 0.085)),
              (225, 205, 255, 255), RED, H * 0.015)
    return im.resize((w, h), Image.LANCZOS)


if __name__ == "__main__":
    out = os.path.join(ROOT, "release/curseforge")
    os.makedirs(out, exist_ok=True)
    a = avatar()
    a.convert("RGB").save(os.path.join(out, "avatar.png"))
    banner().convert("RGB").save(os.path.join(out, "banner.png"))
    a.resize((128, 128), Image.LANCZOS).convert("RGB").save(os.path.join(ROOT, "src/main/resources/assets/jjk/icon.png"))
