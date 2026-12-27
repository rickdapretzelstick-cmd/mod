#!/usr/bin/env python3
"""Everything the ink HUD is drawn with: white, with the ink in the alpha, so the game can tint it.

    python3 tools/gen_ink_ui.py     -> assets/jjk/textures/gui/ink/*.png (the button, its rim, a glow, bars)
"""
import os
import numpy as np
from PIL import Image, ImageFilter

OUT = os.path.join(os.path.dirname(__file__), '..', 'src/main/resources/assets/jjk/textures/gui/ink')


def smooth(rng, n, step):
    """Noise that wanders: a value every `step`, eased between."""
    k = rng.random(n // step + 3)
    x = np.arange(n) / step
    i = x.astype(int)
    t = x - i
    t = t * t * (3 - 2 * t)
    return k[i] * (1 - t) + k[i + 1] * t


def stroke(w, h, seed, dry=0.5, bow=0.06, pad=0.1):
    """One pull of a loaded brush, left to right: a round wet start, bristles that run dry and split toward the end."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:w].astype(float)
    u = x / w
    # (A big mark is made with the same brush, not a bigger one.)
    b = min(h, 90)
    mid = h / 2 + (smooth(r, w, w // 3) - 0.5) * h * bow * 2
    top = mid - h * (0.5 - pad) + (smooth(r, w, 26) - 0.5) * b * 0.09 + (smooth(r, w, 7) - 0.5) * b * 0.04
    bot = mid + h * (0.5 - pad) + (smooth(r, w, 31) - 0.5) * b * 0.09 + (smooth(r, w, 6) - 0.5) * b * 0.04
    v = (y - top[None, :]) / np.maximum(1, bot - top)[None, :]
    a = np.clip(np.minimum(y - top[None, :], bot[None, :] - y) + 0.5, 0, 1)
    # The start is rounded, the end ragged: every bristle lifts off somewhere else.
    row = np.clip((v * 60).astype(int), 0, 59)
    start = (np.abs(v - 0.5) * 2) ** 2.4 * b * 0.35 + smooth(r, 60, 4)[row] * b * 0.10
    end = w - 1 - (smooth(r, 60, 3)[row] ** 1.5) * b * (0.5 + dry * 1.1) - (np.abs(v - 0.5) * 2) ** 3 * b * 0.3
    a *= np.clip(x - start + 0.5, 0, 1) * np.clip(end - x + 0.5, 0, 1)
    # Dry streaks: thin lines of bare paper along the pull, more and longer toward the end.
    line = np.clip((v * 90).astype(int), 0, 89)
    bare = r.random(90)
    wander = np.stack([smooth(r, w, 40) for _ in range(90)])
    gap = bare[line] * 0.55 + np.take_along_axis(wander, line, 0) * 0.45 if line.shape == wander.shape else \
        bare[line] * 0.55 + wander[line, x.astype(int)] * 0.45
    a *= 1 - np.clip((gap - (1.02 - dry * 0.55 * np.clip((u - 0.35) / 0.65, 0, 1) ** 1.3)) * 14, 0, 1)
    return a


def blot(s, seed, ragged=0.07):
    """A dab: nearly round, pressed down and lifted, with a couple of flecks thrown off it."""
    r = np.random.default_rng(seed)
    y, x = np.mgrid[0:s, 0:s].astype(float)
    dx, dy = x - s / 2, y - s / 2
    ang, d = np.arctan2(dy, dx), np.hypot(dx, dy)
    edge = 0.415 * s * np.ones_like(d)
    for k in (2, 3, 5, 9, 17):
        edge += s * ragged * r.random() / k ** 0.75 * np.sin(ang * k + r.random() * 7)
    a = np.clip(edge - d + 0.5, 0, 1)
    rad = np.clip((d / s * 60).astype(int), 0, 59)
    lines = r.random(60)[rad]
    a *= 1 - np.clip((lines - 0.82) * 6, 0, 1) * np.clip((d / edge - 0.72) * 5, 0, 0.8) * (np.sin(ang + r.random() * 6) > 0.1)
    for _ in range(3):
        t, q, z = r.random() * 6.28, s * (0.44 + r.random() * 0.04), s * (0.012 + r.random() * 0.02)
        a = np.maximum(a, np.clip(z - np.hypot(dx - np.cos(t) * q, dy - np.sin(t) * q) + 0.5, 0, 1))
    return a


def save(name, a, size):
    """Drawn large, kept at about three texels to a GUI pixel, and drawn smoothed (the .mcmeta)."""
    im = Image.fromarray(np.uint8(np.clip(a, 0, 1) * 255)).filter(ImageFilter.GaussianBlur(0.4)).resize(size, Image.LANCZOS)
    out = Image.new('RGBA', size, (255, 255, 255, 0))
    out.putalpha(im)
    path = os.path.join(OUT, name + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    out.save(path, optimize=True)
    with open(path + '.mcmeta', 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}\n')


# --- One button for everybody, tinted in each character's colours, and the light that flies about as the HUD comes and goes. ---

def rim(n):
    """A thin circle pulled with the brush: a little fuller on one side."""
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    r, ang = np.hypot(x, y), np.arctan2(y, x)
    return np.clip(.5 + (.032 + .014 * np.cos(ang - 2.2) - np.abs(r - .91)) * n / 2, 0, 1)


def glow(n):
    y, x = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
    return np.clip(1 - np.hypot(x, y), 0, 1) ** 2


def main():
    os.makedirs(OUT, exist_ok=True)
    save('plate', blot(288, 41, ragged=.03), (96, 96))
    save('rim', rim(384), (96, 96))
    save('glow', glow(192), (64, 64))
    save('bar', stroke(1104, 56, 3, dry=0.45), (552, 28))
    save('fill', stroke(1104, 56, 8, dry=0.25, pad=0.27), (552, 28))
    save('line', stroke(512, 48, 14, dry=0.8), (128, 12))


if __name__ == '__main__':
    main()
