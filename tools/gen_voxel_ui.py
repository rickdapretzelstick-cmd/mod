#!/usr/bin/env python3
"""The HUD's cubes: builds every fighter's buttons, meter, links and bars out of voxels and bakes them, lit, for the game.

    python3 tools/gen_voxel_ui.py [--sheet OUT.png]
        -> assets/jjk/textures/gui/voxel/<set>_<scale>.png and assets/jjk/voxel_ui.json (where everything is on them)

A model is a heap of cubes on a table, seen from above and a little from the front: a cube's top is what faces you, and its near
side shows under it, so what stands higher shows more side. It is lit from the upper left: cubes throw shadows on lower ones, sit
darker in corners, and glowing ones light what is round them. Each is baked once per GUI scale (1 to 5; bigger ones use
these at twice the size), so a cube is always a whole number of screen pixels: nothing is stretched or blurred.

To change a fighter's look, change their builder below and run this again. Nothing here is edited by hand afterwards.
"""
import argparse
import json
import math
import os
from concurrent.futures import ProcessPoolExecutor


os.environ.setdefault('OPENBLAS_NUM_THREADS', '1')  # (the sheets are baked side by side already)
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/jjk')
SCALES = (1, 2, 3, 4, 5)


def rgb(h):
    return np.array([h >> 16 & 255, h >> 8 & 255, h & 255], float)


def noise(x, y, z, s=0):
    """The same small difference for the same cube, every time."""
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + s * 1274126177) & 0xFFFFFFFF
    n = (n ^ n >> 13) * 1274126177 & 0xFFFFFFFF
    return ((n ^ n >> 16) & 7) / 7


class Mat:
    """What a cube is made of: its colour, how much cubes of it differ, and whether it glows."""

    def __init__(self, color, vary=.06, glow=0.0, shine=0.0):
        self.color, self.vary, self.glow, self.shine = rgb(color), vary, glow, shine


class Model:
    """Cubes by place: x right, y toward you, z up. ``c``: how many GUI pixels a cube is across."""

    def __init__(self, w, h, c=2):
        self.w, self.h, self.c, self.at, self.part = w, h, c, {}, {}
        # (How far a cube's side shows, in GUI pixels, where it isn't half of it.)
        self.deep = 0

    def put(self, x, y, z0, z1, mat, part=0):
        """A pillar from z0 up to (not with) z1."""
        for z in range(z0, z1):
            self.at[x, y, z] = mat
            self.part[x, y, z] = part

    def top(self, x, y):
        zs = [z for (a, b, z) in self.at if a == x and b == y]
        return max(zs) + 1 if zs else 0

    def cut(self, x, y):
        for k in [k for k in self.at if k[0] == x and k[1] == y]:
            del self.at[k]
            del self.part[k]

    def paint(self, x, y, mat):
        """Only the top cube there."""
        z = self.top(x, y) - 1
        if z >= 0:
            self.at[x, y, z] = mat

    def lower(self, by=1):
        """Sunk into the table."""
        m = Model(self.w, self.h, self.c)
        for (x, y, z), mat in self.at.items():
            if z >= by or (x, y, z + by) not in self.at and z == 0:
                m.at[x, y, max(0, z - by)], m.part[x, y, max(0, z - by)] = mat, self.part[x, y, z]
        return m

    def dull(self, keep=.35, dark=.55):
        """Gone out: grey, dark, and nothing glows."""
        def f(mat):
            n = Mat(0, mat.vary)
            grey = mat.color @ (.3, .59, .11)
            if mat.glow:
                grey *= .45
            n.color = (grey + (mat.color * (.45 if mat.glow else 1) - grey) * keep) * dark
            return n
        seen = {}
        m = Model(self.w, self.h, self.c)
        m.part = dict(self.part)
        for k, mat in self.at.items():
            m.at[k] = seen.setdefault(id(mat), f(mat))
        return m


PAD = 5  # GUI pixels round every model, for shadows, glow and height


def render(m, scale, part=None, shadow=.42, lift=0, halo=0.0):
    """The model as an RGBA picture; only one of its parts if asked (still lit and shaded by the rest)."""
    u = m.c * scale
    d = m.deep * scale if m.deep else max(1, round(u / 2))
    pad = PAD * scale
    W, H = m.w * u + 2 * pad, m.h * u + 2 * pad
    out = np.zeros((H, W, 4))
    occ = m.at
    light = [(k, v) for k, v in occ.items() if v.glow]
    spill = {}
    for (x, y, z), v in light:
        for a in range(-2, 3):
            for b in range(-2, 3):
                for e in range(-1, 2):
                    k = (x + a, y + b, z + e)
                    if k in occ and not occ[k].glow:
                        q = a * a + b * b + e * e
                        if q <= 5:
                            old = spill.get(k)
                            add = v.color * v.glow * .30 / q
                            if old is None or add.sum() > old.sum():
                                spill[k] = add

    mine = [k for k in occ if part is None or m.part[k] == part]
    # What it throws on the world behind it.
    if shadow:
        off = scale * (1 + lift)
        # (Of a model in parts, the first has the shadow of them all.)
        for x, y in {(k[0], k[1]) for k in (occ if part == 0 else () if part else mine)}:
            X, Y = pad + x * u + off, pad + y * u + off + max(1, scale // 2)
            out[Y:Y + u, X:X + u] = (0, 0, 0, shadow)
    # Light on the air round it, in cubes too.
    if halo:
        for (x, y, z), v in light:
            if part is not None and m.part[x, y, z] != part:
                continue
            for a in range(-2, 3):
                for b in range(-2, 3):
                    if (x + a, y + b, 0) in occ or abs(a) + abs(b) > 2:
                        continue
                    X, Y = pad + (x + a) * u, pad + (y + b) * u - z * d
                    if X < 0 or Y < 0 or X + u > W or Y + u > H:
                        continue
                    al = halo * v.glow * (.5 if abs(a) + abs(b) == 1 else .22)
                    cell = out[Y:Y + u, X:X + u]
                    keep = cell[..., 3] < al + 1e-6
                    cell[keep] = (*v.color, al)
                    dark = ~keep & (cell[..., :3].sum(-1) == 0)
                    cell[dark, :3] = v.color * .5

    line = max(1, scale // 2)

    def box(x0, y0, x1, y1, color):
        x0, y0 = max(0, x0), max(0, y0)
        out[y0:max(y0, y1), x0:max(x0, x1), :3] = np.clip(color, 0, 255)
        out[y0:max(y0, y1), x0:max(x0, x1), 3] = 1

    def mul(x0, y0, x1, y1, f, add=0.0):
        s = out[max(0, y0):max(0, y1), max(0, x0):max(0, x1), :3]
        np.clip(s * f + add, 0, 255, out=s)

    for x, y, z in sorted(mine, key=lambda k: (k[1], k[2], k[0])):
        v = occ[x, y, z]
        X, Y = pad + x * u, pad + y * u - z * d
        n = 1 + v.vary * (noise(x, y, z) * 2 - 1)
        extra = spill.get((x, y, z), 0)
        if (x, y + 1, z) not in occ:
            # Its near side.
            f = .56 if not v.glow else .74
            if (x - 1, y + 1, z) in occ:
                f *= .8
            box(X, Y + u - d, X + u, Y + u, v.color * n * f + extra * .8)
            # (Darker where it stands on something, and along the right edge of it.)
            if u >= 4:
                if (x, y, z - 1) not in occ or z == 0:
                    mul(X, Y + u - line, X + u, Y + u, .72)
                mul(X + u - line, Y + u - d, X + u, Y + u, .84)
        if (x, y, z + 1) in occ:
            continue
        Y -= d
        f = .94 + .045 * min(z, 4)
        shade = any((x - k, y - k, z + k) in occ for k in (1, 2, 3)) or (x - 1, y, z + 1) in occ or (x, y - 1, z + 1) in occ
        if v.glow:
            f = 1.0 + .25 * v.glow * (noise(x, y, z, 5) - .35)
        elif shade:
            f *= .66
        box(X, Y, X + u, Y + u, v.color * n * f + extra)
        if u < 3:
            continue
        # The seams between cubes, and the light caught by an edge with nothing beyond it.
        soft = .5 if v.glow else 1
        mul(X + u - line, Y, X + u, Y + u, 1 - .10 * soft)
        mul(X, Y + u - line, X + u, Y + u, 1 - .13 * soft)
        mul(X, Y, X + u, Y + line, 1 + .07 * soft, 5 * soft)
        mul(X, Y, X + line, Y + u, 1 + .04 * soft, 3 * soft)
        if (x, y - 1, z) not in occ:
            mul(X, Y, X + u, Y + line, 1.16, 16 + 60 * v.shine)
        if (x - 1, y, z) not in occ:
            mul(X, Y, X + line, Y + u, 1.10, 9 + 40 * v.shine)
        if (x + 1, y, z) not in occ:
            mul(X + u - line, Y, X + u, Y + u, .86)
        # Darker in the corner of something taller.
        if not v.glow and u >= 4:
            if (x, y - 1, z + 1) in occ:
                mul(X, Y, X + u, Y + 2 * line, .74)
            if (x - 1, y, z + 1) in occ:
                mul(X, Y, X + 2 * line, Y + u, .78)
            if (x + 1, y, z + 1) in occ:
                mul(X + u - line, Y, X + u, Y + u, .84)
    # (In steps too small to see, which halves the files.)
    im = out.copy()
    im[..., :3] = np.minimum(255, np.round(im[..., :3] / 6) * 6)
    im[..., 3] = np.round(im[..., 3] * 255 / 15) * 15
    im[im[..., 3] == 0] = 0
    return Image.fromarray(np.uint8(np.clip(im + .5, 0, 255)), 'RGBA')


# ------------------------------------------------------------------------------------------------ the fighters
#
# Each has: button(n, hot) -> Model (n: how many GUI pixels across; hot: the ultimate, ready), meter(fill) -> (Model, x0, x1) with the
# cubes between x0 and x1 empty (None) or full of ``fill``'s colour, bar(fill) the same for small ones, and link() for what is between
# two buttons, or None. WHITE fills are for the game to colour.

METER, BAR = 184, 136
WHITE = Mat(0xF4F4F4, .05, .55)


def grid(n, c):
    return max(4, n // c)


class Gojo:
    """Clean pale cubes that float and never quite touch; blue and red at their corners."""
    name, lift, parts = 'gojo', 1, 5
    PALE, EDGE, DEEP = Mat(0xDCE8F6, .035), Mat(0xF6FAFF, .02, 0, .2), Mat(0x22345E, .06)
    BLUE, RED, VIOLET = Mat(0x3D9BFF, .1, .8), Mat(0xFF4038, .1, .8), Mat(0xA45CFF, .1, .9)
    awake = False

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        e = n - 1
        for y in range(n):
            for x in range(n):
                out = min(x, e - x), min(y, e - y)
                if sum(out) < 3 and max(out) < 3 or min(out) < 1:
                    continue
                rim = min(out) == 1 or sum(out) == 3
                m.put(x, y, 0, 1, self.PALE)
                m.put(x, y, 1, 2, self.EDGE if rim else self.PALE)
                if rim and (hot or self.awake):
                    m.put(x, y, 1, 2, self.VIOLET if hot else Mat(0x8FE6FF, .08, .7))
        pair = (self.VIOLET, self.VIOLET) if hot else (Mat(0x7FF0FF, .05, 1),) * 2 if self.awake else (self.BLUE, self.RED)
        for i, (x, y) in enumerate(((0, 0), (e, 0), (0, e), (e, e))):
            m.put(x, y, 0, 2, pair[i % 2], i + 1)
        return m

    def meter(self, fill):
        m = Model(METER // 2, 5)
        for x in range(m.w):
            i = x - 8
            if 0 <= i < m.w - 16 and i % 4 != 3:
                t = i / (m.w - 17)
                if fill is None:
                    for y in (1, 2, 3):
                        m.put(x, y, 0, 1, self.DEEP)
                else:
                    a, b = (rgb(0xE8FCFF), rgb(0x49C4FF)) if self.awake else (self.BLUE.color, self.VIOLET.color)
                    f = fill if fill is WHITE else Mat(0, .07, .7)
                    if fill is not WHITE:
                        f.color = a + (b - a) * t
                    for y in (1, 2, 3):
                        m.put(x, y, 0, 2, f)
        left, right = (Mat(0x7FF0FF, .05, .9), Mat(0x7FF0FF, .05, .9)) if self.awake else (self.BLUE, self.RED)
        for at, mat in ((0, left), (m.w - 5, right)):
            for y in range(5):
                for x in range(5):
                    r = math.hypot(x - 2, y - 2)
                    if r < 2.5:
                        m.put(at + x, y, 0, 3 if r < 1 else 2 if r < 1.9 else 1, mat)
            m.at[at + 2, 2, 2] = Mat(0xFFFFFF, 0, 1)
        return m, 8, m.w - 8

    def bar(self, fill):
        m = Model(BAR // 2, 3)
        for x in range(m.w):
            if x % 4 == 3:
                continue
            for y in range(3):
                m.put(x, y, 0, 1 if fill is None else 2, self.DEEP if fill is None else fill)
        return m, 0, m.w - 1

    def link(self):
        return None

    def frame(self, k, i, corner):
        if corner:
            return (self.BLUE if not self.awake else Mat(0x7FF0FF, .05, 1), 2) if k == 0 else None
        if k < 2 and i % 4 != 3:
            return self.EDGE if k == 0 else self.PALE, 2
        return None

    INNER = Mat(0x18233F, .05)


class SixEyes(Gojo):
    name, awake = 'gojo_awake', True
    PALE, EDGE = Mat(0xF2F8FF, .02), Mat(0xFFFFFF, .01, 0, .3)


class Yuji:
    """Plain, solid blocks, as big as they come, with cursed energy burning under them."""
    name, lift, parts = 'yuji', 0, 1
    STONE, TOP, CYAN = Mat(0x46505E, .09), Mat(0x5A6676, .08), Mat(0x52E4FF, .18, .9)
    DARK = Mat(0x1B2530, .1)

    def button(self, n, hot=False, v=0):
        n = grid(n, 3)
        m = Model(n, n, 3)
        fire = Mat(0xFF4A4A, .2, 1) if hot else self.CYAN
        for y in range(n):
            for x in range(n):
                edge = x in (0, n - 1) or y in (0, n - 1)
                m.put(x, y, 0, 1, fire if edge else self.STONE)
                m.put(x, y, 1, 3, self.TOP if edge else self.STONE)
        return m

    def meter(self, fill):
        m = Model(61, 3, 3)
        for x in range(m.w):
            cap = x < 3 or x >= m.w - 3
            for y in range(3):
                if cap:
                    m.put(x, y, 0, 2, self.TOP if y == 0 else self.STONE)
                elif y != 1:
                    m.put(x, y, 0, 1, self.TOP if y == 0 else self.STONE)
                elif fill is None:
                    m.put(x, y, 0, 1, self.DARK)
                else:
                    m.put(x, y, 0, 2, fill if fill is WHITE else self.CYAN)
        return m, 3, m.w - 3

    def bar(self, fill):
        m = Model(45, 2, 3)
        for x in range(m.w):
            for y in range(2):
                m.put(x, y, 0, 1, self.DARK if fill is None else fill)
        return m, 0, m.w

    def link(self):
        return None

    def frame(self, k, i, corner):
        if k == 0:
            return self.TOP, 3
        return (self.STONE, 2) if k == 1 and corner else None

    INNER, FRAME_C = Mat(0x1C232C, .06), 3


class Sukuna:
    """The King of Curses: black beams under a roof with its corners turned up, and blood red between them."""
    name, lift, parts = 'yuji_awake', 0, 1
    BLACK, ROOF, RED, BONE = Mat(0x1E1518, .14), Mat(0x332429, .12, 0, .1), Mat(0xC01424, .16, .55), Mat(0xE8DCC8, .06)
    POST = Mat(0x8C1420, .1)

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        e = n - 1
        for y in range(1, n):
            for x in range(n):
                side = min(x, e - x)
                if y == 1:
                    m.put(x, y, 0, 4, self.ROOF)
                elif y == 2 and side >= 1:
                    m.put(x, y, 0, 3, self.POST if not hot else self.RED)
                elif y == e:
                    m.put(x, y, 0, 2, self.ROOF)
                elif side == 1 and y > 2:
                    m.put(x, y, 0, 3, self.RED if hot else self.POST)
                elif side > 1 and y > 2:
                    m.put(x, y, 0, 1, Mat(0xE8203A, .12, .8) if hot else self.BLACK)
        for x in (0, e):
            m.put(x, 0, 0, 5, self.BONE if not hot else Mat(0xFF5A50, .05, .9))
        return m

    def meter(self, fill):
        m = Model(METER // 2, 6)
        e = m.w - 1
        for x in range(m.w):
            side = min(x, e - x)
            m.put(x, 1, 0, 3, self.ROOF)
            if side < 3:
                m.put(x, 0, 0, 4, self.ROOF if side else self.BONE)
            for y in (2, 3, 4):
                if side < 2:
                    continue
                if side in (2, 3) or (x - 4) % 12 == 11:
                    m.put(x, y, 0, 2, self.POST)
                elif fill is None:
                    m.put(x, y, 0, 1, self.BLACK)
                else:
                    m.put(x, y, 0, 1, fill if fill is WHITE else Mat(0xE01A2C if y != 2 else 0xFF5048, .16, .8))
            if side >= 1:
                m.put(x, 5, 0, 2, self.ROOF)
        return m, 4, m.w - 4

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            m.put(x, 0, 0, 2, self.ROOF)
            for y in (1, 2):
                m.put(x, y, 0, 1, self.BLACK if fill is None else fill)
            m.put(x, 3, 0, 1, self.ROOF)
        return m, 0, m.w

    def link(self):
        m = Model(4, 2)
        for x in range(4):
            m.put(x, 0, 0, 2, self.POST)
        return m

    def frame(self, k, i, corner):
        if corner and k == 0:
            return self.BONE, 5
        return (self.ROOF, 3) if k == 0 else (self.POST, 2) if k == 1 else None

    INNER = Mat(0x1A1114, .1)


class Yuta:
    """Black and white like Rika, and the ring on its chain."""
    name, lift, parts = 'yuta', 0, 1
    WHITE_, BLACK, PINK, GREY = Mat(0xF0EEF4, .05, 0, .2), Mat(0x17131C, .15), Mat(0xFF7BEA, .1, .9), Mat(0x8E8A98, .08)
    awake = False

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        mid = (n - 1) / 2
        for y in range(n):
            for x in range(n):
                r = math.hypot(x - mid, y - mid)
                if r > n / 2 + .12:
                    continue
                if r > n / 2 - 1.05:
                    band = self.WHITE_
                    if self.awake and (x + y) % 2 or hot:
                        band = self.PINK
                    m.put(x, y, 0, 3, band)
                else:
                    m.put(x, y, 0, 1, self.BLACK)
        gem = [mid] if n % 2 else [mid - .5, mid + .5]
        for x in gem:
            m.put(int(x), 0, 0, 5, self.PINK)
            if self.awake:
                m.put(int(x), n - 1, 0, 4, self.PINK)
        if self.awake:
            # Her claws, closing over it.
            e = n - 1
            for x, y in ((1, 0), (e - 1, 0), (1, e), (e - 1, e), (0, 1), (e, 1), (0, e - 1), (e, e - 1)):
                m.put(x, y, 0, 4, self.BLACK if not hot else self.PINK)
        return m

    def meter(self, fill):
        m = Model(METER // 2, 7)
        x0, x1 = 8, m.w
        for x in range(x0, m.w):
            i = (x - x0) % 7
            for y in range(1, 6):
                edge = y in (1, 5) or i in (0, 6)
                corner = y in (1, 5) and i in (0, 6)
                if corner:
                    # (Where one link goes through the next.)
                    continue
                if edge:
                    m.put(x, y, 0, 2, self.GREY if i in (0, 6) else self.WHITE_ if not self.awake else self.BLACK)
                elif fill is None:
                    m.put(x, y, 0, 1, self.BLACK)
                else:
                    m.put(x, y, 0, 1, fill if fill is WHITE else Mat(0xFF7BEA if self.awake else 0xF0A8FF, .1, .7))
        # The ring itself.
        for y in range(7):
            for x in range(8):
                r = math.hypot(x - 3.5, y - 3)
                if 2.4 < r < 3.9:
                    m.put(x, y, 0, 3, self.WHITE_)
                elif r <= 2.4:
                    m.put(x, y, 0, 1, self.BLACK)
        for x in (3, 4):
            m.put(x, 0, 0, 4, self.PINK)
        return m, x0, x1

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            for y in range(4):
                if y in (0, 3):
                    m.put(x, y, 0, 2, self.WHITE_ if x % 5 else self.GREY)
                else:
                    m.put(x, y, 0, 1, self.BLACK if fill is None else fill)
        return m, 0, m.w

    def link(self):
        m = Model(5, 3)
        for x in range(5):
            for y in range(3):
                if (x in (0, 4) or y in (0, 2)) and not (x in (0, 4) and y in (0, 2)):
                    m.put(x, y, 0, 1, self.GREY)
        return m

    def frame(self, k, i, corner):
        if corner and k < 2:
            return (self.PINK, 4) if k == 0 else (self.WHITE_, 3)
        if k == 0 and i % 6 != 5 or k == 1 and i % 6 in (4, 5, 0):
            return self.GREY if i % 6 in (4, 5, 0) else self.BLACK if self.awake else self.WHITE_, 3
        return None

    INNER = Mat(0x17131C, .08)


class TrueLove(Yuta):
    name, awake = 'yuta_awake', True


class Rika:
    """Rika's own moveset: her pale claws closed over black, and her spine for a meter."""
    name, lift, parts = 'rika', 0, 1
    BONE, OLD, BLACK, FLESH = Mat(0xEDE6EE, .05, 0, .25), Mat(0xB3A6BA, .07), Mat(0x120E18, .2), Mat(0x3A3145, .1)
    PINK = Mat(0xF76BFF, .12, 1)

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        e = n - 1
        for y in range(1, e):
            for x in range(1, e):
                rim = x in (1, e - 1) or y in (1, e - 1)
                if rim and (x in (1, e - 1)) == (y in (1, e - 1)):
                    continue
                m.put(x, y, 0, 1, (self.PINK if hot else self.FLESH) if rim else self.BLACK)
        # Three claws down from above, longest in the middle, and a thumb up from under.
        mid = n // 2
        for i, x in enumerate((1, mid, e - 1)):
            long = 2 if i == 1 else 3
            for y in range(long):
                m.put(x, y, 0, 5 - y, self.BONE if y else self.OLD)
            if i != 1:
                # (Curling in at the sides.)
                out = 0 if i == 0 else e
                for y in range(1, 4):
                    m.put(out, y + 1, 0, 4, self.OLD if y == 1 else self.BONE)
        for x, y, z in ((0, e - 2, 3), (1, e - 1, 4), (2, e, 3), (e, e - 2, 3), (e - 1, e - 1, 4), (e - 2, e, 3)):
            m.put(x, y, 0, z, self.BONE)
        return m

    def meter(self, fill):
        m = Model(METER // 2, 7)
        for x in range(m.w):
            i = x % 6
            for y in range(7):
                if i in (0, 1) and y in (0, 6):
                    # The spines of each bone, leaning back.
                    if i == 0:
                        m.put(x, y, 0, 3, self.OLD)
                elif y in (1, 5):
                    if i < 4:
                        m.put(x, y, 0, 3 if i in (1, 2) else 2, self.BONE)
                elif 2 <= y <= 4:
                    if i in (4, 5):
                        m.put(x, y, 0, 1, self.FLESH if y != 3 else self.BLACK if fill is None else fill if fill is WHITE else self.PINK)
                    elif fill is None:
                        m.put(x, y, 0, 1, self.BLACK)
                    else:
                        m.put(x, y, 0, 1, fill if fill is WHITE else self.PINK)
        return m, 0, m.w

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            for y in (0, 3):
                m.put(x, y, 0, 3 if x % 5 == 1 else 2, self.BONE if x % 5 < 3 else self.OLD)
            for y in (1, 2):
                m.put(x, y, 0, 1, self.BLACK if fill is None else fill)
        return m, 0, m.w

    def link(self):
        return None

    def frame(self, k, i, corner):
        if corner:
            return (self.BONE, 5 - k) if k < 3 else None
        if k == 0:
            return (self.OLD, 3) if i % 4 == 0 else None
        return (self.BONE if i % 4 != 3 else self.OLD, 3 if i % 4 == 0 else 2) if k == 1 else None

    INNER = Mat(0x120E18, .1)


class Hakari:
    """Each move a reel in a gold frame with bulbs down its sides, and the meter a rail of pachinko balls."""
    name, lift, parts = 'hakari', 0, 1
    GOLD, DARK = Mat(0xE8B23A, .07, 0, .3), Mat(0x3A1028, .12)
    PINK, LAMP, REEL = Mat(0xFF4FA8, .1, .9), Mat(0xFFF0B0, .05, .9), Mat(0xF6F0EA, .02)
    BALLS = (0xFF5CB0, 0xFFD060)

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        e = n - 1
        for y in range(n):
            for x in range(n):
                if x in (0, e):
                    lit = (y + (x > 0)) % 2 == 0
                    m.put(x, y, 0, 2, self.GOLD)
                    if 0 < y < e:
                        m.put(x, y, 2, 3, self.PINK if lit else self.LAMP)
                elif y in (0, e):
                    m.put(x, y, 0, 3, self.PINK if hot else self.GOLD)
                else:
                    # The reel's round: it comes out toward you in the middle.
                    far = abs(y - e / 2) / (e / 2)
                    shade = Mat(0, .015, .12)
                    shade.color = (rgb(0xFFE38A) if hot else self.REEL.color) * (1 - .5 * far ** 3)
                    m.put(x, y, 0, 1, shade)
        return m

    def rail(self, wide, fill, ball, c):
        """Two gold rails with bulbs along them, and balls (so many cubes across) lying between."""
        h = ball + 4
        m = Model(wide, h, c)
        for x in range(wide):
            end = x < 2 or x >= wide - 2
            for y in range(h):
                side = y < 2 or y >= h - 2
                m.put(x, y, 0, 2 if y >= h - 2 else 4 if side or end else 1, self.GOLD if side or end else self.DARK)
            if x % 8 in (3, 4) and not end:
                lamp = (self.PINK, self.LAMP)[x // 8 % 2]
                m.put(x, 0, 4, 5, lamp)
                m.put(x, h - 1, 2, 3, lamp)
        if fill is None:
            return m, 2, wide - 2
        mid = (ball - 1) / 2
        for i in range((wide - 4) // ball):
            color = Mat(self.BALLS[i % 2], .02, .25, .6) if fill is not WHITE else WHITE
            for a in range(ball):
                for b in range(ball):
                    q = math.hypot(a - mid, b - mid)
                    if q <= ball / 2:
                        m.put(2 + i * ball + a, 2 + b, 1, 2 + round(2.6 * (1 - (q / (ball / 2)) ** 2)), color)
            for a, b in ((1, 1), (2, 1)):
                x, y = 2 + i * ball + a, 2 + b
                m.at[x, y, m.top(x, y) - 1] = Mat(0xFFFFFF, 0, .6)
        return m, 2, wide - 2

    def meter(self, fill):
        return self.rail(METER, fill, 6, 1)

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            m.put(x, 0, 0, 2, self.GOLD)
            m.put(x, 3, 0, 2, self.GOLD)
            for y in (1, 2):
                m.put(x, y, 0, 1, self.DARK if fill is None else fill)
        return m, 0, m.w

    def link(self):
        m = Model(4, 5)
        for x in range(4):
            for y in (0, 4):
                m.put(x, y, 0, 2, self.GOLD)
        return m

    def frame(self, k, i, corner):
        if k == 0:
            return ((self.PINK, self.LAMP)[i // 3 % 2], 4) if i % 3 == 1 and not corner else (self.GOLD, 3)
        return (self.GOLD, 2) if k == 1 else None

    INNER = Mat(0x240C1A, .06)


class Jackpot(Hakari):
    name = 'hakari_awake'

    def timer(self, fill):
        """The Jackpot's own clock: the same rail, as big as the moment."""
        return self.rail(124, fill, 5, 2)
    PINK, LAMP, DARK = Mat(0x3CFF96, .1, 1), Mat(0xFFFFFF, .02, 1), Mat(0x0C3A22, .12)
    REEL, BALLS = Mat(0xE4FFEE, .02), (0x3CE88A, 0xB8FFD8)


class Ryu:
    """The mouth of a cannon: charcoal iron in steps, going down to what is about to come out."""
    name, lift, parts = 'ryu', 0, 1
    IRON, STEP, BORE, BOLT = Mat(0x3A3F48, .12), Mat(0x2A2E36, .1), Mat(0x10151E, .1), Mat(0x8A939F, .05, 0, .2)
    HEAT = Mat(0x4FB2FF, .16, .9)
    RIM = Mat(0x4C535F, .1, 0, .1)

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        e = n - 1
        fire = Mat(0xFF8A30, .16, 1) if hot else self.HEAT
        for y in range(n):
            for x in range(n):
                a, b = min(x, e - x), min(y, e - y)
                if a + b < 2:
                    continue
                edge = min(a, b) == 0 or a + b == 2
                if edge:
                    m.put(x, y, 0, 4, self.RIM)
                elif min(a, b) == 1 or a + b == 3:
                    m.put(x, y, 0, 2, fire)
                else:
                    m.put(x, y, 0, 1, self.BORE)
        for x, y in ((0, 2), (e, 2), (0, e - 2), (e, e - 2)):
            m.paint(x, y, self.BOLT)
        return m

    def meter(self, fill):
        m = Model(METER // 2, 5)
        for x in range(m.w):
            band = x % 11 == 6
            breech, mouth = x < 4, x >= m.w - 5
            for y in range(5):
                z = (1, 2, 2, 2, 1)[y] + (1 if band or breech else 0) + (2 if mouth else 0)
                m.put(x, y, 0, z, self.RIM if band or mouth or breech else self.IRON)
                if y in (1, 2, 3) and not (band or breech or mouth):
                    m.cut(x, y)
                    m.put(x, y, 0, 1, self.BORE if fill is None else fill if fill is WHITE else self.HEAT)
        for x in (1, m.w - 2):
            for y in (1, 3):
                m.paint(x, y, self.BOLT)
        return m, 4, m.w - 5

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            band = x % 9 == 4
            m.put(x, 0, 0, 3 if band else 2, self.RIM)
            m.put(x, 3, 0, 3 if band else 2, self.IRON)
            for y in (1, 2):
                m.put(x, y, 0, 1, self.BORE if fill is None else fill)
        return m, 0, m.w

    def link(self):
        m = Model(4, 4)
        for x in range(4):
            for y in range(4):
                m.put(x, y, 0, 2 if y in (1, 2) else 1, self.STEP)
        return m

    def frame(self, k, i, corner):
        if corner:
            return (self.BOLT if k == 1 else self.RIM, 4) if k < 3 else None
        if k == 0:
            return self.RIM if i % 6 == 0 else self.IRON, 4 if i % 6 == 0 else 3
        return (self.HEAT, 1) if k == 1 else None

    INNER = Mat(0x171B22, .07)


class Decadence(Ryu):
    name = 'ryu_awake'
    RIM, IRON, BOLT = Mat(0xD89A34, .08, 0, .35), Mat(0x7A5220, .1), Mat(0xFFF0C0, .04, .3)
    HEAT, BORE, STEP = Mat(0xFFC850, .16, 1), Mat(0x3A1C08, .12), Mat(0x5A3A14, .1)


class Miwa:
    """One sword: every move a slip of lacquer with an edge ground on to it, the meter the blade coming out of its sheath."""
    name, lift, parts = 'miwa', 0, 1
    NAVY, SHEEN, STEEL, WHITE_ = Mat(0x1C2A55, .05), Mat(0x31478A, .04), Mat(0xB9C8DE, .03, 0, .2), Mat(0xF4F9FF, .01, .35)
    GOLD, WRAP = Mat(0xD9B45A, .05, 0, .2), Mat(0xE4E8F2, .04)
    awake = False

    def button(self, n, hot=False, v=0):
        m = Model(n, n, 1)
        lean = max(3, n // 4)
        for y in range(1, n - 1):
            s = round((n - 2 - y) * lean / (n - 3))
            x0, x1 = s, n - 1 - lean + s
            for x in range(x0, x1 + 1):
                # The edge: bright steel down the right side, with the line of its temper beside it.
                k = x1 - x
                if k == 0:
                    m.put(x, y, 0, 1, self.WHITE_)
                elif k <= 2:
                    m.put(x, y, 0, 2, self.STEEL if k == 1 else self.WHITE_ if (y + k) % 3 else self.STEEL)
                elif y in (1, n - 2) or k == x1 - x0:
                    m.put(x, y, 0, 3, self.GOLD if hot or self.awake else self.SHEEN)
                else:
                    m.put(x, y, 0, 2, (self.STEEL if self.awake else self.NAVY) if not hot else Mat(0x35509C, .04))
        return m

    def meter(self, fill):
        m = Model(METER, 9, 1)
        # The grip, its wrapping crossed over ray skin; then the guard.
        for x in range(26):
            for y in range(2, 7):
                wrap = (x + y) % 6 in (0, 1) or (x - y) % 6 in (0, 1)
                m.put(x, y, 0, 3 if wrap else 2, self.GOLD if x < 2 else self.NAVY if wrap else self.WRAP)
        for y in range(9):
            for x in (26, 27, 28):
                m.put(x, y, 0, 5, self.GOLD)
        tip = m.w - 1
        for x in range(29, m.w):
            top, low = 2, 6
            if fill is not None:
                # The point.
                top = max(2, 2 + 4 - (tip - x)) if tip - x < 4 else 2
            for y in range(top, low + 1):
                if fill is None:
                    cap = x > tip - 4
                    m.put(x, y, 0, 2, self.GOLD if cap else self.SHEEN if y == 2 else self.NAVY)
                elif fill is WHITE:
                    m.put(x, y, 0, 2, WHITE)
                else:
                    wave = 5 if math.sin(x * .55) + math.sin(x * .23) > 0 else 4
                    m.put(x, y, 0, 3 if y == 2 else 2, self.STEEL if y == 2 else Mat(0x93A6C4, .03) if y == 3 else
                          (Mat(0xFFE6A8, .02, .5) if self.awake else self.WHITE_) if y >= wave else self.STEEL)
        return m, 29, m.w

    def bar(self, fill):
        m = Model(BAR, 5, 1)
        for x in range(m.w):
            m.put(x, 0, 0, 2, self.STEEL)
            for y in (1, 2, 3):
                m.put(x, y, 0, 1, self.NAVY if fill is None else fill)
            m.put(x, 4, 0, 1, self.STEEL)
        return m, 0, m.w

    def link(self):
        m = Model(9, 1, 1)
        for x in range(9):
            m.put(x, 0, 0, 1, self.WHITE_)
        return m

    def frame(self, k, i, corner):
        if corner and k < 6:
            return self.GOLD, 3
        if k == 0:
            return self.WHITE_, 1
        if k == 1:
            return self.STEEL, 2
        return (self.SHEEN, 2) if k == 2 else None

    INNER, FRAME_C = Mat(0x141D3A, .04), 1


class Vow(Miwa):
    name, awake = 'miwa_awake', True
    WHITE_ = Mat(0xFFF2CC, .02, .7)
    STEEL = Mat(0xC9D6EA, .03, 0, .3)


class Mahito:
    """Bits of other people sewn together: no two pieces the same grey, height or size, and a soul showing between them."""
    name, lift, parts = 'mahito', 0, 1
    SKIN = [Mat(0xA9B4BC, .05), Mat(0x7C8890, .06), Mat(0xC7CCCB, .04), Mat(0x8F8A96, .06), Mat(0x66757F, .06)]
    THREAD, SOUL = Mat(0x14181E, .05), Mat(0x5CC4FF, .14, .9)
    awake, variants = False, 3
    # (The places on the Soul Wheel.)
    places = {'x': 52}

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        r = np.random.default_rng(40 + v * 7)
        e = n - 1
        # (One big piece where the key goes, the others sewn on round it.)
        seeds = [(e * a, e * b) for a, b in (((.52, .52), (.02, -.02), (1.08, .2), (.1, 1.12)), ((.5, .5), (.98, -.04), (-.12, .75), (.95, 1.08)),
                                             ((.5, .5), (-.04, .0), (1.12, .86), (.02, 1.1)))[v]]
        order = r.permutation(len(self.SKIN))
        order = [k for k in order if k not in (0, 2)][:1] + [k for k in order if k in (0, 2)] + [k for k in order if k not in (0, 2)][1:]
        high = ([2, 3, 3, 2], [3, 2, 2, 4], [2, 2, 3, 3])[v]
        who = np.zeros((n, n), int)
        for y in range(n):
            for x in range(n):
                who[y, x] = min(range(4), key=lambda i: ((x - seeds[i][0]) ** 2 + (y - seeds[i][1]) ** 2) * (1 if i else .62))
        gone = {(0, 0), (e, e)} if v == 0 else {(e, 0), (e, 1), (0, e)} if v == 1 else {(0, 0), (1, 0), (e, e), (0, e)}
        for y in range(n):
            for x in range(n):
                if (x, y) in gone:
                    continue
                i = who[y, x]
                seam = x < e and who[y, x + 1] != i or y < e and who[y + 1, x] != i
                if seam:
                    m.put(x, y, 0, 1, Mat(0x9AE2FF, .1, 1) if hot else self.SOUL)
                else:
                    m.put(x, y, 0, high[i], self.SKIN[order[i]])
        # The stitches, over the seams.
        k = 0
        for y in range(n):
            for x in range(n):
                if (x, y) in gone or m.top(x, y) != 1:
                    continue
                k += 1
                # (Not across the middle, where the key is.)
                if k % 3 == 1 and math.hypot(x - e / 2, y - e / 2) > n * .3:
                    m.put(x, y, 1, 4, self.THREAD)
        return m

    def meter(self, fill):
        m = Model(METER // 2, 6)
        r = np.random.default_rng(9)
        x, last = 0, -1
        while x < m.w:
            w = int(r.integers(6, 12))
            if m.w - x - w < 5:
                w = m.w - x
            i = int(r.choice([k for k in range(len(self.SKIN)) if k != last]))
            last = i
            a, b, z = int(r.integers(0, 2)), 5 + int(r.integers(0, 2)), int(r.integers(2, 4))
            for q in range(x, x + w):
                for y in range(a, b):
                    if y in (2, 3):
                        m.put(q, y, 0, 1, self.THREAD if fill is None else fill if fill is WHITE else self.SOUL)
                    else:
                        m.put(q, y, 0, z, self.SKIN[i])
            if x:
                for y in (1, 4):
                    for q in (x - 1, x):
                        m.cut(q, y)
                        m.put(q, y, 0, 4, self.THREAD)
            x += w
        for y in range(1, 5):
            for q in (0, m.w - 1):
                m.cut(q, y)
                m.put(q, y, 0, 2, self.SKIN[1])
        return m, 1, m.w - 1

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            i = (x // 7 * 3 + x // 17) % len(self.SKIN)
            for y in (0, 3):
                m.put(x, y, 0, 3 if x % 7 == 0 else 2, self.THREAD if x % 7 == 0 else self.SKIN[i])
            for y in (1, 2):
                m.put(x, y, 0, 1, self.THREAD if fill is None else fill)
        return m, 0, m.w

    def link(self):
        m = Model(4, 4)
        for x in range(4):
            m.put(x, 0, 0, 1, self.THREAD)
            m.put(x, 3, 0, 1, self.THREAD)
        return m

    def frame(self, k, i, corner):
        if k > 1:
            return None
        if i % 6 == 5 and not corner:
            return self.THREAD, 4
        if k == 1 and i % 12 in (2, 3, 8):
            return self.SOUL, 1
        return self.SKIN[(i // 6 * 2 + (k if corner else 0)) % len(self.SKIN)], 2 + i // 6 % 2

    INNER = Mat(0x1B2026, .07)


class TrueForm(Mahito):
    name, awake = 'mahito_awake', True
    SKIN = [Mat(0x3A424C, .08), Mat(0x59636E, .07), Mat(0xDDE4E6, .04), Mat(0x2A3038, .08), Mat(0x828E98, .06)]
    SOUL = Mat(0x8CE0FF, .12, 1)


class Plain:
    """Nobody in particular: cobble and oak, as the world is made of."""
    name, lift, parts = 'plain', 0, 1
    STONE, WOOD = [Mat(0x8A8A8E, .09), Mat(0x747478, .09), Mat(0x9A9A9C, .08)], Mat(0x9C7A48, .1)
    INNER = Mat(0x1E1E24, .06)

    def button(self, n, hot=False, v=0):
        n = grid(n, 2)
        m = Model(n, n)
        for y in range(n):
            for x in range(n):
                edge = min(x, y, n - 1 - x, n - 1 - y) == 0
                m.put(x, y, 0, 3 if edge else 2, self.WOOD if hot and edge else self.STONE[(x // 3 + y // 2 * 2) % 3])
        return m

    def meter(self, fill):
        m = Model(METER // 2, 5)
        for x in range(m.w):
            for y in range(5):
                edge = y in (0, 4) or x in (0, m.w - 1)
                m.put(x, y, 0, 2 if edge else 1, self.STONE[x // 4 % 3] if edge else self.INNER if fill is None else WHITE)
        return m, 1, m.w - 1

    def bar(self, fill):
        m = Model(BAR // 2, 4)
        for x in range(m.w):
            for y in range(4):
                m.put(x, y, 0, 2 if y in (0, 3) else 1, self.STONE[x // 4 % 3] if y in (0, 3) else self.INNER if fill is None else fill)
        return m, 0, m.w

    def link(self):
        return None

    def frame(self, k, i, corner):
        return (self.WOOD if corner else self.STONE[i // 3 % 3], 3 if k == 0 else 2) if k < 2 else None


SETS = [Plain, Gojo, SixEyes, Yuji, Sukuna, Yuta, TrueLove, Rika, Hakari, Jackpot, Ryu, Decadence, Miwa, Vow, Mahito, TrueForm]
SIZES = {'s': 16, 'm': 18, 'l': 22}


def panel(f, wide, high, lit=0):
    """A frame round a dark floor, {wide} by {high} GUI pixels: its pattern comes round every 24, so the game can make it any size.
    ``lit``: 1 for a floor that stands up and is brighter (something to press), 2 for brighter still."""
    c = getattr(f, 'FRAME_C', 2)
    w, h = wide // c, high // c
    m = Model(w, h, c)
    floor = Mat(0, f.INNER.vary)
    floor.color = np.minimum(255, f.INNER.color * (1, 1.7, 2.6)[lit] + (0, 8, 22)[lit])
    for y in range(h):
        for x in range(w):
            a, b = min(x, w - 1 - x), min(y, h - 1 - y)
            k, turn = min(a, b), 24 // c
            # (Which way along: over the top and bottom from the left, down the sides from the top.)
            i = (x if b <= a else y) % turn
            got = f.frame(k, i, a == b and k < 3 if c > 1 else max(a, b) < 6)
            # (A slab only has the outermost of it.)
            if got and (high > 20 or k < (3 if c == 1 else 1)):
                m.put(x, y, 0, got[1], got[0])
            else:
                m.put(x, y, 0, 2 if lit and k > 1 else 1, floor)
    return m


def face(path, c):
    """A portrait cut out of cubes, standing off its floor."""
    im = np.asarray(Image.open(path).convert('RGBA')).astype(float)
    m = Model(im.shape[1], im.shape[0], c)
    for y in range(m.h):
        for x in range(m.w):
            if im[y, x, 3] > 127:
                mat = Mat(0, .02)
                mat.color = im[y, x, :3] * .98
                m.put(x, y, 0, 2, mat)
    return m


# ------------------------------------------------------------------------------------------------ set pieces
#
# What stands in a domain's cut-in band (VoxelBands), so nobody has to read whose it is. Low definition on purpose: a dozen
# big cubes across (four GUI pixels each), flat colours, one glance.

def build(rows, mats, c=4):
    """A model from letters: every letter is a stuff and how high it stands."""
    m = Model(max(map(len, rows)), len(rows), c)
    m.deep = 1
    for y, row in enumerate(rows):
        for x, k in enumerate(row):
            if k in mats:
                color, high, glow = (*mats[k], 0)[:3]
                m.put(x, y, 0, high, Mat(color, .02, glow))
    return m


def slot(won):
    """Hakari's slot machine: a pink box, a gold window with three reels, a lever."""
    seven = ('777', '..7', '.7.', '.7.')
    others = {'a': ('...', '.a.', 'aaa', '.a.'), 'b': ('...', 'bbb', '...', 'bbb'), 'c': ('.c.', 'ccc', 'ccc', '...')}
    reels = [seven] * 3 if won is None else [others[k] for k in ('abc', 'cab')[won]]
    lamps = 'lplplplpl' if won is None else 'gpgpgpgpg'
    return build(('..' + lamps + '....', '.ppppppppppp..r', 'ggggggggggggg.r', *('g' + 'g'.join(reel[i].replace('.', 'w') for reel in reels) + 'g.s' for i in range(4)),
                  'gggggggggggggss', 'ppppppppppppp', 'pplpppcppplpp', 'ppppppppppppp', 'ggggggggggggg'),
                 {'p': (0xFF4FA8, 2), 'g': (0xF0B93C, 2), 'l': (0xFFF6C0, 2, 1), 'w': (0xFBF6F0, 1, .2), '7': (0xF01030, 1, .4), 'a': (0xD02048, 1),
                  'b': (0x2A3040, 1), 'c': (0xE8A018, 1), 'r': (0xF02040, 3, .3), 's': (0xB8BECA, 1)})


def shrine():
    """Malevolent Shrine: two roofs with their corners turned up, red posts, and a fire inside."""
    return build(('.......b.......', '..k..kkkkk..k..', '...kkkkkkkkk...', '....r.r.r.r....', 'b.............b', 'kk..kkkkkkk..kk', '.kkkkkkkkkkkkk.', '..r.rooooor.r..'.replace('.r.', '.r.'),
                  '..rdroooord r..'.replace(' ', 'd'), '..rdryyyyrdr...'.replace('r...', 'r..'), '.sssssssssssss.', 'sssssssssssssss'),
                 {'b': (0xEADFCB, 5), 'k': (0x33242A, 4), 'r': (0xC01828, 3), 'd': (0x1C0C0E, 1), 'o': (0xD8281C, 1, .6), 'y': (0xFFA030, 1, .9), 's': (0x4A363C, 2)})


def katana(pink):
    return build(('.h.', '.h.', '.h.', '.h.', 'ggg', '.ww', '.ww', '.ww', '.ww', '.ww', '.ww', '.ww', '.ww', '.ww'),
                 {'h': (0x1A1420 if pink else 0x24356E, 3), 'g': (0xF76BFF if pink else 0xD9B45A, 4, .5 if pink else 0), 'w': (0xE6EEFA, 2, .2)})


def ring():
    return build(('...ppp...', '...ppp...', '....p....', '..wwwww..', '.ww...ww.', 'ww.....ww', 'ww.....ww', 'ww.....ww', '.ww...ww.', '..wwwww..'),
                 {'w': (0xF4F2F8, 3), 'p': (0xFF6CEC, 5, .9)})


def claws():
    """Rika's hand, coming down from over the edge."""
    return build(('bbbbbbbbb', 'bbbbbbbbb', 'bb.bb.bbb'.replace('bbb', 'b.bb')[:9], 'b..b..b.b', 'b..b..b.b', 'k..b..b.k', '...k..k..'),
                 {'b': (0xE6DEE8, 4), 'k': (0x241C30, 3)})


def moon():
    return build(('...wwwww...', '.wwwwwwwww.', '.wwgwwwwww.', 'wwggwwwwwww', 'wwwwwwwggww', 'wwwwwwwggww', 'wwwwwwwwwww', 'wwwgwwwwwww', '.wwwwwwwww.', '.wwwwwwgww.', '...wwwww...'),
                 {'w': (0xFFF6DC, 2, .7), 'g': (0xCCD6EA, 2, .3)})


def reeds():
    return build(('...t...', 't..t..t', 't..t..t', 's..s..t', 's..s..s', 's..s..s', 's..s..s', 's..s..s'), {'t': (0xF2E6C4, 3), 's': (0x3C6078, 2)})


class Props:
    """All of them, on sheets of their own."""
    name = 'props'

    @staticmethod
    def all():
        yield 'slot_win', slot(None)
        yield 'slot_0', slot(0)
        yield 'slot_1', slot(1)
        yield 'shrine', shrine()
        yield 'katana_pink', katana(True)
        yield 'katana', katana(False)
        yield 'ring', ring()
        yield 'claws', claws()
        yield 'moon', moon()
        yield 'reeds', reeds()


def cube(n, turn):
    """One loose cube, seen from above, turned so far: three sides of different light, white for the game to colour."""
    big = n * 4
    im = np.zeros((big, big, 4), np.uint8)
    from PIL import ImageDraw
    pic = Image.fromarray(im, 'RGBA')
    draw = ImageDraw.Draw(pic)
    a = math.radians(turn)
    tilt = math.radians(35)
    s = big / 2 / 1.0 * .56

    def p(x, y, z):
        X, Y = x * math.cos(a) - y * math.sin(a), x * math.sin(a) + y * math.cos(a)
        return big / 2 + X * s, big / 2 + Y * s * math.sin(tilt) - z * s * math.cos(tilt)
    faces = [((1, 0), [(1, -1), (1, 1)]), ((0, 1), [(1, 1), (-1, 1)]), ((-1, 0), [(-1, 1), (-1, -1)]), ((0, -1), [(-1, -1), (1, -1)])]
    for (nx, ny), (q, w) in faces:
        Y = nx * math.sin(a) + ny * math.cos(a)
        X = nx * math.cos(a) - ny * math.sin(a)
        if Y <= 0:
            continue
        g = int(255 * (.62 - .2 * X))
        draw.polygon([p(*q, -1), p(*w, -1), p(*w, 1), p(*q, 1)], fill=(g, g, g, 255))
    draw.polygon([p(-1, -1, 1), p(1, -1, 1), p(1, 1, 1), p(-1, 1, 1)], fill=(255, 255, 255, 255))
    return pic.resize((n, n), Image.BOX)


def pictures(cls, scale):
    """Every picture of one set at one scale: name -> (picture, its numbers)."""
    f = cls()
    if cls is Props:
        return {name: (render(m, scale, halo=.22), {}) for name, m in f.all()}
    out = {}

    def add(name, model, more=None, parts=1, **how):
        for part in range(parts):
            im = render(model, scale, part if parts > 1 else None, lift=f.lift, **how)
            out[name + ('' if parts == 1 else '.%d' % part)] = im, dict(more or {})

    for size, n in {**SIZES, **getattr(f, 'places', {})}.items():
        for v in range(getattr(f, 'variants', 1)):
            on = f.button(n, False, v)
            tail = str(v)
            kinds = {'on': on, 'off': on.dull().lower()}
            kinds['hot'] = f.button(n, True, v)
            for kind, model in kinds.items():
                # (How far up its face is: where the key is written.)
                up = int(np.median([model.top(model.w // 2 + a, model.h // 2 + b) for a in (-1, 0, 1) for b in (-1, 0, 1)])) * max(1, round(model.c * scale / 2))
                add('%s_%s_%s' % (size, kind, tail), model, {'up': up}, f.parts, halo=.5 if kind == 'hot' else .28)
    for name, make in (('meter', f.meter), ('bar', f.bar)) + ((('timer', f.timer),) if hasattr(f, 'timer') else ()):
        for kind, fill in (('empty', None), ('full', True), ('white', WHITE)):
            if name == 'bar' and kind == 'full':
                continue
            model, x0, x1 = make(fill)
            u = model.c * scale
            add('%s_%s' % (name, kind), model, {'from': PAD * scale + x0 * u, 'to': PAD * scale + x1 * u, 'step': u}, halo=.0 if fill is None else .25)
    if f.link():
        add('link', f.link(), shadow=.3)
    add('panel', panel(f, 72, 72), halo=.25)
    for i, kind in enumerate(('off', 'on', 'hot')):
        add('slab_' + kind, panel(f, 72, 20, i) if i else panel(f, 72, 20).dull(), halo=.25 if i else 0)
    if f.name == 'plain':
        # (The blocks that walls are made of, for the game to colour.)
        for v in range(3):
            m = Model(1, 1, 12)
            m.deep = 3
            m.put(0, 0, 0, 1, Mat((0xE8E8E8, 0xDCDCDC, 0xF2F2F2)[v], 0))
            add('brick_%d' % v, m, shadow=0)
    who = {'plain': 'none'}.get(f.name, f.name)
    path = os.path.join(ROOT, 'textures/gui/portrait', who + '.png')
    if os.path.exists(path):
        add('face_1', face(path, 1))
        add('face_2', face(path, 2))
    return out


def pack(pics):
    """On to one sheet: rows, tallest first."""
    wide = max(im.width for im, _ in pics.values())
    size = 128
    while size < wide:
        size *= 2
    while True:
        x = y = row = 0
        at = {}
        for name, (im, _) in sorted(pics.items(), key=lambda p: (-p[1][0].height, p[0])):
            if x + im.width > size:
                x, y, row = 0, y + row, 0
            at[name] = x, y
            x, row = x + im.width, max(row, im.height)
        if y + row <= size:
            break
        size *= 2
    sheet = Image.new('RGBA', (size, size if y + row > size // 2 else size // 2))
    where = {}
    for name, (im, more) in pics.items():
        sheet.paste(im, at[name])
        where[name] = {'x': at[name][0], 'y': at[name][1], 'w': im.width, 'h': im.height, **more}
    return sheet, where


def nearest(c, mid):
    return ((mid ** 2).sum(1) - 2 * c @ mid.T).argmin(1)


def paletted(im):
    """The same picture in 256 colours at most (the nearest of those it uses): half the size again."""
    px = np.ascontiguousarray(np.asarray(im)).view(np.uint32).reshape(-1)
    colors, which, many = np.unique(px, return_inverse=True, return_counts=True)
    colors, which = colors.view(np.uint8).reshape(-1, 4), which.reshape(-1)
    if len(colors) > 256:
        c = colors.astype(float)
        mid = c[np.argsort(-many)[:256]].copy()
        weight = np.sqrt(many)
        for _ in range(4):
            near = nearest(c, mid)
            total = np.bincount(near, weight, 256)
            for a in range(4):
                mid[:, a] = np.where(total > 0, np.bincount(near, weight * c[:, a], 256) / np.maximum(total, 1e-9), mid[:, a])
        near = nearest(c, mid)
        colors, which = np.round(mid).astype(np.uint8), near[which]
    out = Image.fromarray(which.astype(np.uint8).reshape(im.height, im.width), 'P')
    out.putpalette(colors[:, :3].tobytes())
    return out, bytes(colors[:, 3].tolist())


def bake(job):
    cls, scale = job
    sheet, where = pack(pictures(cls, scale))
    flat, clear = paletted(sheet)
    flat.save(os.path.join(ROOT, 'textures/gui/voxel/%s_%d.png' % (cls.name, scale)), transparency=clear, optimize=True)
    return cls.name, scale, {'w': sheet.width, 'h': sheet.height, 'at': where}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--only')
    a = ap.parse_args()
    os.makedirs(os.path.join(ROOT, 'textures/gui/voxel'), exist_ok=True)
    index = os.path.join(ROOT, 'voxel_ui.json')
    data = json.load(open(index)) if a.only and os.path.exists(index) else {'pad': PAD, 'sets': {}}
    jobs = [(c, s) for c in [*SETS, Props] for s in SCALES if not a.only or c.name.startswith(a.only)]
    with ProcessPoolExecutor() as ex:
        for name, scale, where in ex.map(bake, jobs):
            data['sets'].setdefault(name, {})[str(scale)] = where
    cubes = Image.new('RGBA', (32 * 6, 32))
    for i in range(6):
        cubes.paste(cube(32, i * 15), (i * 32, 0))
    cubes.save(os.path.join(ROOT, 'textures/gui/voxel/cube.png'))
    json.dump(data, open(index, 'w'), separators=(',', ':'))


if __name__ == '__main__':
    main()
