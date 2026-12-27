#!/usr/bin/env python3
"""The six fighters' items (firstdeath/Keepsakes.java): models and names, and the worn katana's picture. The other five
pictures are the old survival system's own. Run: python3 tools/gen_keepsakes.py"""
import json
import os
import re

from PIL import Image

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources')
ASSETS = os.path.join(RES, 'assets/jjk')

# name: shown as, held like (no recipes: how they are come by is still to be decided)
ITEMS = {
    'blindfold': ('Blindfold', 'generated'),
    'cursed_finger': ('Cursed Finger', 'generated'),
    'scratch_off_ticket': ('Scratch-Off Ticket', 'generated'),
    'cursed_ring': ('Promise Ring', 'generated'),
    'comb': ('Comb', 'generated'),
    'worn_katana': ('Worn Katana', 'handheld'),
}


# In the hand of its scene: turned (x: up out of the fist, along the forearm), moved (px) and sized.
HANDS = {
    'blindfold': ([-40, 0, 0], [3.5, 2, 1], 0.42),
    'cursed_finger': ([-90, 0, 45], [0, 1.5, -2.5], 0.4),
    'scratch_off_ticket': ([-75, 0, 0], [0, 1.5, -3], 0.4),
    'cursed_ring': ([-80, 0, 0], [0, 1.5, -2.5], 0.32),
    'comb': ([165, 0, 0], [0, -1.5, 0], 0.42),
}


def save(data, *path):
    with open(os.path.join(*path), 'w') as f:
        json.dump(data, f, indent=2)
        f.write('\n')


def katana():
    """In its scabbard, corner to corner like any sword: black lacquer, a blue cord, a pale wrapped hilt."""
    im = Image.new('RGBA', (16, 16))
    dark, mid, light = (18, 20, 30, 255), (38, 44, 66, 255), (84, 96, 134, 255)
    for i in range(5, 16):
        x, y = i, 15 - i
        im.putpixel((x, y), mid)
        if x + 1 < 16:
            im.putpixel((x + 1, y), dark)
        if y - 1 >= 0 and i % 4:
            im.putpixel((x, y - 1), light)
    for x, y in ((8, 7), (8, 6), (9, 7)):
        im.putpixel((x, y), (79, 120, 200, 255))
    for x, y in ((3, 10), (4, 11), (5, 12), (4, 10), (5, 11)):
        im.putpixel((x, y), (196, 160, 84, 255))
    for i, (x, y) in enumerate(((0, 15), (1, 14), (2, 13), (3, 12), (1, 15), (2, 14), (3, 13), (4, 12))):
        im.putpixel((x, y), (224, 220, 206, 255) if i % 2 else (122, 116, 112, 255))
    im.save(os.path.join(ASSETS, 'textures/item/worn_katana.png'))


katana()
lang = os.path.join(ASSETS, 'lang/en_us.json')
text = open(lang).read()
for name, (shown, held) in ITEMS.items():
    model = {'parent': 'minecraft:item/' + held, 'textures': {'layer0': 'jjk:item/' + name}}
    if name in HANDS:
        turn, move, size = HANDS[name]
        model['display'] = {'thirdperson_righthand': {'rotation': turn, 'translation': move, 'scale': [size] * 3}}
    save(model, ASSETS, 'models/item', name + '.json')
    save({'model': {'type': 'minecraft:model', 'model': 'jjk:item/' + name}}, ASSETS, 'items', name + '.json')
    key = '"item.jjk.%s": ' % name
    if key in text:
        text = re.sub(re.escape(key) + '"[^"]*"', key + json.dumps(shown), text)
    else:
        text = text.replace('  "item.jjk.comb"', '  %s%s,\n  "item.jjk.comb"' % (key, json.dumps(shown)), 1)
json.loads(text)
open(lang, 'w').write(text)
print('keepsakes written')
