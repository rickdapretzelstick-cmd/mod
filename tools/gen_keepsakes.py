#!/usr/bin/env python3
"""The six fighters' items (firstdeath/Keepsakes.java): their names. What they look like: tools/item_models.py. Run: python3 tools/gen_keepsakes.py"""
import json
import os
import re

RES = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources')
ASSETS = os.path.join(RES, 'assets/jjk')

# name: shown as (no recipes: how they are come by is still to be decided)
ITEMS = {
    'blindfold': 'Blindfold',
    'cursed_finger': 'Cursed Finger',
    'scratch_off_ticket': 'Scratch-Off Ticket',
    'cursed_ring': 'Promise Ring',
    'comb': 'Comb',
    'worn_katana': 'Worn Katana',
}


lang = os.path.join(ASSETS, 'lang/en_us.json')
text = open(lang).read()
for name, shown in ITEMS.items():
    key = '"item.jjk.%s": ' % name
    if key in text:
        text = re.sub(re.escape(key) + '"[^"]*"', key + json.dumps(shown), text)
    else:
        text = text.replace('  "item.jjk.comb"', '  %s%s,\n  "item.jjk.comb"' % (key, json.dumps(shown)), 1)
json.loads(text)
open(lang, 'w').write(text)
print('keepsakes written')
