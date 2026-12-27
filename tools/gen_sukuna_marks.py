#!/usr/bin/env python3
"""Sukuna's marks, laid over whatever skin his host has (client/render/BlindfoldLayer). Run: python3 tools/gen_sukuna_marks.py [preview.png]

Tapered strokes in skin pixels, painted 32 times as fine as the skin on the head, 16 times on the arms. Each stroke has a time it starts and one it is whole at, so
the marks creep over the face out of the middle of it: textures/entity/sukuna/marks_0..7.png, the last one everything, and
glow_0..7.png, what burns in them; arms.png, on the skin's own layout. grin.png is only for the face in his scene."""
import os
import sys

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/textures/entity/sukuna')
# How many pixels to one of the skin's: on the head (a texture of its own: right side, face, left side), and on the arms.
HEAD, ARMS, SH, SA, FRAMES = 32, 16, 2, 2, 8
KH, KA = HEAD * SH, ARMS * SA
INK, EDGE, EYE = np.array([14, 4, 7]), np.array([86, 8, 18]), np.array([214, 18, 26])


def bez(p, u):
    p = [np.array(q, float) for q in p]
    while len(p) > 1:
        p = [a + (b - a) * u for a, b in zip(p, p[1:])]
    return p[0]


THIN = 0.7
strokes = []   # (points, widths (from, middle, to), begins, whole, region)


def stroke(region, pts, w, t0, t1):
    strokes.append((region, pts, tuple(max(0.03, THIN * k) for k in w), t0, t1))


def both(pts, w, t0, t1):
    """On the face, and the same on its other half."""
    stroke((8, 8, 8, 8), pts, w, t0, t1)
    stroke((8, 8, 8, 8), [(8 - x, y) for x, y in pts], w, t0, t1)


def sides(pts, w, t0, t1):
    """On the side of the head, x counted back from the face's edge."""
    stroke((0, 8, 8, 8), [(8 - x, y) for x, y in pts], w, t0, t1)
    stroke((16, 8, 8, 8), pts, w, t0, t1)


# The crown: a point between the brows, two horns curving up and out of it.
both([(4.0, 3.15), (3.72, 2.5), (4.0, 1.9)], (0.05, 0.42, 0.05), 0.0, 0.2)
both([(3.72, 2.35), (2.5, 2.45), (1.75, 1.45), (1.55, 0.25)], (0.30, 0.62, 0.04), 0.1, 0.5)
# Over the nose, from eye to eye.
both([(4.0, 5.02), (3.5, 5.12), (3.02, 4.86)], (0.26, 0.24, 0.03), 0.1, 0.3)
# Under each eye a second one's fold, and two long strokes along the cheek, back round the jaw.
both([(3.05, 5.62), (2.0, 6.1), (0.95, 5.32)], (0.03, 0.22, 0.03), 0.15, 0.4)
both([(2.85, 6.5), (1.6, 6.75), (0.0, 5.75)], (0.03, 0.55, 0.46), 0.3, 0.65)
both([(2.2, 7.3), (1.2, 7.45), (0.0, 6.95)], (0.03, 0.42, 0.36), 0.4, 0.7)
sides([(0.0, 5.75), (1.3, 5.0), (2.7, 5.15), (3.9, 4.3)], (0.46, 0.5, 0.03), 0.65, 0.95)
sides([(0.0, 6.95), (1.2, 6.5), (2.6, 6.75)], (0.36, 0.38, 0.03), 0.7, 0.95)
# The chin: one down the middle.
both([(4.0, 7.15), (3.86, 7.6), (4.0, 8.0)], (0.04, 0.22, 0.16), 0.35, 0.6)
# Arms: two bands round each wrist, a hook down the back of the hand.
for x0, y0 in ((40, 20), (32, 52)):
    arm = (x0, y0, 16, 12)
    for y, w in ((7.55, 0.58), (8.75, 0.34)):
        stroke(arm, [(-0.5, y), (16.5, y)], (w, w, w), 0.5, 0.8)
    outer = 2.0 if x0 == 40 else 10.0
    stroke(arm, [(outer, 8.8), (outer - 0.75, 10.2), (outer, 11.7)], (0.4, 0.42, 0.03), 0.75, 1.0)
    stroke(arm, [(outer, 8.8), (outer + 0.75, 10.0), (outer + 0.55, 10.9)], (0.3, 0.3, 0.03), 0.8, 1.0)


def field(when, head):
    """How far inside a stroke every fine pixel is (skin pixels, < 0 outside), as of ``when``: of the head's band, or of the skin."""
    k = KH if head else KA
    f = np.full((8 * k, 24 * k) if head else (64 * k, 64 * k), -9.0, np.float32)
    for (x0, y0, w, h), pts, ws, t0, t1 in strokes:
        upto = np.clip((when - t0) / (t1 - t0), 0, 1)
        if upto <= 0 or head != (h == 8):
            continue
        cut = f[:, x0 * k:(x0 + w) * k] if head else f[y0 * k:(y0 + h) * k, x0 * k:(x0 + w) * k]
        for u in np.linspace(0, upto, 220 if len(pts) > 2 else 500):
            p = bez(pts, u)
            r = ((1 - u) ** 2 * ws[0] + 2 * u * (1 - u) * (2 * ws[1] - (ws[0] + ws[2]) / 2) + u * u * ws[2]) / 2
            if len(pts) == 2:
                r = ws[0] / 2 * (1 + 0.12 * np.sin(p[0] * 2.1 + ws[0] * 9))
            else:
                # (A brush, not a ruler.)
                r *= 1 + 0.05 * np.sin(u * 23 + pts[0][0] * 7) + 0.03 * np.sin(u * 57 + pts[0][1])
            m = 0.75
            xa, xb, ya, yb = (int(np.clip((q + d) * k, 0, lim * k)) for q, d, lim in ((p[0], -r - m, w), (p[0], r + m, w), (p[1], -r - m, h), (p[1], r + m, h)))
            if xb <= xa or yb <= ya:
                continue
            ys, xs = np.ogrid[ya:yb, xa:xb]
            np.maximum(cut[ya:yb, xa:xb], r - np.hypot((xs + 0.5) / k - p[0], (ys + 0.5) / k - p[1]), out=cut[ya:yb, xa:xb])
    return f


def down(a, n):
    h, w = a.shape[0] // n, a.shape[1] // n
    return a.reshape(h, n, w, n, -1).mean((1, 3))


def second_eyes(rgb, a, when):
    """The other pair, under his own: a slit opening in the fold; a red iris, its fibres, a pupil like a cat's, a wet light in it."""
    open_ = np.clip((when - 0.45) / 0.35, 0, 1)
    glow = np.zeros(a.shape, np.float32)
    if open_ <= 0:
        return glow
    ys, xs = np.mgrid[0:8 * KH, 0:8 * KH]
    X, Y = (xs + 0.5) / KH, (ys + 0.5) / KH
    aa = KH / 2
    s = (slice(None), slice(8 * KH, 16 * KH))
    for m in (0, 1):
        x = X if m == 0 else 8 - X
        u = (x - 2.02) / 0.98
        mid = 5.55 - 0.17 * u - 0.05 * u * u
        up, lo = 0.27 * open_ * np.clip(1 - np.abs(u) ** 1.7, 0, 1), 0.17 * open_ * np.clip(1 - np.abs(u) ** 2.4, 0, 1)
        d = np.minimum(Y - mid + up, mid + lo - Y)
        inside = np.clip(d * aa, 0, 1) * (np.abs(u) < 1)
        rim = np.clip((d + (0.085 + 0.05 * (Y < mid)) * np.clip(1.16 - np.abs(u) ** 3, 0, 1)) * aa, 0, 1) * (np.abs(u) < 1.05)
        ix, iy = x - 2.1, Y - mid + 0.045
        r, ang = np.hypot(ix, iy), np.arctan2(iy, ix)
        iris = np.clip((0.235 - r) * aa, 0, 1) * inside
        fibre = 0.72 + 0.28 * np.sin(ang * 22 + 3 * np.sin(ang * 5)) * np.clip(r / 0.2, 0, 1)
        ring = np.clip((r - 0.185) * aa, 0, 1)
        pupil = np.clip((1 - np.hypot(ix / 0.045, iy / 0.17)) * 4, 0, 1) * iris
        light = np.clip((0.035 - np.hypot(ix + (0.09 if m == 0 else -0.09), iy + 0.09)) * aa, 0, 1) * inside
        white = np.array([196, 150, 140.0]) * (0.62 + 0.38 * np.clip(d / 0.12, 0, 1))[..., None]
        for col, w in ((INK * 1.0, rim), (white, inside), (EYE * fibre[..., None], iris), (INK * 1.6, iris * ring), (INK * 0.6, pupil), (np.array([255, 220, 214.0]), light)):
            rgb[s] = rgb[s] * (1 - w[..., None]) + col * w[..., None]
        a[s] = np.maximum(a[s], rim)
        glow[s] = np.maximum(glow[s], iris * (1 - pupil) * (1 - 0.7 * ring) * fibre)
    return glow


def frame(when, head):
    k, n = (KH, SH) if head else (KA, SA)
    f = field(when, head)
    aa = k / 2
    a = np.clip(f * aa + 0.5, 0, 1)
    # Ink with a burnt edge where it meets the skin, drier along its middle; and the skin is a little sore about it.
    t = np.clip(f / 0.07, 0, 1)[..., None]
    ys, xs = np.mgrid[0:f.shape[0], 0:f.shape[1]] / k
    dry = 0.5 + 0.5 * np.sin(ys * 31 + 4 * np.sin(xs * 9)) * np.sin(xs * 23 + 3 * np.sin(ys * 7))
    rgb = EDGE * (1 - t) + (INK + np.array([26, 6, 10]) * (dry * np.clip((f - 0.1) / 0.1, 0, 1))[..., None]) * t
    sore = np.clip(1 + f / 0.34, 0, 1) ** 2 * 0.16
    under = sore * (1 - a)
    rgb = np.where((a > under)[..., None], rgb, np.array([150, 30, 34.0]))
    a = np.maximum(a * 0.88, under)
    eye = second_eyes(rgb, a, when) if head else a * 0
    alpha = down(a[..., None], n)
    col = down(rgb * a[..., None], n) / np.maximum(1e-4, down(a[..., None], n))
    marks = np.concatenate([col, alpha * 255], 2)
    # What is still being drawn burns: the strokes younger than a moment, and always the eyes.
    new = np.clip(np.clip(f * aa + 0.5, 0, 1) - np.clip(field(when - 0.14, head) * aa + 0.5, 0, 1), 0, 1) if when < 1 else a * 0
    hot = down(np.maximum(new * 0.6, eye * 0.6)[..., None], n)
    glow = np.concatenate([np.broadcast_to(np.array([255, 42, 30.0]), hot.shape[:2] + (3,)), hot * 255], 2)
    return [Image.fromarray(np.clip(x, 0, 255).astype(np.uint8), 'RGBA') for x in (marks, glow)]


def grin():
    """A smile much too wide for the face it is on: over the lower part of the face."""
    K = KH
    W, H = 8 * K, 3 * K
    ys, xs = np.mgrid[0:H, 0:W]
    X, Y = (xs + 0.5) / K, (ys + 0.5) / K
    u = (X - 4) / 1.95
    mid = 1.15 - 0.62 * u * u
    lip = 0.42 * np.sqrt(np.clip(1 - u * u, 0, 1))
    out = np.clip((lip + 0.09 - np.abs(Y - mid)) * K / 2, 0, 1) * (np.abs(u) < 1.03)
    teeth = np.clip((lip - 0.06 - np.abs(Y - mid)) * K / 2, 0, 1)
    gap = np.clip(1 - np.abs((X * 2.6) % 1 - 0.5) * 9, 0, 1) * 0.55 + np.clip(1 - np.abs(Y - mid) * 14, 0, 1) * 0.75
    rgb = np.broadcast_to(np.array([22, 6, 9.0]), X.shape + (3,)) * (1 - teeth[..., None]) + np.array([232, 222, 208.0]) * (1 - 0.8 * np.clip(gap, 0, 1))[..., None] * teeth[..., None]
    im = np.concatenate([rgb, out[..., None] * 255], 2).reshape(3 * HEAD, SH, 8 * HEAD, SH, 4).mean((1, 3))
    return Image.fromarray(np.clip(im, 0, 255).astype(np.uint8), 'RGBA')


if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    all_ = []
    for i in range(FRAMES):
        m, g = frame((i + 1) / FRAMES, True)
        m.save(os.path.join(OUT, f'marks_{i}.png'), optimize=True), g.save(os.path.join(OUT, f'glow_{i}.png'), optimize=True)
        all_.append((m, g))
    frame(1, False)[0].save(os.path.join(OUT, 'arms.png'), optimize=True)
    grin().save(os.path.join(OUT, 'grin.png'), optimize=True)
    if len(sys.argv) > 1:
        sheet = Image.new('RGBA', (3 * 650, 650), (40, 40, 46, 255))
        for i, k in enumerate((3, 5, 7)):
            face = Image.new('RGBA', (256, 256), (228, 184, 152, 255))
            for x in (32, 160):
                face.paste((250, 250, 250, 255), (x, 128, x + 64, 160)), face.paste((90, 50, 30, 255), (x + (32 if x == 32 else 0), 128, x + (64 if x == 32 else 32), 160))
            for im in all_[k]:
                face.alpha_composite(im.crop((256, 0, 512, 256)))
            sheet.paste(face.resize((640, 640), Image.NEAREST), (650 * i + 5, 5))
        sheet.save(sys.argv[1])
    print('sukuna marks written')
