#!/usr/bin/env python3
"""The Evening Line's train (docs/SANCTUMS_PROMPT.md): a smooth bullet train of our own, as a mesh and its texture. One middle
car with everything in it, and a long-nosed end car that is drawn at both ends. In the scene's own terms: x along the line,
y 0 the floor, the platform at z < 2.5, the car's middle at z 5.5.
Run: python3 tools/gen_bullet_train.py [preview folder]
Writes assets/jjk/meshes/bullet_train.bin (client/sanctum/SceneMesh reads it) and textures/entity/sanctum/bullet_train*.png."""
import math
import os
import struct
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
MID = 5.5                     # the middle of the car
HW, SH, TOP, LOW = 2.9, 2.2, 4.15, -0.95   # half its width, where the roof's curve starts, the top, the skirt's hem
IN, IN_SH, IN_TOP = 2.72, 2.1, 3.4         # the same within
CAR, GAP, NOSE0, TIP = 10.0, 10.35, 13.0, 21.8
DOORS = (-3.5, 3.4)
DOOR = 0.95                   # half a doorway
AW = 2048
PPB = 48                      # pixels to a block along the car

PEARL, SHADE, TEAL, DEEP, GOLD = (240, 242, 244), (206, 212, 219), (18, 122, 128), (12, 84, 94), (226, 178, 74)
GLASS, LINE = (24, 30, 38), (188, 195, 203)

# ------------------------------------------------------------------ its form


def curve(pts):
    """A smooth line through points, that never overshoots them."""
    x, y = np.array([p[0] for p in pts], float), np.array([p[1] for p in pts], float)
    h, d = np.diff(x), np.diff(y) / np.diff(x)
    m = np.zeros_like(x)
    for i in range(1, len(x) - 1):
        if d[i - 1] * d[i] > 0:
            a, b = 2 * h[i] + h[i - 1], h[i] + 2 * h[i - 1]
            m[i] = (a + b) / (a / d[i - 1] + b / d[i])
    m[0], m[-1] = 0, d[-1]

    def f(v):
        v = np.clip(v, x[0], x[-1])
        i = np.clip(np.searchsorted(x, v, 'right') - 1, 0, len(h) - 1)
        t = (v - x[i]) / h[i]
        return (2 * t**3 - 3 * t**2 + 1) * y[i] + (t**3 - 2 * t**2 + t) * h[i] * m[i] + (-2 * t**3 + 3 * t**2) * y[i + 1] + (t**3 - t**2) * h[i] * m[i + 1]
    return f


ROOF = curve([(0, 4.15), (.14, 3.98), (.30, 3.42), (.45, 2.62), (.60, 1.92), (.75, 1.38), (.88, .98), (1, .66)])
SHLD = curve([(0, 2.2), (.15, 2.05), (.35, 1.45), (.55, .85), (.75, .42), (1, .05)])
WIDE = curve([(0, 2.9), (.2, 2.88), (.45, 2.68), (.65, 2.3), (.82, 1.82), (1, 1.25)])
HEM = curve([(0, -.95), (.7, -.92), (1, -.72)])


def shape(x):
    """Half width, shoulder, top, hem, how square the roof is and how much hem tucks in, at x (from the middle of the train)."""
    u = np.clip((x - NOSE0) / (TIP - NOSE0), 0, 1)
    # The very end is round.
    r = np.sqrt(np.clip(1 - (np.clip(u - .90, 0, 1) / .10) ** 2, 0, 1))
    mid = -.12
    w, s, t, b = WIDE(u) * (.0 + r ** .9), mid + (SHLD(u) - mid) * r, mid + (ROOF(u) - mid) * r, mid + (HEM(u) - mid) * r
    return u, w, s, t, b, 2.5 - .45 * np.clip(u * 1.6, 0, 1), np.minimum(.75, (s - b) * .45)


def outside(x, p):
    """The skin: p 0 is the hem, .1 to .5 the side, 1 the middle of the roof. Returns how far from the middle, and how high."""
    x, p = np.broadcast_arrays(np.asarray(x, float), np.asarray(p, float))
    u, w, s, t, b, n, tuck = shape(x)
    k = np.clip(p / .1, 0, 1)
    d = np.where(p < .1, w * (1 - .12 * (1 - k) ** 2), w)
    y = np.where(p < .1, b + tuck * k, b + tuck + (s - b - tuck) * np.clip((p - .1) / .4, 0, 1))
    a = np.clip((p - .5) / .5, 0, 1) * math.pi / 2
    up = p > .5
    c, q = np.clip(np.cos(a), 0, 1), np.clip(np.sin(a), 0, 1)
    d = np.where(up, w * c ** (2 / n), d)
    y = np.where(up, s + (t - s) * q ** (2 / n), y)
    # The driver's cab stands up out of the slope.
    y = y + np.where(up, .42 * np.exp(-((u - .40) / .13) ** 2) * np.exp(-(d / .95) ** 4) * (u > 0), 0)
    return d, y


def inside(p):
    """The lining: 0 the floor's edge, .5 where the ceiling starts to curve, 1 its middle."""
    p = np.asarray(p, float)
    a = np.clip((p - .5) / .5, 0, 1) * math.pi / 2
    n = 3.0
    d = np.where(p > .5, IN * np.clip(np.cos(a), 0, 1) ** (2 / n), IN)
    y = np.where(p > .5, IN_SH + (IN_TOP - IN_SH) * np.sin(a) ** (2 / n), IN_SH * np.clip(p / .5, 0, 1))
    return d, y


# Windows by where they are, half as wide: the platform's side, and the far one.
NEAR = [(-1.3, .85), (1.15, .85), (5.7, .52), (7.1, .52), (8.5, .52), (-5.7, .52), (-7.1, .52), (-8.5, .52)]
FAR = [(-3.45, .85), (-1.3, .85), (.85, .85), (3.3, .5), (4.65, .5), (6.0, .5), (7.35, .5), (8.7, .5), (-5.25, .5), (-6.6, .5), (-7.95, .5), (-9.15, .4)]
ENDS = [(11.35, .42), (12.55, .42)]
W0, W1, ROUND = .92, 2.02, .2

# ------------------------------------------------------------------ its paint: every pixel knows where on the train it is


def rounded(x, y, cx, hw, y0, y1, r):
    """How far outside a window's edge (blocks, negative within)."""
    qx, qy = np.abs(x - cx) - (hw - r), np.abs(y - (y0 + y1) / 2) - ((y1 - y0) / 2 - r)
    return np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r


class Paint:
    def __init__(self, w, h, ss=3):
        self.w, self.h, self.ss = w, h, ss
        v, u = np.mgrid[0:h * ss, 0:w * ss]
        self.u, self.v = (u + .5) / (w * ss), (v + .5) / (h * ss)
        self.rgb = np.zeros((h * ss, w * ss, 3), float)
        self.a = np.ones((h * ss, w * ss), float)
        self.glow = np.zeros((h * ss, w * ss, 4), float)

    def on(self, mask, color, k=1.0):
        m = (np.clip(mask, 0, 1) * k)[..., None] if mask.dtype != bool else (mask * k)[..., None]
        self.rgb = self.rgb * (1 - m) + np.array(color, float) * m

    def lit(self, mask, color):
        self.on(mask, color)
        self.glow[mask] = (*color, 255)

    def out(self):
        f = lambda z: z.reshape(self.h, self.ss, self.w, self.ss, -1).mean((1, 3))
        a = f(self.a[..., None])
        rgb = np.concatenate([np.clip(f(self.rgb), 0, 255), np.where(a > .5, 255, 0)], -1)
        g = f(self.glow)
        g[..., :3] /= np.maximum(g[..., 3:] / 255, 1e-6)
        return Image.fromarray(np.round(rgb).astype('uint8'), 'RGBA'), Image.fromarray(np.round(np.clip(g, 0, 255)).astype('uint8'), 'RGBA')


def body(q, x, y, p, d, u):
    """What every car wears."""
    q.rgb[:] = PEARL
    q.on(np.clip((p - .62) / .3, 0, 1) * (u <= 0), SHADE, .55)
    q.on(np.clip((.32 - p) / .3, 0, 1), SHADE, .45)
    # The band, that climbs over the nose, and its gold.
    lift = np.clip(u, 0, 1) ** 1.5
    lo, hi = .185 - .05 * lift, .262 + .40 * lift
    q.on((p > lo) & (p < hi), TEAL)
    q.on(np.clip((p - lo) / np.maximum(hi - lo, 1e-3), 0, 1) * ((p > lo) & (p < hi)), DEEP, .35)
    q.on((p > hi + .010) & (p < hi + .024), GOLD)
    q.on(p < .1, (70, 78, 88))
    q.on((p >= .1) & (p < .108), (120, 128, 138))
    # A shine along the shoulder.
    q.on(np.exp(-((p - .60) / .035) ** 2), (255, 255, 255), .7)


def seams(q, x, p, at):
    for s in at:
        q.on((np.abs(x - s) < .012) & (p > .1), LINE)


def windows(q, x, y, p, where, holes=True, band=True):
    side = p < .55
    if band:
        # One dark strip that all of them sit in.
        q.on(side & (y > W0 - .1) & (y < W1 + .1), (58, 66, 76))
    for cx, hw in where:
        e = rounded(x, y, cx, hw, W0, W1, ROUND)
        q.on(side & (e < .05), (28, 32, 38))
        if holes:
            q.a[side & (e < 0)] = 0
        else:
            q.on(side & (e < 0), GLASS)
            q.on(side & (e < -.05) & (np.abs((x - cx) - (y - 1.5) * .6 + .1) < .07), (92, 108, 122))


def font(size):
    for f in ('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', '/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf'):
        if os.path.exists(f):
            return ImageFont.truetype(f, size)
    return ImageFont.load_default()


REGION = {}


def paint():
    atlas, glow = Image.new('RGBA', (AW, AW)), Image.new('RGBA', (AW, AW))

    def put(name, q, x, y):
        a, g = q.out()
        atlas.paste(a, (x, y)), glow.paste(g, (x, y))
        REGION[name] = (x, y, q.w, q.h)

    W = int(CAR * 2 * PPB)
    # The middle car's skin, its platform side and its far one.
    for name, where, y0 in (('near', NEAR, 0), ('far', FAR, 390)):
        q = Paint(W, 384)
        x, p = -CAR + q.u * 2 * CAR, 1 - q.v
        d, y = outside(x, p)
        body(q, x, y, p, d, np.zeros_like(x))
        windows(q, x, y, p, where, band=False)
        seams(q, x, p, (-9.7, -4.75, 4.65, 9.7) if name == 'near' else (-9.7, -4.6, 2.6, 9.7))
        for i in range(-9, 10, 3):
            q.on((p > .9) & (np.abs(x - i) < .9), (186, 193, 201)), q.on((p > .92) & (np.abs(x - i) < .8) & (np.mod(x * 12, 1) < .4), (150, 158, 168))
        if name == 'near':
            for c in DOORS:
                q.on((np.abs(x - c) < DOOR + .07) & (y < SH + .06) & (p > .1) & (p < .53), (150, 158, 167))
                q.a[(np.abs(x - c) < DOOR) & (y > 0) & (p < .5)] = 0
            # Its name, in the band, to be read from the platform (where x runs to the left).
            t = Image.new('L', (900, 90))
            ImageDraw.Draw(t).text((450, 45), 'E V E N I N G   L I N E', font=font(56), fill=255, anchor='mm')
            t = np.asarray(t, float) / 255
            tx, ty = ((1.35 - (x + .1)) / 2.7 * 900).astype(int), ((.70 - y) / .27 * 90).astype(int)
            ok = (tx >= 0) & (tx < 900) & (ty >= 0) & (ty < 90) & (p < .5)
            m = np.zeros_like(x)
            m[ok] = t[ty[ok], tx[ok]]
            q.on(m, (246, 240, 224))
        put(name, q, 0, y0)
    # The end car: skin, windshield, eyes.
    L = TIP - GAP
    q = Paint(int(L * 72), 512)
    x, p = GAP + q.u * L, 1 - q.v
    d, y = outside(x, p)
    u = np.clip((x - NOSE0) / (TIP - NOSE0), 0, 1)
    body(q, x, y, p, d, u)
    windows(q, x, y, p, ENDS, holes=False, band=False)
    seams(q, x, p, (10.6, 13.0))
    q.on((np.abs(x - 13.9) < .4) & (p > .115) & (p < .455), LINE), q.on((np.abs(x - 13.9) < .38) & (p > .12) & (p < .45), (232, 235, 238))
    q.on((np.abs(x - 13.9) < .17) & (p > .33) & (p < .43), GLASS)
    top = p > .5
    shield = ((u - .475) / .105) ** 4 + (d / (1.12 - .5 * np.clip(u - .40, 0, 1))) ** 4
    q.on(top & (shield < 1.35), (40, 46, 54)), q.on(top & (shield < 1), (16, 21, 28))
    q.on(top & (shield < .8) & (np.abs((u - .47) * 6 - d * .8 + .25) < .1), (74, 92, 108))
    q.on(top & (shield < 1) & (np.abs(d) < .028), (40, 46, 54))
    # A seam where the nose opens, and the eyes: long, low and slanting back.
    q.on((np.abs(u - .83 + .12 * (p - .5)) < .0022) & (p > .1), LINE)
    e = ((u - .735 + (p - .70) * .55) / .055) ** 4 + ((p - .70) / .045) ** 4
    q.on(e < 1.9, (30, 36, 44))
    q.lit((e < .8) & (((u - .735 + (p - .70) * .55) / .055) > -.55), (255, 246, 214))
    q.lit((e < .8) & (((u - .735 + (p - .70) * .55) / .055) < -.68), (255, 120, 90))
    put('nose', q, 0, 780)
    # The lining: pale wood to the sill, cream over it, a long lamp each side of the ceiling.
    for name, where, y0 in (('in_near', NEAR, 1300), ('in_far', FAR, 1560)):
        q = Paint(W, 256)
        x, p = -CAR + q.u * 2 * CAR, 1 - q.v
        d, y = inside(p)
        q.rgb[:] = (238, 231, 216)
        q.on(y < .8, (168, 118, 74)), q.on((y < .8) & (np.mod(x * 2.5, 1) < .04), (138, 94, 58))
        q.on((y < .8) & (np.sin(x * 37 + np.sin(x * 5 + y * 9) * 2 + y * 3) > .8), (156, 108, 67))
        q.on(y < .12, (70, 62, 58))
        q.on((y > .8) & (y < .86), GOLD)
        q.on(np.clip((y - 2.3) / 1.1, 0, 1), (252, 249, 242), .8)
        q.on(np.exp(-((p - .5) / .02) ** 2), (205, 194, 174), .8)
        lamp = (p > .80) & (p < .87) & (np.mod(x + 10, 2.5) > .12) & (np.mod(x + 10, 2.5) < 2.38)
        q.on((p > .785) & (p < .885), (214, 206, 190))
        q.lit(lamp, (255, 244, 220))
        windows(q, x, y, p, where, band=False)
        q.on((p < .5) & (np.min([rounded(x, y, a, b, W0, W1, ROUND) for a, b in where], 0) < .06), (196, 186, 166))
        if name == 'in_near':
            for c in DOORS:
                q.on((np.abs(x - c) < DOOR + .08) & (y < SH) & (p < .52), (96, 104, 112))
                q.a[(np.abs(x - c) < DOOR) & (p < .5)] = 0
        put(name, q, 0, y0)
    # The floor: dark carpet down the aisle, pale at the doors.
    q = Paint(W, 200)
    x, z = -CAR + q.u * 2 * CAR, -IN + q.v * 2 * IN
    q.rgb[:] = (92, 88, 92)
    q.on(np.sin(x * 41) * np.sin(z * 39) > .35, (104, 100, 104))
    aisle = np.abs(z) < 1.22
    q.on(aisle, (34, 78, 86)), q.on(aisle & (np.mod(x * 1.2 + np.abs(np.mod(z * 1.2, 1) - .5), 1) < .1), (52, 104, 110)), q.on(np.abs(np.abs(z) - 1.22) < .04, GOLD)
    hall = (x > -4.7) & (x < 2.7) | (x > -4.7) & (x < 4.6) & (z < 0)
    q.on(hall, (160, 126, 92)), q.on(hall & (np.mod(z * 3, 1) < .06), (132, 100, 70)), q.on(hall & (np.mod(x + np.floor(z * 3) * .77, 2.2) < .025), (132, 100, 70))
    for c in DOORS:
        q.on((np.abs(x - c) < DOOR) & (z < -2.25), (214, 180, 70)), q.on((np.abs(x - c) < DOOR) & (z < -2.25) & (np.mod(x * 8, 1) < .3), (190, 156, 56))
    put('floor', q, 0, 1820)
    # A door's leaf: out, then in.
    for name, X, back in (('leaf', 1000, False), ('leaf_in', 1100, True)):
        q = Paint(64, 160)
        x, y = q.u * DOOR, (1 - q.v) * SH
        q.rgb[:] = (238, 231, 216) if back else PEARL
        if back:
            q.on(y < .8, (168, 118, 74)), q.on((y > .8) & (y < .86), GOLD)
        else:
            band = (y > .31) & (y < .772)
            q.on(band, TEAL), q.on((y > .83) & (y < .915), GOLD)
        e = rounded(x, y, DOOR / 2, .3, .95, 2.0, .14)
        q.on(e < .045, (28, 32, 38))
        q.a[e < 0] = 0
        q.on((x < .02) | (x > DOOR - .02), (80, 86, 94))
        put(name, q, X, 0)
    # Glass, lightly: a tint and a slant of light (its own alpha is kept).
    g = Image.new('RGBA', (128, 128), (170, 205, 215, 34))
    dr = ImageDraw.Draw(g)
    dr.polygon([(20, 128), (70, 0), (92, 0), (42, 128)], fill=(235, 248, 255, 74)), dr.polygon([(52, 128), (102, 0), (108, 0), (58, 128)], fill=(235, 248, 255, 60))
    atlas.paste(g, (1000, 180))
    REGION['glass'] = (1000, 180, 128, 128)
    # The car's ends: a door with a pane, and what is next, in lights.
    q = Paint(260, 200)
    z, y = (q.u - .5) * 2 * IN, (1 - q.v) * IN_TOP
    q.rgb[:] = (232, 224, 208)
    q.on(y < .8, (150, 104, 66)), q.on((y > .8) & (y < .86), GOLD)
    q.on((np.abs(z) < .62) & (y < 2.15), (90, 98, 106)), q.on((np.abs(z) < .56) & (y < 2.1), (196, 202, 206))
    q.on(rounded(z, y, 0, .34, .9, 1.9, .12) < 0, (30, 40, 50)), q.on((np.abs(z - .44) < .03) & (y > .8) & (y < 1.3), (120, 126, 132))
    q.on((np.abs(z) < 1.0) & (y > 2.35) & (y < 2.75), (18, 18, 20))
    t = Image.new('L', (600, 100))
    ImageDraw.Draw(t).text((300, 50), 'EVENING LINE', font=font(70), fill=255, anchor='mm')
    t = np.asarray(t, float)
    tx, ty = ((z + .95) / 1.9 * 600).astype(int), ((2.72 - y) / .34 * 100).astype(int)
    ok = (tx >= 0) & (tx < 600) & (ty >= 0) & (ty < 100)
    m = np.zeros(z.shape, bool)
    m[ok] = t[ty[ok], tx[ok]] > 120
    q.lit(m, (255, 176, 66))
    put('end', q, 1200, 0)
    # The bellows between two cars, and plain colors.
    q = Paint(32, 128)
    q.rgb[:] = (44, 46, 52)
    q.on(np.mod(q.u * 4, 1) < .4, (26, 27, 31))
    put('fold', q, 1480, 0)
    # The seats' cloth: plum, with a small gold leaf.
    q = Paint(96, 96)
    q.rgb[:] = (118, 38, 62)
    gx, gy = np.mod(q.u * 5 + .5 * (np.floor(q.v * 5) % 2), 1) - .5, np.mod(q.v * 5, 1) - .5
    q.on((gx / .16) ** 2 + (gy / .3) ** 2 < 1, (150, 62, 78)), q.on(np.hypot(gx, gy) < .07, (222, 172, 92))
    put('cloth', q, 1540, 0)
    for i, (n, c) in enumerate({'linen': (240, 236, 226), 'shell': (72, 74, 82), 'arm': (52, 46, 46), 'steel': (188, 194, 200), 'jamb': (120, 128, 136), 'sill': (214, 205, 186), 'under': (30, 32, 37),
                                'belt': (62, 50, 44), 'ring': (238, 232, 218)}.items()):
        q = Paint(16, 16)
        q.rgb[:] = c
        put(n, q, 1660 + 20 * i, 0)
    return atlas, glow


# ------------------------------------------------------------------ the mesh
PARTS = {}
OUT, INNER, LIT = 0, 1, 2       # how a face is lit: by the sky outside, by the lamps within, by itself


def uv(name, a, b):
    x, y, w, h = REGION[name]
    # (Half a pixel in, so nothing bleeds.)
    return (x + .5 + a * (w - 1)) / AW, (y + .5 + b * (h - 1)) / AW


def quad(part, pts, ns, uvs, how):
    # Every face goes round the way its normal says (the game lights the two sides of one differently).
    p = [np.array(v, float) for v in pts]
    if np.dot(np.cross(p[2] - p[0], p[3] - p[1]), np.sum(ns, 0)) < 0:
        pts, ns, uvs = pts[::-1], ns[::-1], uvs[::-1]
    PARTS.setdefault(part, []).append((how, pts, ns, uvs))


def flat(part, pts, tex, how, box=(0, 0, 1, 1)):
    a, b, c = (np.array(pts[i], float) for i in (0, 1, 3))
    n = np.cross(b - a, c - a)
    n /= max(np.linalg.norm(n), 1e-9)
    u0, v0, u1, v1 = box
    quad(part, pts, [n] * 4, [uv(tex, u0, v1), uv(tex, u1, v1), uv(tex, u1, v0), uv(tex, u0, v0)], how)


def box(part, lo, hi, tex, how, turn=0.0, about=(0, 0), faces=None):
    """A block from lo to hi, turned about z by {turn} degrees at (x, y) {about}. (lo's sides face out.)"""
    c, s = math.cos(math.radians(turn)), math.sin(math.radians(turn))

    def r(p):
        x, y = p[0] - about[0], p[1] - about[1]
        return (about[0] + x * c - y * s, about[1] + x * s + y * c, p[2])
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    fs = {'-z': [(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)], '+z': [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)],
          '-x': [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], '+x': [(x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)],
          '+y': [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)], '-y': [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)]}
    for f, pts in fs.items():
        t = tex.get(f, tex['']) if isinstance(tex, dict) else tex
        flat(part, [r(p) for p in pts], t, how)


def rounded_box(part, lo, hi, tex, how, r=.05, **k):
    """Two boxes in a cross: enough to take the corners off."""
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    box(part, (x0 + r, y0, z0), (x1 - r, y1, z1), tex, how, **k)
    box(part, (x0, y0 + r, z0 + r), (x1, y1 - r, z1 - r), tex, how, **k)


def skin(part, tex, f, xs, ps, side, x0, x1, how, inward=False, lamps=None):
    """A surface d, y = f(x, p) over the grid, on one side of the car (-1: the platform's)."""
    X, P = np.meshgrid(xs, ps, indexing='ij')
    d, y = f(X, P)
    e = 2e-3
    dx, yx = [(a - b) / (2 * e) for a, b in zip(f(X + e, P), f(X - e, P))]
    P1, P0 = np.minimum(P + e, 1), np.maximum(P - e, 0)
    dp, yp = [a - b for a, b in zip(f(X, P1), f(X, P0))]
    n = np.stack([(yx * dp - dx * yp), -dp, yp * side], -1)
    ln = np.linalg.norm(n, axis=-1, keepdims=True)
    n = np.where(ln > 1e-9, n / np.maximum(ln, 1e-9), np.array([1.0, 0, 0]))
    # The middle of the roof looks straight up (its curve has no edge there).
    if inward:
        n = -n
    pos = np.stack([X, y, MID + side * d], -1)
    for i in range(len(xs) - 1):
        for j in range(len(ps) - 1):
            ids = [(i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)]
            pts = [pos[a] for a in ids]
            t = [uv(tex, (xs[a[0]] - x0) / (x1 - x0), 1 - ps[a[1]]) for a in ids]
            if len({tuple(np.round(v, 4)) for v in pts}) < 3:
                continue
            quad(part, pts, [n[a] for a in ids], t, how)
            if lamps and lamps(xs[i], xs[i + 1], ps[j], ps[j + 1]):
                quad(part, [pos[a] + n[a] * .006 for a in ids], [n[a] for a in ids], t, LIT)


def seat(x, z, way):
    """One seat, whoever sits in it looks toward {way} along x."""
    w = .325
    T, S = {'': 'cloth'}, {'': 'shell'}

    def b(lo, hi, tex, turn=0, about=(0, 0), r=.05):
        a = [(x + way * lo[0], lo[1], z + lo[2]), (x + way * hi[0], hi[1], z + hi[2])]
        l, h = tuple(np.minimum(*a)), tuple(np.maximum(*a))
        rounded_box('car', l, h, tex, INNER, r=r, turn=turn * way, about=(x + way * about[0], about[1]))
    b((-.30, .34, -w), (.34, .49, w), T)                                   # what one sits on
    b((-.27, .24, -w + .03), (.30, .35, w - .03), S, r=.02)
    lean = dict(turn=11, about=(-.24, .42))
    b((-.40, .40, -w), (-.24, 1.20, w), T, **lean), b((-.45, .38, -w + .02), (-.38, 1.16, w - .02), S, r=.02, **lean)
    b((-.47, 1.0, -w - .012), (-.205, 1.27, w + .012), {'': 'linen'}, r=.03, **lean)
    b((-.12, .05, -.06), (.10, .25, .06), S, r=.01), b((-.26, .0, -.24), (.26, .06, .24), S, r=.01)


def pair(x, side, way):
    a, c = (7.78, 7.08) if side > 0 else (3.22, 3.92)
    seat(x, a, way), seat(x, c, way)
    for z in (a - .36, a + .36 if side < 0 else a + .36, c - .36 if side > 0 else c + .36):
        box('car', (x - .24, .60, z - .03), (x + .30, .66, z + .03), 'arm', INNER)
        box('car', (x - .05, .3, z - .02), (x + .05, .60, z + .02), 'shell', INNER)


def rod(part, a, b, r, tex, how, n=8):
    a, b = np.array(a, float), np.array(b, float)
    k = (b - a) / np.linalg.norm(b - a)
    s = np.cross(k, (0, 0, 1) if abs(k[2]) < .9 else (1, 0, 0))
    s /= np.linalg.norm(s)
    t = np.cross(k, s)
    ring = [math.cos(2 * math.pi * i / n) * s + math.sin(2 * math.pi * i / n) * t for i in range(n + 1)]
    m = uv(tex, .5, .5)
    for i in range(n):
        quad(part, [a + ring[i] * r, a + ring[i + 1] * r, b + ring[i + 1] * r, b + ring[i] * r], [ring[i], ring[i + 1], ring[i + 1], ring[i]], [m] * 4, how)


def hole(part, cx, hw, y0, y1, side, sill):
    """The thickness of the wall round an opening, and nothing else."""
    a, b = MID + side * (HW - .012), MID + side * (IN + .008)
    x0, x1 = cx - hw, cx + hw
    for pts in ([(x0, y0, a), (x0, y0, b), (x0, y1, b), (x0, y1, a)], [(x1, y0, b), (x1, y0, a), (x1, y1, a), (x1, y1, b)],
                [(x0, y1, a), (x1, y1, a), (x1, y1, b), (x0, y1, b)], [(x0, y0, b), (x1, y0, b), (x1, y0, a), (x0, y0, a)]):
        flat(part, pts, sill, INNER)


def mesh():
    side_p = [0, .035, .07, .1, .5]
    roof_p = [.5 + .5 * k for k in np.linspace(0, 1, 17)[1:]]
    ps, xs = np.array(side_p + roof_p), np.linspace(-CAR, CAR, 9)
    skin('car', 'near', outside, xs, ps, -1, -CAR, CAR, OUT), skin('car', 'far', outside, xs, ps, 1, -CAR, CAR, OUT)
    qs = np.array([0, .5] + [.5 + .5 * k for k in np.linspace(0, 1, 13)[1:]])
    lamp = lambda a, b, c, d: d > .795 and c < .875
    skin('car', 'in_near', lambda x, p: inside(p * np.ones_like(x)), xs, qs, -1, -CAR, CAR, INNER, True, lamp)
    skin('car', 'in_far', lambda x, p: inside(p * np.ones_like(x)), xs, qs, 1, -CAR, CAR, INNER, True, lamp)
    for i in range(len(xs) - 1):
        a, b = xs[i], xs[i + 1]
        k0, k1 = (a + CAR) / (2 * CAR), (b + CAR) / (2 * CAR)
        flat('car', [(a, 0, MID + IN), (b, 0, MID + IN), (b, 0, MID - IN), (a, 0, MID - IN)], 'floor', INNER, (k0, 0, k1, 1))
        flat('car', [(a, LOW, MID - 2.5), (b, LOW, MID - 2.5), (b, LOW, MID + 2.5), (a, LOW, MID + 2.5)], 'under', OUT)
    # Its two ends within, and the ledge under each door.
    for e in (-1, 1):
        x = e * (CAR - .02)
        pts = [(x, 0, MID + e * IN), (x, 0, MID - e * IN), (x, IN_TOP, MID - e * IN), (x, IN_TOP, MID + e * IN)]
        quad('car', pts, [(-e, 0, 0)] * 4, [uv('end', 1, 1), uv('end', 0, 1), uv('end', 0, 0), uv('end', 1, 0)], INNER)
        quad('car', [np.array(p) - (e * .006, 0, 0) for p in pts], [(-e, 0, 0)] * 4, [uv('end', 1, 1), uv('end', 0, 1), uv('end', 0, 0), uv('end', 1, 0)], LIT)
    for cx, hw in NEAR:
        hole('car', cx, hw, W0, W1, -1, 'sill')
        z = MID - (HW + IN) / 2
        flat('glass', [(cx + hw, W0, z), (cx - hw, W0, z), (cx - hw, W1, z), (cx + hw, W1, z)], 'glass', INNER)
    for cx, hw in FAR:
        hole('car', cx, hw, W0, W1, 1, 'sill')
        z = MID + (HW + IN) / 2
        flat('glass', [(cx - hw, W0, z), (cx + hw, W0, z), (cx + hw, W1, z), (cx - hw, W1, z)], 'glass', INNER)
    for c in DOORS:
        hole('car', c, DOOR, 0, SH, -1, 'jamb')
        box('car', (c - DOOR, -.06, MID - HW - .07), (c + DOOR, .0, MID - HW + .06), 'steel', OUT)
    # Seats: everybody's look toward the middle.
    for x in (3.6, 4.95, 6.3, 7.65, 9.0):
        pair(x, 1, -1)
    for x in (-5.0, -6.35, -7.7, -9.05):
        pair(x, 1, 1)
    for x in (5.95, 7.3, 8.65):
        pair(x, -1, -1), pair(-x, -1, 1)
    # Racks over them, a rail at the open windows, poles.
    for a, b, s in ((3.0, 9.8, 1), (-9.8, -4.5, 1), (5.0, 9.8, -1), (-9.8, -5.0, -1)):
        z0, z1 = sorted((MID + s * 2.70, MID + s * 2.12))
        box('car', (a, 2.30, z0), (b, 2.33, z1), 'steel', INNER)
        rod('car', (a, 2.40, MID + s * 2.12), (b, 2.40, MID + s * 2.12), .022, 'steel', INNER)
    rod('car', (-4.3, .84, 8.08), (2.7, .84, 8.08), .028, 'steel', INNER)
    for x, z in ((-4.45, 6.62), (4.75, 4.3), (-4.85, 4.3)):
        rod('car', (x, 0, z), (x, 3.32, z), .032, 'steel', INNER, 10)
    for z in (4.75, 6.05):
        rod('car', (-9.7, 3.02, z), (9.7, 3.02, z), .026, 'steel', INNER)
        for x in range(-9, 10, 3):
            rod('car', (x, 3.02, z), (x, 3.4, z), .018, 'steel', INNER, 6)
    # The end car.
    nx = np.concatenate([np.linspace(GAP, NOSE0, 4)[:-1], NOSE0 + (TIP - NOSE0) * np.concatenate([np.linspace(0, .88, 30), .9 + .1 * np.sin(np.linspace(0, math.pi / 2, 10))])])
    np_ = np.array(list(np.linspace(0, .1, 4)) + list(np.linspace(.1, .5, 7)[1:]) + [.5 + .5 * k for k in np.linspace(0, 1, 27)[1:]])

    def eyes(a, b, c, d):
        u0, u1 = [(v - NOSE0) / (TIP - NOSE0) for v in (a, b)]
        return u1 > .64 and u0 < .83 and d > .64 and c < .76
    for s in (-1, 1):
        skin('nose', 'nose', outside, nx, np_, s, GAP, TIP, OUT, False, eyes)
    for i in range(len(nx) - 1):
        (d0, y0), (d1, y1) = outside(nx[i], 0), outside(nx[i + 1], 0)
        flat('nose', [(nx[i], y0, MID - d0), (nx[i + 1], y1, MID - d1), (nx[i + 1], y1, MID + d1), (nx[i], y0, MID + d0)], 'under', OUT)
    # The fold between two cars (a little smaller than they are), and the end car's own back.
    for s in (-1, 1):
        fx, fp = np.array([CAR - .05, GAP + .05]), np.array(side_p + roof_p)
        skin('nose', 'fold', lambda x, p: (lambda d, y: (d * .93, .2 + (y - .2) * .94))(*outside(0 * x, p)), fx, fp, s, fx[0], fx[1], OUT)
    # One leaf of a door, from its own edge (0) to where the two meet (DOOR). It hangs just out of the wall.
    z0, z1 = MID - HW - .035, MID - HW + .03
    flat('leaf', [(DOOR, 0, z0), (0, 0, z0), (0, SH, z0), (DOOR, SH, z0)], 'leaf', OUT, (1, 0, 0, 1))
    flat('leaf', [(0, 0, z1), (DOOR, 0, z1), (DOOR, SH, z1), (0, SH, z1)], 'leaf_in', INNER)
    for x in (0, DOOR):
        flat('leaf', [(x, 0, z0), (x, 0, z1), (x, SH, z1), (x, SH, z0)], 'jamb', OUT)
    flat('leaf', [(0, SH, z0), (DOOR, SH, z0), (DOOR, SH, z1), (0, SH, z1)], 'jamb', OUT)
    zm = (z0 + z1) / 2
    flat('leaf_glass', [(DOOR / 2 + .3, .95, zm), (DOOR / 2 - .3, .95, zm), (DOOR / 2 - .3, 2.0, zm), (DOOR / 2 + .3, 2.0, zm)], 'glass', OUT)
    # What one holds on to: a belt from the ceiling and a ring in it (0, 0 is the middle of the ring).
    box('strap', (-.012, .09, -.035), (.012, 1.35, .035), 'belt', INNER)
    n = 14
    for i in range(n):
        a, b = 2 * math.pi * i / n, 2 * math.pi * (i + 1) / n
        rod('strap', (0, .095 * math.cos(a), .095 * math.sin(a)), (0, .095 * math.cos(b), .095 * math.sin(b)), .017, 'ring', INNER, 6)


def write():
    f = os.path.join(ASSETS, 'meshes/bullet_train.bin')
    os.makedirs(os.path.dirname(f), exist_ok=True)
    total = 0
    with open(f, 'wb') as o:
        o.write(struct.pack('>i', len(PARTS)))
        for name, qs in PARTS.items():
            b = name.encode()
            o.write(struct.pack('>H', len(b)) + b + struct.pack('>i', len(qs)))
            total += len(qs)
            for how, pts, ns, uvs in qs:
                o.write(struct.pack('>b', how))
                for p, n, t in zip(pts, ns, uvs):
                    o.write(struct.pack('>3h3b2H', *(round(float(v) * 1024) for v in p), *(round(float(v) * 127) for v in n), *(round(v * 65535) for v in t)))
    print({k: len(v) for k, v in PARTS.items()}, total, os.path.getsize(f))


# ------------------------------------------------------------------ a look at it without the game
def look(tex, glow, eye, at, name, fov=50, size=(960, 540), doors=0.0, only=None):
    eye, at = np.array(eye, float), np.array(at, float)
    fw = (at - eye) / np.linalg.norm(at - eye)
    rt = np.cross(fw, (0, 1, 0))
    rt /= np.linalg.norm(rt)
    up = np.cross(rt, fw)
    W, H = size
    k = H / 2 / math.tan(math.radians(fov / 2))
    zb, im = np.zeros((H, W)), np.zeros((H, W, 3)) + (150, 176, 204)
    T, G = np.asarray(tex, float), np.asarray(glow, float)
    todo = []
    for part, qs in PARTS.items():
        moves = {'car': [(0, 1, 0)], 'glass': [], 'nose': [(0, 1, 0), (0, -1, 0)], 'strap': [(-2, 1, 1.95)], 'leaf_glass': [],
                 'leaf': [m for c in DOORS for m in ((c - DOOR - doors * .93, 1, 0), (c + DOOR + doors * .93, -1, 0))]}[part]
        for ox, sx, oy in moves:
            for how, pts, ns, uvs in qs:
                p = np.array(pts) * (sx, 1, 1) + (ox, oy, 5.2 if part == 'strap' else 0)
                todo.append((how, p, np.array(ns) * (sx, 1, 1), uvs))
    sun = np.array((.25, .8, -.55)) / np.linalg.norm((.25, .8, -.55))
    for how, p, ns, uvs in todo:
        v = p - eye
        c = np.stack([v @ rt, v @ up, v @ fw], -1)
        for tri in ((0, 1, 2), (0, 2, 3)):
            q = c[list(tri)]
            uvt, nt = np.array([uvs[i] for i in tri]), np.array([ns[i] for i in tri])
            # Cut off what is behind the eye.
            poly = [(q[i], uvt[i], nt[i]) for i in range(3)]
            cut = []
            for i in range(3):
                a, b = poly[i], poly[(i + 1) % 3]
                ia, ib = a[0][2] > .08, b[0][2] > .08
                if ia:
                    cut.append(a)
                if ia != ib:
                    s = (.08 - a[0][2]) / (b[0][2] - a[0][2])
                    cut.append(tuple(a[j] + (b[j] - a[j]) * s for j in range(3)))
            for i in range(1, len(cut) - 1):
                t3 = (cut[0], cut[i], cut[i + 1])
                P = np.array([(W / 2 + a[0][0] / a[0][2] * k, H / 2 - a[0][1] / a[0][2] * k) for a in t3])
                iz = np.array([1 / a[0][2] for a in t3])
                x0, y0 = np.maximum(np.floor(P.min(0)).astype(int), 0)
                x1, y1 = np.minimum(np.ceil(P.max(0)).astype(int) + 1, (W, H))
                if x0 >= x1 or y0 >= y1:
                    continue
                ar = (P[1, 0] - P[0, 0]) * (P[2, 1] - P[0, 1]) - (P[2, 0] - P[0, 0]) * (P[1, 1] - P[0, 1])
                if abs(ar) < 1e-6:
                    continue
                yy, xx = np.mgrid[y0:y1, x0:x1] + .5
                w1 = ((xx - P[0, 0]) * (P[2, 1] - P[0, 1]) - (P[2, 0] - P[0, 0]) * (yy - P[0, 1])) / ar
                w2 = ((P[1, 0] - P[0, 0]) * (yy - P[0, 1]) - (xx - P[0, 0]) * (P[1, 1] - P[0, 1])) / ar
                w0 = 1 - w1 - w2
                z = w0 * iz[0] + w1 * iz[1] + w2 * iz[2]
                m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6) & (z > zb[y0:y1, x0:x1])
                if not m.any():
                    continue
                w = np.stack([w0[m] * iz[0], w1[m] * iz[1], w2[m] * iz[2]], -1) / z[m][:, None]
                t = w @ np.array([a[1] for a in t3])
                n = w @ np.array([a[2] for a in t3])
                S = G if how == LIT else T
                col = S[np.clip((t[:, 1] * AW).astype(int), 0, AW - 1), np.clip((t[:, 0] * AW).astype(int), 0, AW - 1)]
                ok = col[:, 3] > 25
                n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-6)
                sh = np.ones(len(n)) if how == LIT else np.clip(.52 + .55 * np.maximum(n @ sun, 0), 0, 1) if how == OUT else np.clip(.72 + .2 * n[:, 1] + .1 * n[:, 2], 0, 1)
                ys, xs = np.nonzero(m)
                ys, xs = ys[ok] + y0, xs[ok] + x0
                im[ys, xs] = (col[:, :3] * sh[:, None])[ok]
                zb[ys, xs] = z[m][ok]
    Image.fromarray(np.clip(im, 0, 255).astype('uint8')).save(name)


if __name__ == '__main__':
    tex, glow = paint()
    mesh()
    d = os.path.join(ASSETS, 'textures/entity/sanctum')
    tex.save(os.path.join(d, 'bullet_train.png'), optimize=True)
    glow.save(os.path.join(d, 'bullet_train_glow.png'), optimize=True)
    write()
    if len(sys.argv) > 1:
        from concurrent.futures import ProcessPoolExecutor
        V = {'a': ((27, 2.2, -5), (15, .9, 5.2), 50, 0), 'b': ((1.5, 1.9, -7.5), (4.5, 1.4, 4), 60, 1), 'c': ((33, 1.6, 5.5), (15, 1.2, 5.5), 28, 0), 'd': ((14, 3.4, -15), (9, 1.5, 5), 65, 0),
             'e': ((-3.9, 1.85, 4.75), (3.2, 1.05, 6.9), 60, 0), 'f': ((-9, 1.8, 5.5), (5, 1.4, 5.5), 65, 1)}
        with ProcessPoolExecutor(4) as ex:
            list(ex.map(look, [tex] * 6, [glow] * 6, [v[0] for v in V.values()], [v[1] for v in V.values()], [os.path.join(sys.argv[1], k + '.png') for k in V], [v[2] for v in V.values()], [(960, 540)] * 6, [v[3] for v in V.values()]))
        s = Image.new('RGB', (1920, 1620))
        for i, k in enumerate(V):
            s.paste(Image.open(os.path.join(sys.argv[1], k + '.png')), (i % 2 * 960, i // 2 * 540))
        s.save(os.path.join(sys.argv[1], 'all.png'))
