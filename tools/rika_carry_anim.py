#!/usr/bin/env python3
"""
Rika's carry pose (docs/RIKA_CARRY_PROMPT.md): both arms brought forward and bent, her hands cupped together in front
of her chest, cradling the block Yuta had her lift; a slow breath and sway so she isn't frozen while she holds it.

    python3 tools/rika_carry_anim.py      # writes src/main/resources/assets/jjk/animations/rika/rika_carry.json

Bone rotations are Blockbench degrees on her rig (body, three-part arms, no legs). Tune the POSE table and re-run.
"""
import json
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'jjk', 'animations', 'rika',
                   'rika_carry.json')

# The held pose: (bone, rotation) at rest of the loop; BREATH adds to it at the loop's middle.
POSE = {
    'body': {'rot': [8, 0, 0], 'pos': [0, -1, -1]},
    'head': {'rot': [14, 0, 0]},
    # (Solved for her palms to meet in front of her chest, a block's width apart, about 31 px up and 17 forward: her
    # arms aren't mirror images at rest (the left forearm is already raised), so the two sides differ.)
    'right_upper_arm': {'rot': [-18, 37, -14]},
    'right_forearm': {'rot': [-48, 0, 0]},
    'right_hand': {'rot': [0, 0, 0]},
    'left_upper_arm': {'rot': [4, -21, -39]},
    'left_forearm': {'rot': [-3, 0, 0]},
    'left_hand': {'rot': [0, 0, 0]},
}
BREATH = {
    'body': {'rot': [2, 0, 0], 'pos': [0, 0.8, 0]},
    'right_upper_arm': {'rot': [-3, 0, 0]},
    'left_upper_arm': {'rot': [-3, 0, 0]},
    'head': {'rot': [-2, 2, 0]},
}
DURATION = 3000


def key(t, extra=None):
    bones = {}
    for b, ch in POSE.items():
        out = {}
        for k, v in ch.items():
            add = (extra or {}).get(b, {}).get(k, [0, 0, 0])
            out[k] = [round(v[i] + add[i], 3) for i in range(3)]
        out['ease'] = 'EASE_IN_OUT'
        bones[b] = out
    return {'t': t, 'bones': bones}


def main():
    clip = {
        'name': 'rika_carry',
        'rig': 'rika',
        'reference': 'Rika cradling a block in both arms (Yuta\'s utility, docs/RIKA_CARRY_PROMPT.md)',
        'duration': DURATION,
        'priority': 'SPECIAL',
        'blendIn': 250,
        'blendOut': 250,
        'loop': True,
        'authored': 'tools/rika_carry_anim.py',
        'keys': [key(0), key(DURATION // 2, BREATH), key(DURATION)],
    }
    with open(OUT, 'w') as f:
        json.dump(clip, f, indent=1)
        f.write('\n')
    print('wrote', os.path.relpath(OUT))


if __name__ == '__main__':
    main()
