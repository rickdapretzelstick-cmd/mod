#!/usr/bin/env python3
"""
Gives Rika's rig the joints she lacked (docs/RIKA_ANIMS_AND_IMPACT_KIT_PROMPT.md): her whole torso was one bone, so she
could only bend at the hips, and her arms hung straight off it. This splits the torso into

    body (hips and abdomen; still the root, so every existing clip that moves "body" moves her whole)
      spine (the middle of the ribcage)
        chest (upper back, pectorals, trapezius)
          neck -> head -> jaw ...
          right_shoulder -> right_upper_arm -> right_forearm -> right_hand ...
          left_shoulder  -> left_upper_arm  -> left_forearm  -> left_hand ...
      tail_0 -> ...

Every bone that existed keeps its name and pivot, and the cubes don't move: only which bone carries them changes, chosen
by height. Existing clips play exactly as before; new clips can bend her spine, chest and shoulders.

    python3 tools/rika_rig_joints.py      # rewrites src/main/resources/assets/jjk/models/bb/rika.bbmodel in place (once)
"""
import copy
import json
import os
import sys
import uuid

PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'models', 'bb', 'rika.bbmodel')

# Pivots (model pixels). Her hips are at y 30, her shoulders' sockets at about y 44.
SPINE = [0, 34, 4]
CHEST = [0, 39, 4]
SHOULDER = {'right': [-6, 44, 3], 'left': [6, 44, 3]}
# Cubes whose centre is at or above these heights move up to the spine / the chest.
SPINE_FROM = 32.5
CHEST_FROM = 38.5


def group_like(template, name, origin):
    g = copy.deepcopy(template)
    g['name'] = name
    g['origin'] = list(origin)
    g['rotation'] = [0, 0, 0]
    g['uuid'] = str(uuid.uuid4())
    g['children'] = []
    return g


def main():
    d = json.load(open(PATH))
    root = d['outliner'][0]
    body = next(c for c in root['children'] if isinstance(c, dict) and c['name'] == 'body')
    names = set()

    def collect(o):
        for c in o.get('children', []):
            if isinstance(c, dict):
                names.add(c['name'])
                collect(c)

    collect(root)
    if 'chest' in names:
        sys.exit('rika.bbmodel already has the extra joints')

    els = {e['uuid']: e for e in d['elements']}
    spine = group_like(body, 'spine', SPINE)
    chest = group_like(body, 'chest', CHEST)
    kept = []
    for c in list(body['children']):
        if isinstance(c, str) and c in els:
            e = els[c]
            mid = (e['from'][1] + e['to'][1]) / 2
            if mid >= CHEST_FROM:
                chest['children'].append(c)
            elif mid >= SPINE_FROM:
                spine['children'].append(c)
            else:
                kept.append(c)
        elif isinstance(c, dict) and c['name'] == 'neck':
            chest['children'].append(c)
        elif isinstance(c, dict) and c['name'] in ('right_upper_arm', 'left_upper_arm'):
            side = c['name'].split('_')[0]
            sh = group_like(body, side + '_shoulder', SHOULDER[side])
            sh['children'].append(c)
            chest['children'].append(sh)
        else:
            kept.append(c)
    spine['children'].append(chest)
    body['children'] = kept + [spine]
    with open(PATH, 'w') as f:
        json.dump(d, f, separators=(',', ':'))
    counts = {g['name']: sum(1 for c in g['children'] if isinstance(c, str)) for g in (body, spine, chest)}
    print('rika.bbmodel: torso split', counts)


if __name__ == '__main__':
    main()
