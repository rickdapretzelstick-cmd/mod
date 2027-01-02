#!/usr/bin/env python3
"""The Evening Line's train carved out of small cubes, and the little one that runs round Idle Death Gamble's room.

It takes the smooth train tools/gen_bullet_train.py makes (its form and its paint), looks up every cube its surfaces pass
through, and keeps the sides that can be seen. A side of one cube is one pixel of the texture, so flat stretches are single
faces however many cubes they are of. Same file format and parts as the smooth one, so the scene draws either.
Run: python3 -B tools/voxel_train.py [preview folder]
"""
import os
import struct
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_bullet_train as T  # noqa: E402

DIRS = np.array([(1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)])
#         the size of a cube, and where one of their corners is
GRID = {'car': ((.1, .1, .1), (.05, 0, T.MID - T.HW)), 'nose': ((.1, .1, .1), (.05, 0, T.MID - T.HW)),
        'leaf': ((.095, .1, .065), (0, 0, T.MID - T.HW - .035)), 'strap': ((.03, .03, .03), (-.015, .005, -.015))}


def samples(part, tex, glow):
    """Points all over a part's faces, a few to a cube: where, which way it looks, colour, how it is lit, whether it is there."""
    cell = np.array(GRID[part][0])
    P, N, C, H = [], [], [], []
    for how, pts, ns, uvs in T.PARTS[part]:
        p, n, t = np.array(pts, float), np.array(ns, float), np.array(uvs, float)
        nu = int(np.ceil(max(np.linalg.norm(p[1] - p[0]), np.linalg.norm(p[2] - p[3])) / cell.min() * 2.5)) + 1
        nv = int(np.ceil(max(np.linalg.norm(p[3] - p[0]), np.linalg.norm(p[2] - p[1])) / cell.min() * 2.5)) + 1
        a, b = [v.ravel()[:, None] for v in np.meshgrid((np.arange(nu) + .5) / nu, (np.arange(nv) + .5) / nv, indexing='ij')]
        mix = lambda q: q[0] * (1 - a) * (1 - b) + q[1] * a * (1 - b) + q[2] * a * b + q[3] * (1 - a) * b
        uv = np.clip((mix(t) * T.AW).astype(int), 0, T.AW - 1)
        c = (glow if how == T.LIT else tex)[uv[:, 1], uv[:, 0]]
        ok = c[:, 3] > 127
        nn = mix(n)
        nn /= np.maximum(np.linalg.norm(nn, axis=1, keepdims=True), 1e-9)
        P.append(mix(p)[ok]), N.append(nn[ok]), C.append(c[ok, :3]), H.append(np.full(ok.sum(), how))
    return np.concatenate(P), np.concatenate(N), np.concatenate(C), np.concatenate(H)


def reach(solid, closed):
    """What air can be seen from: all that joins up with the outside ({closed}: ends along x that don't count as outside)."""
    air = np.zeros_like(solid)
    air[:, 0] = air[:, -1] = air[:, :, 0] = air[:, :, -1] = True
    if '-' not in closed:
        air[0] = True
    if '+' not in closed:
        air[-1] = True
    air &= ~solid
    while True:
        n = air.copy()
        for ax in range(3):
            a = np.moveaxis(n, ax, 0)
            a[1:] |= a[:-1]
            a[:-1] |= a[1:]
        n &= ~solid
        if (n == air).all():
            return air
        air = n


def carve(part, tex, glow):
    """Every side that shows: (cube, direction, colour, how it is lit, glow or none)."""
    cell, origin = [np.array(v, float) for v in GRID[part]]
    p, n, c, h = samples(part, tex, glow)
    # What is solid lies behind a face.
    at = np.floor((p - n * np.where(h == T.LIT, .012, .006)[:, None] - origin) / cell + 1e-6).astype(int)
    lo = at.min(0) - 2
    size = at.max(0) - lo + 3
    k = np.ravel_multi_index((at - lo).T, size)
    solid = np.zeros(np.prod(size), bool)
    solid[k[h != T.LIT]] = True
    # A cube's side takes its paint from what of the surface in it looks that way (or, if none does, from all of it).
    towards = np.maximum(n @ DIRS.T, 0) ** 2 + 1e-4
    sums = np.zeros((6, solid.size, 3)), np.zeros((6, solid.size)), np.zeros((6, solid.size)), np.zeros((6, solid.size, 3)), np.zeros((6, solid.size))
    skin, lamp = h != T.LIT, h == T.LIT
    for d in range(6):
        w = towards[:, d]
        for i in range(3):
            sums[0][d, :, i] = np.bincount(k[skin], w[skin] * c[skin, i], solid.size)
            sums[3][d, :, i] = np.bincount(k[lamp], w[lamp] * c[lamp, i], solid.size)
        sums[1][d] = np.bincount(k[skin], w[skin], solid.size)
        sums[2][d] = np.bincount(k[skin], w[skin] * (h[skin] == T.INNER), solid.size)
        sums[4][d] = np.bincount(k[lamp], w[lamp], solid.size)
    s3 = solid.reshape(size)
    air = reach(s3, {'car': '-+', 'nose': '-'}.get(part, ''))
    out = []
    for d in range(6):
        seen = s3 & np.roll(air, tuple(-DIRS[d]), (0, 1, 2))
        q = np.argwhere(seen)
        i = np.ravel_multi_index(q.T, size)
        w = np.maximum(sums[1][d][i], 1e-9)
        col = sums[0][d][i] / w[:, None]
        how = np.where(sums[2][d][i] / w > .5, T.INNER, T.OUT)
        lit = sums[4][d][i] > .35 * w
        gl = sums[3][d][i] / np.maximum(sums[4][d][i], 1e-9)[:, None]
        out += [(tuple(a + lo), d, tuple(b), int(e), tuple(g) if f else None) for a, b, e, f, g in zip(q, col, how, lit, gl)]
    return out


def grain(v):
    x, y, z = [int(a) & 0xFFFFFFFF for a in v]
    a = (x * 374761393 + y * 668265263 + z * 2147483647) & 0xFFFFFFFF
    a = ((a ^ a >> 13) * 1274126177) & 0xFFFFFFFF
    return ((a ^ a >> 16) & 0xFFFF) / 65535


def merge(sides):
    """Whole rectangles of sides that lie in one plane and are lit alike: (direction, how, plane, a, b, w, h, sides by place)."""
    planes = {}
    for v, d, c, how, g in sides:
        ax = d // 2
        u, w = [i for i in range(3) if i != ax]
        planes.setdefault((d, how, v[ax]), {})[v[u], v[w]] = (v, c, g)
    for (d, how, at), m in planes.items():
        left = set(m)
        for a, b in sorted(m):
            if (a, b) not in left:
                continue
            best = None
            # Longest first one way, then the other: whichever covers more.
            for turn in (0, 1):
                n = 1
                while ((a + n, b) if turn == 0 else (a, b + n)) in left and n < 500:
                    n += 1
                k = 1
                while all(((a + i, b + k) if turn == 0 else (a + k, b + i)) in left for i in range(n)) and k < 500:
                    k += 1
                if best is None or n * k > best[0] * best[1]:
                    best = (n, k) if turn == 0 else (k, n)
            w, h = best
            cells = [(a + i, b + j) for j in range(h) for i in range(w)]
            left -= set(cells)
            yield d, how, at, a, b, w, h, [m[q] for q in cells]


class Sheet:
    """The texture: rectangles packed onto shelves."""

    def __init__(self, size=1024, turn=True):
        self.size, self.turn, self.rects = size, turn, []

    def add(self, w, h, cells):
        self.rects.append((w, h, cells))
        return len(self.rects) - 1

    def pack(self):
        self.at = [None] * len(self.rects)
        x = y = tall = 0
        flip = lambda r: (r[1], r[0]) if self.turn and r[1] > r[0] else (r[0], r[1])
        for i in sorted(range(len(self.rects)), key=lambda i: (-flip(self.rects[i])[1], -flip(self.rects[i])[0])):
            w, h = flip(self.rects[i])
            if x + w > self.size:
                x, y, tall = 0, y + tall, 0
            self.at[i] = (x, y, self.turn and self.rects[i][1] > self.rects[i][0])
            x, tall = x + w, max(tall, h)
        assert y + tall <= self.size, 'the texture is full'
        self.used = y + tall
        rgb, glow = np.zeros((self.size, self.size, 4), 'uint8'), np.zeros((self.size, self.size, 4), 'uint8')
        for (w, h, cells), (x, y, turned) in zip(self.rects, self.at):
            for i, (v, c, g) in enumerate(cells):
                a, b = i % w, i // w
                px, py = (x + b, y + a) if turned else (x + a, y + b)
                k = .95 + .09 * grain(v)
                rgb[py, px] = [min(255, round(q * k)) for q in c] + [255]
                if g:
                    glow[py, px] = [min(255, round(q)) for q in g] + [255]
        return Image.fromarray(rgb, 'RGBA'), Image.fromarray(glow, 'RGBA')

    def uv(self, i, a, b):
        x, y, turned = self.at[i]
        w, h, _ = self.rects[i]
        # (A hair in, so that nothing bleeds.)
        a, b = min(max(a, .02), w - .02), min(max(b, .02), h - .02)
        return ((x + b, y + a) if turned else (x + a, y + b))


def build(parts, name, tex_name, folder, size=1024):
    """Writes a mesh and its two pictures. {parts}: {name: (cell, origin, sides)}"""
    sheet, todo = Sheet(size), {}
    for part, (cell, origin, sides) in parts.items():
        for d, how, at, a, b, w, h, cells in merge(sides):
            i = sheet.add(w, h, cells)
            ax = d // 2
            u, v = [k for k in range(3) if k != ax]
            pts, tc = [], []
            for p, q in ((0, 0), (w, 0), (w, h), (0, h)):
                e = [0.0] * 3
                e[ax], e[u], e[v] = at + (d % 2 == 0), a + p, b + q
                pts.append(np.array(e) * cell + origin)
                tc.append((p, q))
            n = DIRS[d].astype(float)
            if np.dot(np.cross(pts[1] - pts[0], pts[2] - pts[0]), n) < 0:
                pts, tc = pts[::-1], tc[::-1]
            todo.setdefault(part, []).append((how, pts, n, i, tc))
            if any(g for _, _, g in cells):
                todo[part].append((T.LIT, [p + n * .004 for p in pts], n, i, tc))
    rgb, glow = sheet.pack()
    final = {}
    for part, faces in todo.items():
        final[part] = [(how, pts, [n] * 4, [tuple(k / size for k in sheet.uv(i, *t)) for t in tc]) for how, pts, n, i, tc in faces]
    d = os.path.join(T.ASSETS, folder)
    rgb.save(os.path.join(d, tex_name + '.png'), optimize=True)
    glow.save(os.path.join(d, tex_name + '_glow.png'), optimize=True)
    f = os.path.join(T.ASSETS, 'meshes', name + '.bin')
    with open(f, 'wb') as o:
        o.write(struct.pack('>i', len(final)))
        for part, qs in final.items():
            b = part.encode()
            o.write(struct.pack('>H', len(b)) + b + struct.pack('>i', len(qs)))
            for how, pts, ns, uvs in qs:
                o.write(struct.pack('>b', how))
                for p, n, t in zip(pts, ns, uvs):
                    o.write(struct.pack('>3h3b2H', *(round(float(v) * 1024) for v in p), *(round(float(v) * 127) for v in n), *(round(v * 65535) for v in t)))
    print(name, {k: len(v) for k, v in final.items()}, 'sides', {k: len(v[2]) for k, v in parts.items()}, 'rows used', sheet.used, 'bytes', os.path.getsize(f))
    return final, rgb, glow


def little():
    """The gamble's own train car, a middle one with a nose at each end: 48 cubes long, 16 to a block."""
    L, W, H = 48, 14, 15
    v = {}
    for x in range(L):
        end = min(x, L - 1 - x)
        # The nose: lower and narrower toward the tip.
        k = min(1, (end + 1) / 10) ** .55
        w, h = max(2, round(W / 2 * (.5 + .5 * k))), max(5, round(H * (.38 + .62 * k)))
        for y in range(h):
            r = max(0, y - (h - 4))
            half = w - (0, 0, 1, 2, 4)[r + 1] if y > 0 else w - 1
            for z in range(-half, half):
                edge = z in (-half, half - 1)
                c = (242, 244, 246)
                g = None
                if y == 0:
                    c = (52, 56, 64)
                elif y < 3:
                    c = (206, 212, 219)
                elif y == 3:
                    c = (28, 170, 92)
                elif y == 4:
                    c = (232, 184, 70)
                if edge and 7 <= y <= 10 and end >= 9 and (x - 9) % 5 < 4:
                    c, g = (150, 214, 255), (170, 224, 255)
                if y >= h - 4 and 3 <= end <= 7 and abs(z + .5) < w - 2 and h > 7:
                    c = (26, 32, 42)
                if y in (2, 3) and end <= 1 and abs(z + .5) > 1:
                    c, g = (255, 246, 206), (255, 246, 206)
                if y == h - 1 and end > 12 and x % 12 in (4, 5, 6, 7) and abs(z + .5) < 2:
                    c = (150, 158, 168)
                v[x - L // 2, y, z] = (c, g)
    return [(p, d, c, T.INNER, g) for p, (c, g) in v.items() for d in range(6) if tuple(np.add(p, DIRS[d])) not in v]


if __name__ == '__main__':
    tex, glow = T.paint()
    T.mesh()
    A, G = np.asarray(tex, float), np.asarray(glow, float)
    parts = {p: (np.array(GRID[p][0]), np.array(GRID[p][1], float), carve(p, A, G)) for p in GRID}
    final, rgb, gl = build(parts, 'voxel_train', 'voxel_train', 'textures/entity/sanctum')
    car, crgb, cgl = build({'car': (np.array([1 / 16] * 3), np.zeros(3), little())}, 'gamble_car', 'gamble_car', 'textures/entity', 128)
    if len(sys.argv) > 1:
        from concurrent.futures import ProcessPoolExecutor
        V = [((27, 2.2, -5), (15, .9, 5.2), 50, 0), ((1.5, 1.9, -7.5), (4.5, 1.4, 4), 60, 1), ((33, 1.6, 5.5), (15, 1.2, 5.5), 28, 0), ((-9, 1.8, 5.5), (5, 1.4, 5.5), 65, 1)]
        T.PARTS.clear(), T.PARTS.update(final)
        T.AW = 1024
        f = [os.path.join(sys.argv[1], 'v%d.png' % i) for i in range(5)]
        with ProcessPoolExecutor(4) as ex:
            list(ex.map(T.look, [rgb] * 4, [gl] * 4, [v[0] for v in V], [v[1] for v in V], f, [v[2] for v in V], [(960, 540)] * 4, [v[3] for v in V]))
        s = Image.new('RGB', (1920, 1080))
        for i in range(4):
            s.paste(Image.open(f[i]), (i % 2 * 960, i // 2 * 540))
        s.save(os.path.join(sys.argv[1], 'voxel.png'))
        T.PARTS.clear(), T.PARTS.update(car)
        T.AW = 128
        T.look(crgb, cgl, (2.4, 1.5, -2.6), (0, .45, 0), f[4], 40)
