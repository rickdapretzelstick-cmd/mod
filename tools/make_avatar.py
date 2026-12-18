#!/usr/bin/env python3
"""The CurseForge project avatar and the mod icon: the six character portraits (32 px pixel art) in a 3x2 grid,
scaled with nearest-neighbour so the pixels stay crisp.  python3 tools/make_avatar.py"""
import os
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
P = os.path.join(ROOT, "src/main/resources/assets/jjk/textures/gui/portrait")
NAMES = ["gojo", "hakari", "yuji", "yuta", "ryu", "miwa"]


def grid(cell):
    pad = cell // 16
    w = 3 * cell + 4 * pad
    im = Image.new("RGBA", (w, w), (18, 12, 28, 255))
    top = (w - 2 * cell - pad) // 2
    for i, n in enumerate(NAMES):
        p = Image.open(os.path.join(P, n + ".png")).convert("RGBA").resize((cell, cell), Image.NEAREST)
        im.alpha_composite(p, (pad + (i % 3) * (cell + pad), top + (i // 3) * (cell + pad)))
    return im


if __name__ == "__main__":
    out = os.path.join(ROOT, "release/curseforge")
    os.makedirs(out, exist_ok=True)
    grid(128).resize((400, 400), Image.NEAREST).save(os.path.join(out, "avatar.png"))
    grid(32).resize((128, 128), Image.NEAREST).save(os.path.join(ROOT, "src/main/resources/assets/jjk/icon.png"))
