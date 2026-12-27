#!/usr/bin/env python3
"""Everything the ink HUD is drawn with: white, with the ink in the alpha, so the game can tint it.

    python3 tools/gen_ink_ui.py     -> assets/jjk/textures/gui/ink/*.png 
"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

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
    out.save(path, optimize=True)
    with open(path + '.mcmeta', 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}\n')


# --- One plain shape per button, the same for every fighter (a picture of a move would mislead on the next one). ---
# In a 16 by 16 box: (points, width at the start, middle and end).

def L(x0, y0, x1, y1, a=.4, b=2.0, c=.3, bend=0.):
    t = np.linspace(0, 1, 90)
    k = np.sin(np.pi * t) * bend
    return np.stack([x0 + (x1 - x0) * t - (y1 - y0) * k, y0 + (y1 - y0) * t + (x1 - x0) * k], 1), a, b, c


def A(cx, cy, r, d0, d1, a, b, c):
    d = np.radians(d0 + (d1 - d0) * np.linspace(0, 1, 260))
    return np.stack([cx + r * np.cos(d), cy + r * np.sin(d)], 1), a, b, c


def path(*p, w=1.9):
    """A closed outline, one pull to a side."""
    return [L(*p[i], *p[(i + 1) % len(p)], w * 1.05, w, w * .9) for i in range(len(p))]


def star(n, r0, r1):
    return [(8 + r * np.cos(d), 8.5 + r * np.sin(d)) for k in range(n * 2) for r, d in [((r1, r0)[k % 2], np.pi * k / n - np.pi / 2)]]


MARKS = {
    'skill_1': [A(8, 8, 5.4, -80, 275, 2.2, 1.9, 1.5)],
    'skill_2': path((8, 2.2), (13.8, 12.8), (2.2, 12.8)),
    'skill_3': path((3, 3), (13, 3), (13, 13), (3, 13)),
    'skill_4': path((8, 1.6), (14.2, 8), (8, 14.4), (1.8, 8)),
    'skill_5': [L(3, 3, 13, 13, 2.2, 2.2, 1.5), L(13, 3, 3, 13, 2.2, 2.2, 1.5)],
    'ultimate': path(*star(5, 3.1, 7.2), w=1.3) + [L(8, y, 8.01, y, 5.4, 5.4, 5.4) for y in (8.5,)],
    # These two do the same for everyone.
    'guard': [L(3.2, 3.2, 12.8, 3.2, 1.6, 1.6, 1.4), L(3.2, 3.2, 3.4, 8.4, 1.6, 1.6, 1.5), L(3.4, 8.4, 8, 14, 1.5, 1.5, 1.2, -.12),
              L(12.8, 3.2, 12.6, 8.4, 1.6, 1.5, 1.4), L(12.6, 8.4, 8, 14, 1.4, 1.4, 1.1, .12), L(8, 5.8, 8, 10.6, 1.6, 1.5, .4)],
    'dash': [L(14.4, 4, 4, 4, 2, 1.4, .2), L(13, 8, 1.4, 8, 2.2, 1.5, .2), L(14.4, 12, 5.4, 12, 2, 1.3, .2)],
}


def mark(strokes, seed):
    """Each pull of the brush laid down in order, its width swelling and wavering a little."""
    r = np.random.default_rng(seed)
    n = 384
    q = n / 16
    im = Image.new('L', (n, n))
    d = ImageDraw.Draw(im)
    for s in strokes:
        pts, a, b, c = s
        t = np.linspace(0, 1, len(pts))
        w = np.where(t < .5, a + (b - a) * t * 2, b + (c - b) * (t - .5) * 2) * (1 + .07 * np.sin(t * 19 + r.random() * 6))
        for (x, y), k in zip(pts, w / 2):
            d.ellipse([(x - k) * q, (y - k) * q, (x + k) * q, (y + k) * q], fill=255)
    return np.asarray(im) / 255.


def main():
    os.makedirs(OUT, exist_ok=True)
    for i in range(6):
        save(f'dab_{i}', blot(192, 40 + i), (72, 72))
    save('bar', stroke(1104, 56, 3, dry=0.45), (552, 28))
    save('fill', stroke(1104, 56, 8, dry=0.25, pad=0.27), (552, 28))
    save('line', stroke(512, 48, 14, dry=0.8), (128, 12))
    for i, (name, strokes) in enumerate(MARKS.items()):
        save(name, mark(strokes, i), (48, 48))


if __name__ == '__main__':
    main()
