#!/usr/bin/env python3
"""The things of The Last Course that blocks are too coarse for (docs/SANCTUMS_PROMPT.md): the set table, the steriliser jar and
its riveted lid, the barber's chair, the stools, the striped pole. One mesh of named parts and one small texture.
Run: python3 tools/gen_diner.py
Writes assets/jjk/meshes/diner.bin (client/sanctum/SceneMesh reads it) and textures/entity/sanctum/diner.png."""
import math
import os
import struct

import numpy as np
from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
OUT, IN, LIT = 0, 1, 2
S = 256
# The texture: a band for each material, 16 high, that runs from how it looks facing down to how it looks facing up; the pole's
# stripes below them.
BANDS = ['chrome', 'red', 'white', 'copper', 'dark', 'pink', 'rubber', 'steel']
faces = {}


def band(m, n):
    u = 0.5 + 0.5 * max(-1.0, min(1.0, n[1] * 0.92 + n[0] * 0.08))
    return (2 + u * (S - 4)) / S, (BANDS.index(m) * 16 + 8) / S


def add(part, pts, normals, m, uv=None, how=OUT):
    p, n = [np.array(q, float) for q in pts], [np.array(q, float) / (np.linalg.norm(q) or 1) for q in normals]
    uv = uv or [band(m, q) for q in n]
    if np.dot(np.cross(p[2] - p[0], p[3] - p[1]), sum(n)) < 0:
        p, n, uv = p[::-1], n[::-1], uv[::-1]
    faces.setdefault(part, []).append((how, list(zip(p, n, uv))))


def lathe(part, profile, m, at=(0, 0, 0), sides=24, stripes=False, axis='y'):
    """{profile}: (radius, height) from the bottom up; a step of no height is a flat ring."""
    turn = (lambda q: (q[0], q[1], q[2])) if axis == 'y' else (lambda q: (q[1], q[0], q[2])) if axis == 'x' else (lambda q: (q[0], q[2], q[1]))
    for (r0, y0), (r1, y1) in zip(profile, profile[1:]):
        d = math.hypot(r1 - r0, y1 - y0) or 1
        nr, ny = (y1 - y0) / d, -(r1 - r0) / d
        for i in range(sides):
            a, b = 2 * math.pi * i / sides, 2 * math.pi * (i + 1) / sides
            pts = [turn((r * math.cos(t), y, r * math.sin(t))) for r, y, t in ((r0, y0, a), (r0, y0, b), (r1, y1, b), (r1, y1, a))]
            nrm = [turn((nr * math.cos(t), ny, nr * math.sin(t))) for t in (a, b, b, a)]
            uv = [((2 + (64 * t / (2 * math.pi))) / S, (130 + 60 * (y - profile[0][1]) / (profile[-1][1] - profile[0][1])) / S) for y, t in ((y0, a), (y0, b), (y1, b), (y1, a))] if stripes else None
            add(part, [np.array(q) + at for q in pts], nrm, m, uv)


def soft(part, lo, hi, m, power=0.35, n=12, turn=0.0, about=None):
    """A cushion: a box with round edges, tipped by {turn} degrees about x."""
    lo, hi = np.array(lo, float), np.array(hi, float)
    c, h = (lo + hi) / 2, (hi - lo) / 2
    about = np.array(about if about is not None else c, float)
    sg = lambda v: math.copysign(abs(v) ** power, v)
    t = math.radians(turn)
    rot = np.array([[1, 0, 0], [0, math.cos(t), -math.sin(t)], [0, math.sin(t), math.cos(t)]])

    def at(i, j):
        a, e = 2 * math.pi * i / (2 * n), math.pi * (j / n - 0.5)
        q = np.array([sg(math.cos(e)) * sg(math.cos(a)), sg(math.sin(e)), sg(math.cos(e)) * sg(math.sin(a))])
        g = np.sign(q) * np.abs(q) ** (2 / power - 1) / h
        return rot @ (c + q * h - about) + about, rot @ g
    for i in range(2 * n):
        for j in range(n):
            q = [at(i, j), at(i + 1, j), at(i + 1, j + 1), at(i, j + 1)]
            add(part, [v[0] for v in q], [v[1] + 1e-9 for v in q], m)


def box(part, lo, hi, m):
    for ax in range(3):
        for s in (0, 1):
            o, q, n = [k for k in range(3) if k != ax], [], [0, 0, 0]
            for u, v in ((0, 0), (1, 0), (1, 1), (0, 1)):
                p = [0, 0, 0]
                p[ax], p[o[0]], p[o[1]] = (lo, hi)[s][ax], (lo, hi)[u][o[0]], (lo, hi)[v][o[1]]
                q.append(p)
            n[ax] = 1 if s else -1
            add(part, q, [n] * 4, m)


# ------------------------------------------------------------------ the table, and what is laid on it
TOP = 0.86
lathe('table', [(0, 0.0), (0.30, 0.0), (0.30, 0.03), (0.24, 0.055), (0.06, 0.09), (0.045, 0.14), (0.045, 0.74), (0.10, 0.80), (0.46, 0.80)], 'chrome')
lathe('table', [(0.46, 0.80), (0.485, 0.805), (0.485, 0.815), (0.475, 0.82), (0.485, 0.825), (0.485, 0.835), (0.475, 0.84), (0.485, 0.845), (0.48, 0.858), (0.465, TOP)], 'chrome')
lathe('table', [(0.465, TOP), (0, TOP)], 'white')
# A place for one, on the side one comes to it from (-z): a plate on a plate, the fork, the knife, a napkin folded into a fan.
P = (0.0, 0, -0.24)
lathe('setting', [(0, TOP + 0.004), (0.10, TOP + 0.004), (0.155, TOP + 0.018), (0.155, TOP + 0.022), (0.10, TOP + 0.010), (0, TOP + 0.010)], 'white', at=P)
lathe('setting', [(0.148, TOP + 0.0225), (0.156, TOP + 0.0235)], 'copper', at=P)
for x, wide in ((-0.20, 0.010), (0.20, 0.009)):
    box('setting', (x - wide, TOP + 0.002, -0.36), (x + wide, TOP + 0.009, -0.20), 'steel')
    if x < 0:
        box('setting', (x - 0.008, TOP + 0.002, -0.20), (x + 0.018, TOP + 0.007, -0.13), 'steel')
    else:
        for k in (-0.013, 0, 0.013):
            box('setting', (x + k - 0.003, TOP + 0.002, -0.20), (x + k + 0.003, TOP + 0.007, -0.13), 'steel')
for i in range(7):
    a = math.radians(-54 + 18 * i)
    d = np.array([math.sin(a), math.cos(a), 0])
    e = np.array([math.cos(a), -math.sin(a), 0]) * 0.022
    o = np.array(P) + [0, TOP + 0.012, 0.0]
    z = 0.008 * (-1) ** i
    q = [o - e * 0.3 + [0, 0, z], o + e * 0.3 + [0, 0, -z], o + d * 0.115 + e + [0, 0, -z * 2], o + d * 0.115 - e + [0, 0, z * 2]]
    for s in (-1, 1):
        add('setting', q, [(0.2 * d[0], 0.35, s)] * 4, 'pink')

# ------------------------------------------------------------------ the jar: a chrome foot, its glass drawn by the scene, a copper lid riveted down
lathe('jar', [(0, 0), (0.125, 0), (0.125, 0.018), (0.112, 0.03), (0.112, 0.045), (0.118, 0.05), (0.112, 0.056), (0, 0.056)], 'chrome')
lathe('jar', [(0.106, 0.40), (0.115, 0.40), (0.115, 0.425), (0.106, 0.425)], 'chrome')
for k in range(4):
    a = math.pi / 2 * k + math.pi / 4
    x, z = 0.112 * math.cos(a), 0.112 * math.sin(a)
    lathe('jar', [(0.007, 0.05), (0.007, 0.405)], 'chrome', at=(x, 0, z), sides=6)
# (Its own origin is the middle of its lower edge.)
lathe('lid', [(0.10, -0.012), (0.128, -0.012), (0.132, 0.0), (0.132, 0.035), (0.124, 0.048), (0.11, 0.055), (0.085, 0.085), (0.045, 0.102), (0, 0.106)], 'copper', sides=28)
lathe('lid', [(0.134, 0.010), (0.137, 0.013), (0.137, 0.021), (0.134, 0.024)], 'dark', sides=28)
lathe('lid', [(0.014, 0.10), (0.014, 0.122), (0.030, 0.130), (0.036, 0.145), (0.030, 0.160), (0.012, 0.167), (0, 0.168)], 'copper', sides=14)
for k in range(8):
    a = math.pi / 4 * k
    c = np.array([0.118 * math.cos(a), 0.052, 0.118 * math.sin(a)])
    lathe('lid', [(0.012, -0.006), (0.012, 0.004), (0.008, 0.010), (0, 0.012)], 'copper', at=c, sides=8)
# (What the lid's edge turns against: two lugs, so that one sees it turn.)
for k in (0, math.pi):
    c, s = math.cos(k), math.sin(k)
    x0, x1 = sorted((0.13 * c, 0.156 * c))
    box('lid', (x0, 0.004, -0.018), (x1, 0.03, 0.018), 'copper')

# ------------------------------------------------------------------ the barber's chair, looking to +z
lathe('chair', [(0, 0), (0.36, 0), (0.36, 0.03), (0.30, 0.06), (0.12, 0.09), (0.09, 0.13), (0.09, 0.30), (0.06, 0.31), (0.06, 0.44), (0.20, 0.47), (0, 0.47)], 'chrome')
soft('chair', (-0.31, 0.46, -0.28), (0.31, 0.64, 0.34), 'red')
soft('chair', (-0.30, 0.60, -0.40), (0.30, 1.22, -0.24), 'red', turn=-10, about=(0, 0.6, -0.3))
soft('chair', (-0.16, 1.24, -0.38), (0.16, 1.42, -0.25), 'red', turn=-10, about=(0, 0.6, -0.3))
box('chair', (-0.03, 1.10, -0.44), (0.03, 1.30, -0.41), 'chrome')
for s in (-1, 1):
    x0, x1 = sorted((s * 0.32, s * 0.42))
    soft('chair', (x0, 0.80, -0.26), (x1, 0.88, 0.24), 'red', n=8)
    x0, x1 = sorted((s * 0.34, s * 0.40))
    box('chair', (x0, 0.50, 0.12), (x1, 0.80, 0.17), 'chrome'), box('chair', (x0, 0.50, -0.22), (x1, 0.80, -0.17), 'chrome')
    box('chair', (x0, 0.48, -0.24), (x1, 0.54, 0.30), 'chrome')
    box('chair', (min(s * 0.20, s * 0.23), 0.20, 0.30), (max(s * 0.20, s * 0.23), 0.52, 0.36), 'chrome')
box('chair', (-0.24, 0.16, 0.34), (0.24, 0.20, 0.60), 'chrome')
for k in range(5):
    box('chair', (-0.22, 0.20, 0.36 + 0.048 * k), (0.22, 0.212, 0.385 + 0.048 * k), 'rubber')

# Shut over a wrist on each arm of it.
for s in (-1, 1):
    x0, x1 = sorted((s * 0.27, s * 0.47))
    box('clamp', (x0, 0.99, 0.05), (x1, 1.02, 0.14), 'chrome')
    for x in (x0, x1 - 0.03):
        box('clamp', (x, 0.84, 0.05), (x + 0.03, 0.99, 0.14), 'chrome')
    box('clamp', (s * 0.37 - 0.03, 1.02, 0.07), (s * 0.37 + 0.03, 1.045, 0.12), 'copper')
# The dryer, on a pole out of the ceiling. (Its own origin is the middle of its lower edge.)
lathe('dryer', [(0.37, 0.0), (0.41, 0.0), (0.42, 0.03), (0.41, 0.06), (0.41, 0.24), (0.37, 0.38), (0.28, 0.49), (0.15, 0.56), (0.07, 0.58), (0.07, 0.64), (0.035, 0.66), (0.035, 3.4)], 'chrome', sides=28)
lathe('dryer', [(0.37, 0.0), (0.37, 0.22), (0.30, 0.38), (0, 0.46)][::-1], 'dark', sides=28)
lathe('dryer', [(0.415, 0.10), (0.425, 0.11), (0.425, 0.15), (0.415, 0.16)], 'red', sides=28)

# ------------------------------------------------------------------ a stool at the counter
lathe('stool', [(0, 0), (0.24, 0), (0.24, 0.02), (0.17, 0.05), (0.045, 0.08), (0.035, 0.12), (0.035, 0.52), (0.09, 0.56), (0.235, 0.57), (0.245, 0.585), (0.235, 0.60), (0.245, 0.615), (0.235, 0.63)], 'chrome')
lathe('stool', [(0.225, 0.63), (0.24, 0.65), (0.24, 0.68), (0.215, 0.71), (0.12, 0.725), (0, 0.73)], 'red')
lathe('stool', [(0.165, 0.20), (0.175, 0.19), (0.185, 0.20), (0.175, 0.21), (0.165, 0.20)], 'chrome')

# ------------------------------------------------------------------ the pole beside the door
lathe('caps', [(0, -0.10), (0.05, -0.09), (0.10, -0.05), (0.13, 0.0), (0.13, 0.05), (0.10, 0.06)], 'chrome')
lathe('caps', [(0.10, 0.94), (0.13, 0.95), (0.13, 1.0), (0.10, 1.05), (0.06, 1.09), (0.03, 1.10), (0.045, 1.14), (0.03, 1.18), (0, 1.19)], 'chrome')
lathe('pole', [(0.09, 0.06), (0.09, 0.94)], 'white', stripes=True, sides=20)

# ------------------------------------------------------------------ what it is all made of
im = np.zeros((S, S, 4))
im[..., 3] = 255
u = np.linspace(-1, 1, S)
rgb = lambda stops: np.stack([np.interp(u, [s[0] for s in stops], [(s[1] >> k & 255) for s in stops]) for k in (16, 8, 0)], -1)
LOOK = {
    # (Chrome: the floor from below, a dark line where that ends, and the sky from above.)
    'chrome': [(-1, 0x5A6068), (-0.5, 0x8E98A2), (-0.12, 0x3A4048), (0.02, 0x2E343C), (0.10, 0xE8F0F6), (0.45, 0xAEBAC6), (0.8, 0xD8E2EA), (1, 0xF6FAFF)],
    'red': [(-1, 0x4A0C10), (-0.2, 0x8E161C), (0.4, 0xC4242A), (0.85, 0xE0484A), (1, 0xF07A74)],
    'white': [(-1, 0x9AA0A6), (0, 0xDCE0E4), (1, 0xF8F8F6)],
    'copper': [(-1, 0x4E2416), (-0.3, 0x8C4426), (0.0, 0x5E2C1A), (0.12, 0xE89A66), (0.5, 0xC06C40), (0.85, 0xE8A070), (1, 0xFFD0A4)],
    'dark': [(-1, 0x2A1610), (1, 0x5A3420)],
    'pink': [(-1, 0xA04468), (0, 0xE07AA0), (1, 0xFFB4CC)],
    'rubber': [(-1, 0x101214), (1, 0x30343A)],
    'steel': [(-1, 0x70787E), (0, 0xA4AEB6), (1, 0xE4ECF2)],
}
for i, m in enumerate(BANDS):
    im[i * 16:i * 16 + 16, :, :3] = rgb(LOOK[m])[None]
y, x = np.mgrid[0:64, 0:68]
k = ((x / 64 * 2 + y / 60 * 2.5) % 2) / 2
im[128:192, :68, :3] = np.where((k < 0.25)[..., None], [206, 34, 40], np.where(((k > 0.5) & (k < 0.75))[..., None], [36, 84, 168], [244, 244, 240]))
Image.fromarray(im.astype('uint8'), 'RGBA').save(os.path.join(ASSETS, 'textures/entity/sanctum/diner.png'))
os.makedirs(os.path.join(ASSETS, 'meshes'), exist_ok=True)
with open(os.path.join(ASSETS, 'meshes/diner.bin'), 'wb') as f:
    f.write(struct.pack('>i', len(faces)))
    for name, qs in faces.items():
        f.write(struct.pack('>H', len(name)) + name.encode() + struct.pack('>i', len(qs)))
        for how, cs in qs:
            f.write(struct.pack('>b', how))
            for p, n, t in cs:
                f.write(struct.pack('>3h3b2H', *(round(v * 1024) for v in p), *(round(v * 127) for v in n), *(round(min(1, max(0, v)) * 65535) for v in t)))
print({k: len(v) for k, v in faces.items()})

# ------------------------------------------------------------------ hair, in greys: a strand to a column (client/render/PompadourLayer colours it)
rnd = np.random.default_rng(20)
g = 0.90 + 0.10 * rnd.random((1, 32)) - 0.16 * (rnd.random((1, 32)) < 0.22) + 0.05 * (rnd.random((32, 32)) - 0.5)
g[rnd.random((32, 32)) < 0.04] -= 0.10
h = np.zeros((32, 32, 4), np.uint8)
h[..., :3], h[..., 3] = (np.clip(g, 0, 1) * 255)[..., None], 255
Image.fromarray(h).save(os.path.join(ASSETS, 'textures/entity/hair.png'))
