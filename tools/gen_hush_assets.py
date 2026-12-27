#!/usr/bin/env python3
"""The Hush's things (docs/THE_HUSH.md): the talisman, the standing gate's pieces, the curtain's cloth, the black water.
All drawn here, our own. Run: python3 tools/gen_hush_assets.py"""
import json
import math
import os
import random

from PIL import Image

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')


def save(data, *path):
    p = os.path.join(A, *path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def png(im, *path):
    im.save(os.path.join(A, 'textures', *path))


def clamp(v):
    return max(0, min(255, int(round(v))))


# ---------------------------------------------------------------- textures

def wood():
    """Black lacquer over old timber, worn through along the grain."""
    r = random.Random(7)
    im = Image.new('RGBA', (16, 16))
    lane = [r.uniform(-5, 7) for _ in range(16)]
    for x in range(16):
        for y in range(16):
            v = 38 + lane[x] + r.uniform(-3, 3)
            im.putpixel((x, y), (clamp(v), clamp(v * 0.98), clamp(v * 1.12), 255))
    for _ in range(7):
        x, y, n = r.randrange(16), r.randrange(16), r.randrange(3, 8)
        for i in range(n):
            im.putpixel((x, (y + i) % 16), (78, 72, 70, 255) if i % 3 else (62, 58, 60, 255))
    return im


def cap():
    """The beam's top: weathered slate."""
    r = random.Random(11)
    im = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            v = 62 + r.uniform(-7, 7) - (14 if y % 8 == 7 or (x + (y // 8) * 4) % 8 == 7 else 0)
            im.putpixel((x, y), (clamp(v * 0.97), clamp(v), clamp(v * 1.08), 255))
    return im


def veil(hem):
    """Long strips of black cloth, a little light between them; the lowest end in rags."""
    r = random.Random(23)
    im = Image.new('RGBA', (16, 16))
    ends = [16 - r.randrange(0, 7) for _ in range(16)]
    for x in range(16):
        fold = 21 + 9 * math.sin(x * math.pi / 2.0 + 0.6)
        for y in range(16):
            if x in (4, 11) and (y + x) % 16 > 3 and not hem:
                continue
            if hem and (y >= ends[x] or x in (4, 11)):
                continue
            v = fold + r.uniform(-1.5, 1.5)
            im.putpixel((x, y), (clamp(v), clamp(v), clamp(v * 1.18), 255))
    return im


def ring():
    r = random.Random(5)
    im = Image.new('RGBA', (16, 16))
    for x in range(16):
        for y in range(16):
            v = 226 + r.uniform(-12, 12)
            im.putpixel((x, y), (clamp(v), clamp(v * 0.93), clamp(v * 0.80), 255))
    return im


def talisman():
    """A long slip of old paper, slightly turned: a broken ring in ink, a stroke falling from it, a black corner already burnt."""
    im = Image.new('RGBA', (16, 16))
    paper, shade, edge = (222, 212, 186, 255), (198, 186, 156, 255), (150, 136, 108, 255)
    ink, wet = (24, 22, 30, 255), (70, 62, 74, 255)
    for y in range(16):
        off = 1 if y < 5 else 0 if y < 11 else -1
        for x in range(5, 12):
            px = x + off
            im.putpixel((px, y), edge if x == 5 or x == 11 or y in (0, 15) else shade if (x * 3 + y * 5) % 7 == 0 else paper)
    for x, y in ((8, 2), (9, 2), (7, 3), (10, 3), (7, 4), (10, 4), (8, 5), (7, 5)):
        im.putpixel((x, y), ink)
    im.putpixel((10, 5), wet)
    for y in range(7, 13):
        im.putpixel((8, y), ink)
    for x, y in ((7, 8), (9, 9), (6, 9), (10, 10), (7, 12), (9, 12)):
        im.putpixel((x, y), wet if y == 12 else ink)
    for x, y in ((4, 15), (5, 15), (6, 15), (4, 14), (5, 14), (4, 13)):
        im.putpixel((x, y), (0, 0, 0, 0))
    for x, y in ((7, 15), (6, 14), (5, 13), (4, 12)):
        im.putpixel((x, y), (30, 26, 28, 255))
    im.putpixel((7, 14), (196, 104, 48, 255))
    im.putpixel((6, 13), (150, 70, 36, 255))
    return im


def cloth():
    """The falling curtain: heavy black cloth. Never quite black (the Hush makes a mirror of what is, shaders/post/hush.fsh)."""
    r = random.Random(3)
    im = Image.new('RGBA', (64, 64))
    for x in range(64):
        fold = 0.5 + 0.5 * math.sin(x / 64 * math.tau * 4) * 0.7 + 0.15 * math.sin(x / 64 * math.tau * 9 + 1)
        for y in range(64):
            weave = 1.6 if (x + y) % 2 else 0
            v = 9 + 25 * max(0, fold) ** 1.5 + weave + r.uniform(-1, 1) + 5 * (y / 63) ** 3
            im.putpixel((x, y), (clamp(v), clamp(v), clamp(v * 1.16 + 1), 255))
    return im


# ---------------------------------------------------------------- the gate's pieces (beam along X)

def box(a, b, tex, only=None, tint=None, rot=None):
    faces = {}
    for f in only or ('north', 'south', 'east', 'west', 'up', 'down'):
        u = {'north': (a[0], a[1], b[0], b[1]), 'south': (a[0], a[1], b[0], b[1]), 'east': (a[2], a[1], b[2], b[1]), 'west': (a[2], a[1], b[2], b[1]),
             'up': (a[0], a[2], b[0], b[2]), 'down': (a[0], a[2], b[0], b[2])}[f]
        u = [max(0, min(16, v)) for v in u]
        faces[f] = {'uv': [u[0], 16 - u[3], u[2], 16 - u[1]] if f not in ('up', 'down') else [u[0], u[1], u[2], u[3]], 'texture': '#' + tex}
    e = {'from': list(a), 'to': list(b), 'faces': faces}
    if rot:
        e['rotation'] = rot
    return e


def along(e):
    """The same box with its grain running along the beam."""
    for f in ('north', 'south'):
        if f in e['faces']:
            u0, v0, u1, v1 = e['faces'][f]['uv']
            e['faces'][f] = {'uv': [v0, u0, v1, u1], 'texture': e['faces'][f]['texture'], 'rotation': 90}
    return e


POST = box((4, 0, 4), (12, 16, 12), 'wood')


def ring_boxes():
    """An open ring standing on the beam, of eight sides, one of them missing."""
    out = []
    for i in range(8):
        if i == 6:
            continue
        a = i * 45.0
        # Each side is a bar at the top of the ring, turned round its middle (8, 8).
        out.append(box((5.4, 13.0, 7), (10.6, 14.8, 9), 'ring', rot={'origin': [8, 8, 8], 'axis': 'z', 'angle': a if a <= 180 else a - 360}))
    return out


PARTS = {
    'foot': [box((2, 0, 2), (14, 3, 14), 'cap'), box((3, 3, 3), (13, 5, 13), 'cap'), POST],
    'post': [POST],
    'joint': [POST, along(box((0, 4, 5), (16, 11, 11), 'wood')), box((3, 3, 3), (13, 4, 13), 'cap')],
    'tie': [along(box((0, 4, 5), (16, 11, 11), 'wood'))],
    'strut': [box((5, 0, 6.5), (11, 16, 9.5), 'wood'), box((4, 3, 6), (12, 13, 10), 'cap')],
    'beam': [along(box((0, 0, 3), (16, 7, 13), 'wood')), box((0, 7, 1), (16, 11, 15), 'cap')],
    'end_right': [along(box((0, 0, 3), (7, 7, 13), 'wood')), box((0, 7, 1), (8, 11, 15), 'cap'), box((8, 8.5, 1.5), (13, 12.5, 14.5), 'cap'),
                  box((13, 10.5, 2), (16, 14, 14), 'cap')],
    'end_left': [along(box((9, 0, 3), (16, 7, 13), 'wood')), box((8, 7, 1), (16, 11, 15), 'cap'), box((3, 8.5, 1.5), (8, 12.5, 14.5), 'cap'),
                 box((0, 10.5, 2), (3, 14, 14), 'cap')],
    'veil': [box((0, 0, 7.6), (16, 16, 7.6), 'veil', ('north', 'south')), box((0, 0, 8.6), (16, 16, 8.6), 'veil', ('north', 'south'))],
    'hem': [box((0, 0, 7.6), (16, 16, 7.6), 'hem', ('north', 'south')), box((0, 0, 8.6), (16, 16, 8.6), 'hem', ('north', 'south'))],
    'ring': ring_boxes(),
}


def main():
    png(wood(), 'block', 'hush_gate_wood.png')
    png(cap(), 'block', 'hush_gate_cap.png')
    png(veil(False), 'block', 'hush_gate_veil.png')
    png(veil(True), 'block', 'hush_gate_hem.png')
    png(ring(), 'block', 'hush_gate_ring.png')
    png(Image.new('RGBA', (16, 16), (0, 0, 0, 255)), 'block', 'hush_water.png')
    png(talisman(), 'item', 'hush_talisman.png')
    png(cloth(), 'entity', 'hush_curtain.png')
    variants = {}
    for name, boxes in PARTS.items():
        # The second layer of a veil is shifted half a strip, so no light comes straight through.
        if name in ('veil', 'hem'):
            for f in boxes[1]['faces'].values():
                f['uv'] = [16, f['uv'][1], 0, f['uv'][3]]
        used = {f['texture'][1:] for b in boxes for f in b['faces'].values()}
        tex = {t: f'jjk:block/hush_gate_{t}' for t in sorted(used)}
        tex['particle'] = 'jjk:block/hush_gate_wood'
        for b in boxes:
            if name == 'ring':
                b['shade'] = False
                b['light_emission'] = 15
        save({'ambientocclusion': name != 'ring', 'textures': tex, 'elements': boxes}, 'models', 'block', f'hush_gate_{name}.json')
        variants[f'axis=x,part={name}'] = {'model': f'jjk:block/hush_gate_{name}'}
        variants[f'axis=z,part={name}'] = {'model': f'jjk:block/hush_gate_{name}', 'y': 90}
    save({'variants': variants}, 'blockstates', 'hush_gate.json')
    save({'model': {'type': 'minecraft:model', 'model': 'jjk:item/hush_talisman'}}, 'items', 'hush_talisman.json')
    save({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjk:item/hush_talisman'},
          'display': {'thirdperson_righthand': {'rotation': [-75, 0, 0], 'translation': [0, 2.5, -3], 'scale': [0.5, 0.5, 0.5]},
                      'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13], 'scale': [0.5, 0.5, 0.5]}}}, 'models', 'item', 'hush_talisman.json')


main()
