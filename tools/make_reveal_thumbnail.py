#!/usr/bin/env python3
"""A new-fighter reveal thumbnail (the "___ JOINS THE BATTLE!" format): a fighter's silhouette, blacked out, standing in a
burst of light, a darkened frame of the video behind, and the banner across the bottom. The silhouette is drawn from a
pose of the mod's own animation clips (the player model's boxes through the rig, tools/sword_ik.py), so it is clean and
whole whatever the footage shows.

    python3 tools/make_reveal_thumbnail.py OUT.png --clip hakari/rhythm_dance --at 0 --name HAKARI \
        [--bg FRAME.png] [--yaw 24] [--colors 72,255,140:255,214,90]
"""
import argparse
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sword_ik as ik  # noqa: E402

ANIMS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations')
FONTS = '/usr/share/fonts/truetype/'
HEAVY = FONTS + 'dejavu/DejaVuSans-Bold.ttf'
HEAVY_ITALIC = '/usr/share/fonts/opentype/inter/InterDisplay-BlackItalic.otf'
W, H = 1280, 720

# The player model's boxes, each in its bone's frame (px): (bone, min corner, max corner). The limbs are split
# 6 / 4 / 2 px as the rig splits them (upper, lower, end); the body is chest over hips.
BOXES = [
    ('head', (-4, -8, -4), (4, 0, 4)),
    ('chest', (-4, -8, -2), (4, 0, 2)),
    ('hips', (-4, -4, -2), (4, 0, 2)),
    ('rightArm', (-3, -2, -2), (1, 4, 2)), ('rightForearm', (-2, 0, -2), (2, 4, 2)), ('rightHand', (-2, 0, -2), (2, 2, 2)),
    ('leftArm', (-1, -2, -2), (3, 4, 2)), ('leftForearm', (-2, 0, -2), (2, 4, 2)), ('leftHand', (-2, 0, -2), (2, 2, 2)),
    ('rightThigh', (-2, 0, -2), (2, 6, 2)), ('rightShin', (-2, 0, -2), (2, 4, 2)), ('rightFoot', (-2, 0, -2), (2, 2, 2)),
    ('leftThigh', (-2, 0, -2), (2, 6, 2)), ('leftShin', (-2, 0, -2), (2, 4, 2)), ('leftFoot', (-2, 0, -2), (2, 2, 2)),
]


def pose_at(clip, t):
    """The clip's bones at time t (ms), linear between keys."""
    keys = clip['keys']
    a = max((k for k in keys if k['t'] <= t), key=lambda k: k['t'], default=keys[0])
    b = min((k for k in keys if k['t'] >= t), key=lambda k: k['t'], default=keys[-1])
    u = 0 if b['t'] == a['t'] else (t - a['t']) / (b['t'] - a['t'])
    out = {}
    for name in set(a['bones']) | set(b['bones']):
        va, vb = a['bones'].get(name, {}), b['bones'].get(name, {})
        d = {}
        for ch in ('rot', 'pos'):
            x, y = va.get(ch), vb.get(ch)
            if x is None and y is None:
                continue
            x, y = x or y, y or x
            d[ch] = [p + (q - p) * u for p, q in zip(x, y)]
        out[name] = d
    return out


def silhouette(pose, yaw, size):
    """The posed figure as a black-on-transparent RGBA image (size: its height in pixels), and the figure's foot line."""
    world = ik.fk(pose)
    ry = math.radians(yaw)
    rot = np.array([[math.cos(ry), 0, math.sin(ry)], [0, 1, 0], [-math.sin(ry), 0, math.cos(ry)]])
    polys = []
    for bone, lo, hi in BOXES:
        m = world[bone]
        corners = [np.array([x, y, z]) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]
        pts = [rot @ (m[:3, :3] @ c + m[:3, 3]) for c in corners]
        # Facing the camera: her right (model -x) on the viewer's left; y down.
        polys.append([(p[0], p[1]) for p in pts])
    xs = [x for poly in polys for x, _ in poly]
    ys = [y for poly in polys for _, y in poly]
    x0, x1, y0, y1 = min(xs), max(xs), min(ys), max(ys)
    scale = size / (y1 - y0)
    pad = 8
    img = Image.new('L', (int((x1 - x0) * scale) + 2 * pad, int((y1 - y0) * scale) + 2 * pad), 0)
    d = ImageDraw.Draw(img)
    for poly in polys:
        pts = [((x - x0) * scale + pad, (y - y0) * scale + pad) for x, y in poly]
        # The convex hull of the box's corners is its outline from any angle.
        d.polygon(hull(pts), fill=255)
    # One solid shape: close the hairline seams between a limb's segments.
    return img.filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.MinFilter(3))


def hull(pts):
    pts = sorted(set(pts))
    if len(pts) <= 2:
        return pts

    def cross(o, a, b):
        return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0])
    lower, upper = [], []
    for p in pts:
        while len(lower) >= 2 and cross(lower[-2], lower[-1], p) <= 0:
            lower.pop()
        lower.append(p)
    for p in reversed(pts):
        while len(upper) >= 2 and cross(upper[-2], upper[-1], p) <= 0:
            upper.pop()
        upper.append(p)
    return lower[:-1] + upper[:-1]


def rays(cx, cy, c1, c2, n=28, seed=7):
    """A burst of light streaks out of a point, alternating two colours, soft at the edges."""
    rng = np.random.default_rng(seed)
    layer = Image.new('RGB', (W, H), (0, 0, 0))
    d = ImageDraw.Draw(layer)
    reach = math.hypot(W, H)
    for i in range(n):
        a = 2 * math.pi * i / n + rng.uniform(-0.06, 0.06)
        wdt = rng.uniform(0.035, 0.09)
        col = c1 if i % 2 == 0 else c2
        k = rng.uniform(0.45, 1.0)
        col = tuple(int(v * k) for v in col)
        d.polygon([(cx, cy), (cx + reach * math.cos(a - wdt), cy + reach * math.sin(a - wdt)),
                   (cx + reach * math.cos(a + wdt), cy + reach * math.sin(a + wdt))], fill=col)
    return layer.filter(ImageFilter.GaussianBlur(6))


def glow(cx, cy, radius, color):
    """A bright radial glow: white at the heart through ``color`` to nothing."""
    yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
    r = np.sqrt((xx - cx) ** 2 + ((yy - cy) * 1.15) ** 2) / radius
    core = np.clip(1 - r, 0, 1) ** 1.6
    halo = np.clip(1 - r / 2.2, 0, 1) ** 2.2
    img = np.zeros((H, W, 3), np.float32)
    for c in range(3):
        img[..., c] = 255 * core + color[c] * halo * 0.9
    return np.clip(img, 0, 255)


def outlined(draw, xy, text, font, fill, stroke, width, anchor='ms'):
    draw.text(xy, text, font=font, fill=fill, stroke_width=width, stroke_fill=stroke, anchor=anchor)


def banner(base, name, accent):
    """NAME / JOINS THE BATTLE! across the bottom: heavy slanted white letters, a dark outline, a coloured edge."""
    d = ImageDraw.Draw(base)
    big = ImageFont.truetype(HEAVY_ITALIC, 150)
    small = ImageFont.truetype(HEAVY_ITALIC, 66)
    # A dark band to set the words on, slanted like the reveal's.
    band = Image.new('L', (W, H), 0)
    ImageDraw.Draw(band).polygon([(0, H * 0.70), (W, H * 0.62), (W, H), (0, H)], fill=210)
    base.paste(Image.new('RGB', (W, H), (8, 8, 12)), (0, 0), band.filter(ImageFilter.GaussianBlur(14)))
    d = ImageDraw.Draw(base)
    outlined(d, (W * 0.5 + 6, H * 0.865 + 6), name, big, accent, accent, 10)
    outlined(d, (W * 0.5, H * 0.865), name, big, (255, 255, 255), (12, 12, 16), 10)
    outlined(d, (W * 0.5, H * 0.965), 'JOINS THE BATTLE!', small, (255, 255, 255), (12, 12, 16), 7)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('out')
    ap.add_argument('--clip', default='hakari/rhythm_dance')
    ap.add_argument('--at', type=float, default=0)
    ap.add_argument('--name', default='HAKARI')
    ap.add_argument('--bg')
    ap.add_argument('--yaw', type=float, default=-20)
    ap.add_argument('--colors', default='72,255,140:255,214,90')
    a = ap.parse_args()
    c1, c2 = (tuple(int(v) for v in s.split(',')) for s in a.colors.split(':'))
    clip = json.load(open(os.path.join(ANIMS, a.clip + '.json')))
    fig = silhouette(pose_at(clip, a.at), a.yaw, int(H * 0.58))
    cx, cy = W * 0.5, H * 0.36
    # Behind: the video's frame, darkened and tinted; the burst of streaks; the glow the fighter stands in.
    if a.bg:
        bg = Image.open(a.bg).convert('RGB').resize((W, H)).filter(ImageFilter.GaussianBlur(5))
        bg = np.asarray(bg, np.float32) * 0.28
    else:
        bg = np.zeros((H, W, 3), np.float32)
    light = np.asarray(rays(cx, cy, c1, c2), np.float32) * 0.85
    img = np.clip(bg + light, 0, 255)
    g = glow(cx, cy, H * 0.42, c1)
    img = 255 - (255 - img) * (255 - g) / 255          # screen
    base = Image.fromarray(img.astype(np.uint8))
    # The fighter, blacked out, with a thin bright rim so the shape reads.
    fx, fy = int(cx - fig.width / 2), int(H * 0.045)
    rim = fig.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.GaussianBlur(3))
    base.paste(Image.new('RGB', fig.size, (255, 255, 240)), (fx, fy), rim)
    base.paste(Image.new('RGB', fig.size, (0, 0, 0)), (fx, fy), fig)
    banner(base, a.name, c1)
    base.save(a.out)
    print('wrote', a.out)


if __name__ == '__main__':
    main()
