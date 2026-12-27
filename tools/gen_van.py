#!/usr/bin/env python3
"""The van of The Broken Mile (docs/SANCTUMS_PROMPT.md): a small round-edged delivery van of our own, as a mesh and its texture,
with its lights. Its own terms: nose toward +x, y 0 the road.
Run: python3 tools/gen_van.py
Writes assets/jjk/meshes/van.bin (client/sanctum/SceneMesh reads it) and textures/entity/sanctum/van.png and van_glow.png."""
import math
import os
import struct

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
W, H, P, SS = 1024, 1536, 200, 2
# Its atlas: the side, the roof, the nose, the tail, a strip of plain colors.
SIDE, ROOF, NOSE, TAIL = (0, 0), (0, 500), (0, 1000), (500, 1000)
OUT, IN, LIT = 0, 1, 2
faces = {'van': [], 'wheel': []}


def add(part, how, pts, uv, n=None):
    p = [np.array(q, float) for q in pts]
    c = np.cross(p[2] - p[0], p[3] - p[1])
    if n is None:
        n = [c / (np.linalg.norm(c) or 1)] * 4
    n = [np.array(q, float) / (np.linalg.norm(q) or 1) for q in n]
    if np.dot(c, sum(n)) < 0:
        p, uv, n = p[::-1], uv[::-1], n[::-1]
    faces[part].append((how, list(zip(p, n, uv))))


# ------------------------------------------------------------------ its form: rounded boxes, one after the other along x
def top(x):
    return np.interp(x, [-2.35, -2.25, -2.0, 0.75, 0.95, 1.72, 2.1, 2.28, 2.35], [2.0, 2.12, 2.2, 2.2, 2.14, 1.22, 1.08, 0.98, 0.86])


def wide(x):
    return np.interp(x, [-2.35, -2.27, -2.05, 1.5, 2.1, 2.28, 2.35], [0.92, 1.0, 1.06, 1.06, 1.0, 0.92, 0.82])


def low(x):
    return np.interp(x, [-2.35, -2.2, 2.2, 2.35], [0.42, 0.34, 0.34, 0.42])


def uv_of(q, n):
    x, y, z = q
    if n[0] > 0.6:
        at, u, v = NOSE, 240 + z * P, 480 - y * P
    elif n[0] < -0.75:
        at, u, v = TAIL, 240 + z * P, 480 - y * P
    elif abs(n[1]) > 0.75:
        at, u, v = ROOF, (x + 2.5) * P, 250 + z * P
    else:
        at, u, v = SIDE, (x + 2.5) * P, 480 - y * P
    return (at[0] + min(499 if at in (NOSE, TAIL) else 999, max(0, u))) / W, (at[1] + v) / H


def ring(x, m=40):
    t, l, w = top(x), low(x), wide(x)
    a = (np.arange(m) + 0.5) / m * 2 * math.pi
    c, s, n = np.cos(a), np.sin(a), 0.26
    return np.stack([np.full(m, x), (t + l) / 2 + (t - l) / 2 * np.sign(s) * np.abs(s) ** n, w * np.sign(c) * np.abs(c) ** n], 1)


xs = sorted(set([-2.35, -2.32, -2.27, -2.2, -2.05, 0.75, 0.82, 0.95, 1.72, 1.8, 1.95, 2.1, 2.2, 2.28, 2.33, 2.35] + list(np.linspace(-1.9, 0.7, 12)) + list(np.linspace(1.02, 1.66, 7))))
rings = [ring(x) for x in xs]
for a, b in zip(rings, rings[1:]):
    for i in range(len(a)):
        j = (i + 1) % len(a)
        q = [a[i], b[i], b[j], a[j]]
        n = np.cross(q[2] - q[0], q[3] - q[1])
        n /= np.linalg.norm(n) or 1
        mid = (a[i] + b[j]) / 2
        if np.dot(n, [0, mid[1] - 1.2, mid[2]]) < 0:
            n = -n
        add('van', OUT, q, [uv_of(p, n) for p in q], [n] * 4)
for r, n in ((rings[0], (-1, 0, 0)), (rings[-1], (1, 0, 0))):
    m = len(r)
    for i in range(m // 2 - 1):
        q = [r[(i - m // 4) % m], r[(i + 1 - m // 4) % m], r[(-i - 2 - m // 4) % m], r[(-i - 1 - m // 4) % m]]
        add('van', OUT, q, [uv_of(p, n) for p in q], [n] * 4)


def plain(i):
    return [((1004 + dx) / W, (20 + 40 * i + dy) / H) for dx, dy in ((0, 0), (8, 0), (8, 8), (0, 8))]


def box(part, lo, hi, color, how=OUT):
    for ax in range(3):
        for s in (0, 1):
            o = [k for k in range(3) if k != ax]
            q = []
            for u, v in ((0, 0), (1, 0), (1, 1), (0, 1)):
                p = [0, 0, 0]
                p[ax] = (lo, hi)[s][ax]
                p[o[0]], p[o[1]] = (lo, hi)[u][o[0]], (lo, hi)[v][o[1]]
                q.append(p)
            n = [0, 0, 0]
            n[ax] = 1 if s else -1
            add(part, how, q, plain(color), [n] * 4)


# Bumpers, sills, mirrors, wipers.
box('van', (2.25, 0.34, -0.94), (2.46, 0.58, 0.94), 2)
box('van', (-2.46, 0.34, -0.96), (-2.25, 0.56, 0.96), 2)
for s in (-1, 1):
    z = sorted((s * 1.08, s * 1.32))
    box('van', (1.12, 1.32, z[0]), (1.22, 1.62, z[1]), 2)
    z = sorted((s * 1.0, s * 1.09))
    box('van', (-1.1, 0.34, z[0]), (1.1, 0.44, z[1]), 2)
# Lamps: round ones at the front, tall ones behind, amber over each.
for s in (-1, 1):
    N = 16
    for i in range(0, N, 2):
        p = [(2.375, 0.78 + 0.15 * math.sin(a), s * 0.66 + 0.15 * math.cos(a)) for a in (2 * math.pi * (i + k) / N for k in range(3))]
        add('van', LIT, [(2.385, 0.78, s * 0.66), *p], plain(3), [(1, 0, 0)] * 4)
    z = sorted((s * 0.76, s * 0.9))
    box('van', (-2.385, 0.72, z[0]), (-2.3, 1.12, z[1]), 4, LIT)
# Wheels: a tyre, and a dished hub.
N, RAD, TH = 20, 0.36, 0.24
for i in range(N):
    a, b = 2 * math.pi * i / N, 2 * math.pi * (i + 1) / N
    c = lambda r, t, z: (r * math.cos(t), r * math.sin(t), z)
    add('wheel', OUT, [c(RAD, a, -TH / 2), c(RAD, b, -TH / 2), c(RAD, b, TH / 2), c(RAD, a, TH / 2)], plain(1), [c(1, a, 0), c(1, b, 0), c(1, b, 0), c(1, a, 0)])
    for z in (-TH / 2, TH / 2):
        n = [(0, 0, z)] * 4
        add('wheel', OUT, [c(RAD, a, z), c(RAD, b, z), c(0.2, b, z), c(0.2, a, z)], plain(1), n)
        add('wheel', OUT, [c(0.2, a, z), c(0.2, b, z), c(0.0, b, z * 0.6), c(0.0, a, z * 0.6)], plain(0 if i % 4 else 2), n)

# ------------------------------------------------------------------ its paint
im = Image.new('RGBA', (W * SS, H * SS), (0, 0, 0, 255))
d = ImageDraw.Draw(im)
glow = Image.new('RGBA', (W * SS, H * SS), (0, 0, 0, 0))
g = ImageDraw.Draw(glow)
CREAM, BAND, DARK, LINE, GLASS = (232, 228, 214), (150, 60, 66), (38, 42, 48), (176, 172, 160), (30, 38, 48)


def rect(at, x0, y0, x1, y1, c, r=0, draw=None):
    (draw or d).rounded_rectangle([(at[0] + min(x0, x1)) * SS, (at[1] + min(y0, y1)) * SS, (at[0] + max(x0, x1)) * SS, (at[1] + max(y0, y1)) * SS], r * SS, fill=c)


sx, sy = lambda x: (x + 2.5) * P, lambda y: 480 - y * P
for at, w in ((SIDE, 1000), (ROOF, 1000), (NOSE, 499), (TAIL, 499)):
    rect(at, 0, 0, w, 499, CREAM)
rect(SIDE, 0, sy(0.98), 1000, sy(0.62), BAND)
rect(SIDE, 0, sy(1.03), 1000, sy(1.0), BAND)
rect(SIDE, 0, sy(0.46), 1000, 499, DARK)
rect(SIDE, sx(0.62), sy(1.98), sx(1.36), sy(1.28), GLASS, 14)
d.polygon([((SIDE[0] + a) * SS, (SIDE[1] + b) * SS) for a, b in ((sx(1.0), sy(2.02)), (sx(1.42), sy(2.02)), (sx(1.42), sy(1.5)))], fill=CREAM)
rect(SIDE, sx(-0.75), sy(1.98), sx(0.42), sy(1.28), GLASS, 14)
rect(SIDE, sx(-2.0), sy(1.98), sx(-0.95), sy(1.28), GLASS, 14)
for x in (-2.12, -0.85, 0.52, 1.42):
    rect(SIDE, sx(x) - 1, sy(2.05), sx(x) + 1, sy(0.46), LINE)
for x in (0.62, -0.7):
    rect(SIDE, sx(x), sy(1.14), sx(x) + 34, sy(1.09), DARK, 3)
for x in (-1.45, 1.5):
    d.pieslice([(sx(x) - 88) * SS, (sy(0.36) - 88) * SS, (sx(x) + 88) * SS, (sy(0.36) + 88) * SS], 0, 360, fill=(14, 15, 18))
for k in (-1.65, -0.35, 0.8):
    d.polygon([((SIDE[0] + sx(k) + a) * SS, (SIDE[1] + b) * SS) for a, b in ((0, sy(1.92)), (22, sy(1.92)), (-28, sy(1.34)), (-50, sy(1.34)))], fill=(62, 74, 88))
for x in range(-20, 8, 4):
    rect(ROOF, sx(x / 10), 60, sx(x / 10) + 4, 440, (214, 210, 196))
rect(NOSE, 240 - 0.9 * P, sy(2.06), 240 + 0.9 * P, sy(1.3), GLASS, 18)
d.polygon([((NOSE[0] + a) * SS, (NOSE[1] + b) * SS) for a, b in ((170, sy(2.0)), (210, sy(2.0)), (150, sy(1.36)), (110, sy(1.36)))], fill=(62, 74, 88))
rect(NOSE, 0, sy(0.98), 499, sy(0.62), BAND)
rect(NOSE, 240 - 80, sy(0.9), 240 + 80, sy(0.68), DARK, 8)
for y in (0.73, 0.79, 0.85):
    rect(NOSE, 240 - 72, sy(y) - 2, 240 + 72, sy(y) + 2, (120, 124, 128))
rect(TAIL, 240 - 0.82 * P, sy(1.98), 240 + 0.82 * P, sy(1.32), GLASS, 18)
rect(TAIL, 0, sy(0.98), 499, sy(0.62), BAND)
rect(TAIL, 239, sy(2.1), 241, sy(0.5), LINE)
rect(TAIL, 240 - 50, sy(0.88), 240 + 50, sy(0.7), (222, 222, 214), 4)
for at in (NOSE, TAIL):
    rect(at, 0, sy(0.5), 499, 499, DARK)
for i, c in enumerate([(184, 188, 192), (22, 22, 25), DARK, (255, 246, 214), (214, 34, 30)]):
    rect((0, 0), 1000, 10 + 40 * i, 1023, 44 + 40 * i, c)
    if i > 2:
        rect((0, 0), 1000, 10 + 40 * i, 1023, 44 + 40 * i, c + (255,), draw=g)
small = im.resize((W, H), Image.LANCZOS).convert('RGB')
# (Dust, a little of it, more toward the road.)
a = np.asarray(small).astype(float)
rnd = np.random.default_rng(4)
noise = np.asarray(Image.fromarray((rnd.random((H // 16, W // 16)) * 255).astype('uint8')).resize((W, H), Image.BICUBIC)) / 255
a[:1500, :1000] *= (1 - 0.10 * noise[:1500, :1000])[..., None]
small = Image.fromarray(np.clip(a, 0, 255).astype('uint8')).convert('RGBA')
gl = np.asarray(glow.resize((W, H), Image.BOX)).copy()
os.makedirs(os.path.join(ASSETS, 'meshes'), exist_ok=True)
small.save(os.path.join(ASSETS, 'textures/entity/sanctum/van.png'))
Image.fromarray(gl).save(os.path.join(ASSETS, 'textures/entity/sanctum/van_glow.png'))
with open(os.path.join(ASSETS, 'meshes/van.bin'), 'wb') as f:
    f.write(struct.pack('>i', len(faces)))
    for name, qs in faces.items():
        f.write(struct.pack('>H', len(name)) + name.encode() + struct.pack('>i', len(qs)))
        for how, cs in qs:
            f.write(struct.pack('>b', how))
            for p, n, t in cs:
                f.write(struct.pack('>3h3b2H', *(round(x * 1024) for x in p), *(round(x * 127) for x in n), *(round(min(1, max(0, x)) * 65535) for x in t)))
print({k: len(v) for k, v in faces.items()})

# ------------------------------------------------------------------ two shadows on a road, hand in hand
sh = Image.new('L', (512, 1024), 0)
s = ImageDraw.Draw(sh)
for cx, coat in ((180, 0), (332, 1)):
    s.rounded_rectangle([cx - 40, 60, cx + 40, 170], 14 + 14 * coat, fill=255)
    s.rounded_rectangle([cx - 44 - 6 * coat, 176, cx + 44 + 6 * coat, 470 + 90 * coat], 10, fill=255)
    if coat:
        s.polygon([(cx - 50, 420), (cx + 50, 420), (cx + 74, 640), (cx - 74, 640)], fill=255)
    for l in (-1, 1):
        s.rectangle([cx + l * 24 - 17, 460, cx + l * 24 + 17, 1010], fill=255)
s.polygon([(140, 190), (108, 200), (104, 500), (130, 500)], fill=255), s.polygon([(372, 190), (404, 200), (412, 500), (386, 500)], fill=255)
s.polygon([(214, 190), (240, 200), (272, 480), (244, 490)], fill=255), s.polygon([(298, 190), (272, 200), (244, 480), (270, 490)], fill=255)
soft, hard = np.asarray(sh.filter(ImageFilter.GaussianBlur(9))).astype(float), np.asarray(sh.filter(ImageFilter.GaussianBlur(3))).astype(float)
t = np.linspace(1, 0, 1024)[:, None]
al = (soft * t + hard * (1 - t)) * (0.78 - 0.5 * t)
Image.fromarray(np.stack([np.full_like(al, 6), np.full_like(al, 6), np.full_like(al, 14), al], -1).astype('uint8'), 'RGBA').save(os.path.join(ASSETS, 'textures/entity/sanctum/two_shadows.png'))
