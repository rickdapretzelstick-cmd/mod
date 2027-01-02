#!/usr/bin/env python3
"""The six fighters' items as things, not pictures, and still Minecraft's: cubes a pixel large, few of them, a handful of flat colours each.

    python3 -B tools/item_models.py            # the held ones; tools/gen_rest_places.py stands the same ones on their pedestals

What they have from the show is their shape and their colours. The finger: wine-coloured, torn off at the root, a black pointed nail. The blindfold: one plain black
band. The ring: plain silver. Miwa's sword: an indigo grip with pale diamonds, a dark green cap, a plain steel guard, a black scabbard. The ticket and the comb are
nowhere to be seen in it: a scratch card with the train on it, and a pocket comb.
"""
import json
import os

import numpy as np
from PIL import Image

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk')
SIDES = {'west': (0, -1), 'east': (0, 1), 'down': (1, -1), 'up': (1, 1), 'north': (2, -1), 'south': (2, 1)}


class Vox:
    """What is filled, and with what: cubes a pixel large, sixteen to a block, as everything of Minecraft's is."""
    def __init__(self, name, n=(16, 16, 16)):
        self.name, self.step, self.low, self.n = name, 1, np.zeros(3), n
        self.full, self.rgb = np.zeros(self.n, bool), np.zeros(self.n + (3,))

    def put(self, x, y, z, c):
        i = (x, y, z)
        self.full[i], self.rgb[i] = c is not None, c if c is not None else 0

    def box(self, x0, y0, z0, x1, y1, z1, c):
        for i in np.ndindex(x1 - x0, y1 - y0, z1 - z0):
            self.put(x0 + i[0], y0 + i[1], z0 + i[2], c(x0 + i[0], y0 + i[1], z0 + i[2]) if callable(c) else c)

    def over(self):
        """The other way up."""
        self.full, self.rgb = self.full[:, ::-1], self.rgb[:, ::-1]
        return self

    def boxes(self):
        left, out = self.full.copy(), []
        order = sorted(range(3), key=lambda a: -self.n[a])
        for i in np.ndindex(self.n):
            if not left[i]:
                continue
            a, b = list(i), [v + 1 for v in i]
            for ax in order:
                while b[ax] < self.n[ax]:
                    s = [slice(a[k], b[k]) for k in range(3)]
                    s[ax] = slice(b[ax], b[ax] + 1)
                    if not left[tuple(s)].all():
                        break
                    b[ax] += 1
            left[tuple(slice(p, q) for p, q in zip(a, b))] = False
            out.append((a, b))
        return out

    def bake(self):
        """Its picture, and its elements (as they stand)."""
        faces, boxes = [], self.boxes()
        for k, (a, b) in enumerate(boxes):
            for side, (ax, d) in SIDES.items():
                at = b[ax] - 1 if d > 0 else a[ax]
                s = [slice(p, q) for p, q in zip(a, b)]
                s[ax] = at
                own = self.rgb[tuple(s)]
                if 0 <= at + d < self.n[ax]:
                    s[ax] = at + d
                    if self.full[tuple(s)].all():
                        continue
                # (To picture rows from the top, and columns from the left, as one looks at that side.)
                if ax == 1:
                    pic = own.transpose(1, 0, 2) if d > 0 else own.transpose(1, 0, 2)[::-1]
                elif ax == 0:
                    pic = own[::-1] if d < 0 else own[::-1, ::-1]
                else:
                    pic = own.transpose(1, 0, 2)[::-1] if d > 0 else own.transpose(1, 0, 2)[::-1, ::-1]
                faces.append((k, side, pic))
        size = 32
        while True:
            at, x, y, row = [], 0, 0, 0
            for f in sorted(range(len(faces)), key=lambda f: -faces[f][2].shape[0]):
                h, w = faces[f][2].shape[:2]
                if x + w > size:
                    x, y, row = 0, y + row, 0
                at.append((f, x, y))
                x, row = x + w, max(row, h)
            if y + row <= size:
                break
            size *= 2
        im, els = np.zeros((size, size, 3)), [{'from': None, 'to': None, 'faces': {}} for _ in boxes]
        for e, (a, b) in zip(els, boxes):
            e['from'], e['to'] = [list(self.low + np.array(v) * self.step) for v in (a, b)]
        for f, x, y in at:
            k, side, pic = faces[f]
            h, w = pic.shape[:2]
            im[y:y + h, x:x + w] = pic
            u = 16 / size
            els[k]['faces'][side] = {'uv': [round(v * u, 5) for v in (x + .02, y + .02, x + w - .02, y + h - .02)], 'texture': '#v'}
        Image.fromarray(np.clip(im, 0, 255).astype('uint8')).save(os.path.join(ASSETS, f'textures/item/sanctum/v_{self.name}.png'))
        return [e for e in els if e['faces']]


def moved(els, size=1.0, by=(0, 0, 0), about=(8, 8, 8), turn=None):
    """Larger, and somewhere else; and all of it turned."""
    out = []
    for e in els:
        e = dict(e, **{k: [round((v - c) * size + c + d, 4) for v, c, d in zip(e[k], about, by)] for k in ('from', 'to')})
        if turn:
            e['rotation'] = {'origin': [8, 8, 8], 'axis': turn[0], 'angle': turn[1]}
        out.append(e)
    return out


# ------------------------------------------------------------------ what they look like
def finger(name='finger'):
    """Standing, its root at 1 and the point of its nail at 15; the nail to the south."""
    v = Vox(name)
    LIT, MID, LOW, DEEP, NAIL, SHINE, BONE = (160, 84, 110), (122, 54, 80), (86, 34, 58), (56, 20, 42), (26, 18, 30), (92, 76, 108), (206, 178, 162)
    for y in range(2, 13):
        a, b = (6, 10)
        knuckle = y in (5, 9)
        c = lambda x, yy, z: DEEP if yy in (5, 9) and z == 9 and x in (7, 8) else LIT if x == 6 else LOW if x == 9 or z == 6 else MID  # noqa: E731
        v.box(a, y, a, b, y + 1, b, c)
        if knuckle:
            v.box(5, y, 7, 11, y + 1, 9, MID)
        if y == 12:
            for x, z in ((6, 6), (9, 6), (6, 7), (9, 7), (7, 6), (8, 6)):
                v.put(x, y, z, None)
    v.box(5, 2, 6, 11, 4, 10, DEEP), v.box(6, 2, 5, 10, 4, 11, DEEP)      # Torn off: wider, ragged, bone in it.
    v.box(7, 2, 7, 9, 3, 9, BONE)
    for x, z in ((5, 7), (10, 9), (7, 10), (8, 5)):
        v.put(x, 1, z, DEEP)
    v.box(7, 11, 10, 9, 14, 11, NAIL), v.put(7, 14, 10, NAIL), v.put(7, 12, 10, SHINE), v.put(7, 11, 10, SHINE)
    return v


def blindfold(name='blindfold'):
    """Round nobody's head, his face to the south: one plain black band."""
    v = Vox(name)
    DARK, CLOTH, FOLD = (16, 16, 21), (30, 30, 39), (50, 51, 65)
    for x in range(3, 13):
        for z in range(3, 13):
            ex, ez = x in (3, 12), z in (3, 12)
            if (ex or ez) and not (ex and ez):
                for y in range(6 if z > 4 else 7, 10):
                    v.put(x, y, z, FOLD if y == 9 else DARK if y == 7 and (x + z) % 5 else CLOTH)
    v.box(7, 6, 2, 9, 9, 3, DARK)                                         # Its knot, and two ends.
    v.box(6, 3, 2, 7, 7, 3, CLOTH), v.box(9, 4, 2, 10, 7, 3, CLOTH)
    return v


def ring(name='ring'):
    """Standing, and one looks through it: a plain band of silver."""
    v = Vox(name)
    LIT, MID, LOW, GEM = (238, 242, 250), (186, 194, 212), (122, 130, 154), (176, 226, 255)
    for x in range(3, 13):
        for y in range(3, 13):
            d = max(abs(x - 7.5), abs(y - 7.5)) + 0.5 * min(abs(x - 7.5), abs(y - 7.5))
            if 4.5 < d < 6.3:
                v.box(x, y, 7, x + 1, y + 1, 9, LIT if x - y < -3 or (x, y) in ((6, 12), (7, 12)) else LOW if x - y > 3 else MID)
    v.box(7, 12, 7, 9, 13, 9, GEM)
    return v


def comb(name='comb'):
    """Its back up, its teeth down, and one of them gone."""
    v = Vox(name)
    LIT, MID, LOW = (206, 134, 58), (156, 86, 32), (92, 44, 20)
    for x in range(1, 15):
        v.box(x, 8, 7, x + 1, 12 if 2 <= x <= 13 else 11, 9, lambda xx, y, z: LIT if y == 11 else LOW if (xx + y) % 7 in (0, 1) else MID)
        if x % 2 == 1 or x == 14:
            v.box(x, 7 if x == 9 else 3 if x < 14 else 4, 7, x + 1, 8, 8, LOW if x % 4 == 1 else MID)
    return v


def katana(name='katana', bare=False, low=0, long=17):
    """Upright, its grip below and its edge to the east."""
    v = Vox(name, (16, low + 8 + long, 16))
    INDIGO, PALE, CAP, STEEL, LACQUER, GLOSS, BLADE, EDGE, GOLD = (58, 50, 116), (204, 202, 224), (34, 82, 78), (122, 138, 160), (24, 25, 36), (58, 62, 86), (150, 164, 188), (240, 246, 255), (196, 160, 84)
    v.box(7, low, 7, 9, low + 1, 8, CAP)
    v.box(7, low + 1, 7, 9, low + 7, 8, lambda x, y, z: PALE if (x + y - low) % 3 == 0 else INDIGO)
    v.box(6, low + 7, 6, 10, low + 8, 9, STEEL)
    for y in range(low + 8, low + 8 + long):
        t = (y - low - 8) / long
        o = 1 if t > 0.72 else 0                                          # (Its bow.)
        if bare:
            v.put(7 + o, y, 7, GOLD if t == 0 else BLADE)
            if y < low + 7 + long:
                v.put(8 + o, y, 7, GOLD if t == 0 else EDGE)
        else:
            cord = low + 10 <= y < low + 12
            v.box(7 + o, y, 7, 9 + o, y + 1, 8, INDIGO if cord else STEEL if y == low + 7 + long else lambda x, yy, z, o=o: GLOSS if x == 7 + o else LACQUER)
    return v


CARD = ("oooooooooooo", "orrrrrrrrrro", "orwrwrwrwrro", "orrrrrrrrrro", "oyyyyyyyyyyo", "oyyyyywwwwyo", "oyywwwwwbbwo", "oywbwbwwwwwo", "oygggggggggo", "oyyyyyyyyyyo", "oy%sy%sy%syo", "oy%sy%sy%syo", "oyyyyyyyyyyo", "oookkokkkooo")
INK = {'o': (176, 120, 24), 'r': (196, 28, 44), 'w': (246, 244, 236), 'y': (240, 206, 62), 'b': (44, 60, 92), 'g': (46, 150, 88), 'k': (52, 38, 24), 's': (168, 174, 188), 'S': (206, 212, 222), '7': (196, 28, 44)}


def ticket(shown=2, name='ticket'):
    """A scratch card with the train on it, and three windows of silver, {@code shown} of them rubbed off."""
    won, hid = ('77', 'w7'), ('sS', 'Ss')
    im = Image.new('RGB', (32, 16), INK['w'])
    rows = [r % tuple((won if k < shown else hid)[i - 10] for k in range(3)) if i in (10, 11) else r for i, r in enumerate(CARD)]
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            im.putpixel((x, y), INK[c])
            edge = x in (0, 11) or y in (0, 13)
            im.putpixel((16 + x, y), (196, 176, 138) if edge else (176, 164, 140) if y % 2 == 0 and 1 < x < 10 - y % 3 else (238, 230, 208))
    im.save(os.path.join(ASSETS, f'textures/item/sanctum/v_{name}_{shown}.png'))
    f = {'south': [0, 0, 6, 14], 'north': [8, 0, 14, 14]} | {s: [8, 0, 8.5, 1] for s in ('up', 'down', 'east', 'west')}
    return [{'from': [2, 1, 7.5], 'to': [14, 15, 8.5], 'faces': {s: {'uv': v, 'texture': '#v'} for s, v in f.items()}}]


def icon(name, rows, ink):
    """What lies in the inventory, and on the ground: a picture of it, as of any trident."""
    im = Image.new('RGBA', (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != '.':
                im.putpixel((x, y), ink[c] + (255,))
    im.save(os.path.join(ASSETS, f'textures/item/{name}.png'))


def icons():
    icon('cursed_finger', (
        '................', '.............nn.', '............nsn.', '...........nsnn.', '..........dssn..', '.........dmnnd..', '........dmmmd...', '.......dLmmld...', '......dLLmld....', '.....dLmmld.....',
        '....dLmmld......', '...dLLmld.......', '..ddmmmd........', '..dbbldd........', '.dbrbdd.........', '..dd.d..........'),
        {'n': (26, 18, 30), 's': (92, 76, 108), 'd': (46, 16, 34), 'm': (122, 54, 80), 'L': (160, 84, 110), 'l': (86, 34, 58), 'b': (206, 178, 162), 'r': (122, 24, 36)})
    icon('cursed_ring', (
        '................', '................', '.......gg.......', '......oGGo......', '....ooWWMMoo....', '...oWWMMMMMMo...', '...oWMoooomLo...', '..oWMo....oMLo..', '..oWMo....oMLo..', '..oWMo....oMLo..', '..oMMo....oLLo..',
        '...oMMoooomLo...', '...oMMMMLLLLo...', '....ooLLLLoo....', '......oooo......', '................'),
        {'g': (226, 246, 255), 'G': (150, 210, 250), 'o': (62, 68, 90), 'W': (238, 242, 250), 'M': (186, 194, 212), 'm': (150, 158, 180), 'L': (122, 130, 154)})
    im = Image.new('RGBA', (16, 16))                                      # Her sword, corner to corner.
    for i in range(16):
        x, y = i, 15 - i
        a, b, c = ((34, 82, 78),) * 3 if i == 0 else ((204, 202, 224) if i % 2 else (58, 50, 116), (84, 74, 150), (40, 34, 84)) if i < 5 else ((122, 138, 160),) * 3 if i == 5 else ((58, 50, 116),) * 3 if i == 7 else ((24, 25, 36), (76, 82, 112), (14, 14, 22))
        for (px, py), v in (((x, y), a), ((x, y - 1), b), ((x + 1, y), c)):
            if 0 <= px < 16 and 0 <= py < 16:
                im.putpixel((px, py), v + (255,))
    for x, y in ((3, 8), (4, 9), (6, 11), (7, 12)):
        im.putpixel((x, y), (122, 138, 160, 255))
    im.save(os.path.join(ASSETS, 'textures/item/worn_katana.png'))


# ------------------------------------------------------------------ in the hand
FLAT = {
    'thirdperson_righthand': dict(rotation=[0, 0, 0], translation=[0, 3, 1], scale=[0.55] * 3),
    # (Thick as they are, the size of a flat one is too much there: all of it is to be seen.)
    'firstperson_righthand': dict(rotation=[0, -75, 12], translation=[-1.6, 3.6, 0.6], scale=[0.46] * 3),
}
SWORD = {
    'thirdperson_righthand': dict(rotation=[0, -90, 55], translation=[0, 4, 0.5], scale=[0.85] * 3),
    'thirdperson_lefthand': dict(rotation=[0, 90, -55], translation=[0, 4, 0.5], scale=[0.85] * 3),
    'firstperson_righthand': dict(rotation=[0, -90, 25], translation=[1.13, 3.2, 1.13], scale=[0.68] * 3),
    'firstperson_lefthand': dict(rotation=[0, 90, -25], translation=[1.13, 3.2, 1.13], scale=[0.68] * 3),
}


def hand(turn, move, size):
    """In the hand of its scene: turned (x: up out of the fist, along the forearm), moved (px) and sized."""
    return {'thirdperson_righthand': dict(rotation=turn, translation=move, scale=[size] * 3)}


def save(data, *path):
    with open(os.path.join(ASSETS, *path), 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def solid(name, els, tex, display):
    t = f'jjk:item/sanctum/v_{tex}'
    json.dump({'gui_light': 'front', 'textures': {'v': t, 'particle': t}, 'display': display, 'elements': els}, open(os.path.join(ASSETS, f'models/item/sanctum/{name}.json'), 'w'), separators=(',', ':'))
    print(name, len(els), 'boxes')


def item(name, els, tex, display):
    """A picture in a slot, on the ground and in a frame; a thing in the hand, and in a scene."""
    solid(name + '_solid', els, tex, display)
    save({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'jjk:item/' + name}}, 'models/item', name + '.json')
    save({'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context',
                    'cases': [{'when': ['gui', 'ground', 'fixed'], 'model': {'type': 'minecraft:model', 'model': 'jjk:item/' + name}}],
                    'fallback': {'type': 'minecraft:model', 'model': f'jjk:item/sanctum/{name}_solid'}}}, 'items', name + '.json')


def prop(name, els, tex, display):
    solid(name, els, tex, display)
    save({'model': {'type': 'minecraft:model', 'model': 'jjk:item/sanctum/' + name}}, 'items', name + '.json')


def held():
    icons()
    slant = ('z', -45)
    f = moved(finger().bake(), turn=slant)
    item('cursed_finger', f, 'finger', FLAT | hand([-90, 0, 45], [0, 1.5, -2.5], 0.4))
    prop('finger_held', f, 'finger', hand([0, 0, 45], [0, 0, 0.6], 0.42))
    prop('finger_whole', finger().bake(), 'finger', {})
    item('blindfold', blindfold().bake(), 'blindfold', FLAT | hand([-40, 0, 0], [3.5, 2, 1], 0.42))
    item('cursed_ring', ring().bake(), 'ring', FLAT | hand([-80, 0, 0], [0, 1.5, -2.5], 0.32))
    item('scratch_off_ticket', ticket(), 'ticket_2', FLAT | hand([-75, 0, 0], [0, 1.5, -3], 0.4))
    item('comb', comb().bake(), 'comb', FLAT | hand([165, 0, 0], [0, -1.5, 0], 0.42))
    item('worn_katana', moved(katana().bake(), by=(0, -4, 0), turn=slant), 'katana', SWORD)


if __name__ == '__main__':
    held()
