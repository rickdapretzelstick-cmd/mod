#!/usr/bin/env python3
"""What one does at a pedestal (docs/RESTS.md, rest/Pulls.java): takes hold, pulls for all one is worth, lets go, and the time it comes.
Run: python3 tools/gen_rest_anims.py

The rules and the helpers are gen_sanctum_anims.py's. One stands 0.86 of a block from the middle of it; what one holds is {AT} from one's feet."""
import ast
import os

import numpy as np

from sword_ik import fk, hand_frame, to_author

HERE = os.path.dirname(os.path.abspath(__file__))
with open(os.path.join(HERE, 'gen_sanctum_anims.py')) as f:
    TOOLS, NAMES = {'pose', 'clip', 'loop', 'mix'}, {'OUT', 'WHO', 'IO'}
    tree = ast.parse(f.read())
    tree.body = [n for n in tree.body if isinstance(n, (ast.Import, ast.ImportFrom)) or isinstance(n, ast.FunctionDef) and n.name in TOOLS
                 or isinstance(n, ast.Assign) and any(isinstance(x, ast.Name) and x.id in NAMES for t in n.targets for x in ast.walk(t))]
    exec(compile(tree, 'gen_sanctum_anims.py', 'exec'), globals())
WHO = 'tools/gen_rest_anims.py'
AT = (0.0, 17.4, 12.6)


def reach(p, side, target):  # noqa: F811
    """As gen_sanctum_anims.py's, but solved rather than tried: the grip of one arm at ``target``, the elbow no odder than it has to be."""
    m, like = 1 if side == 'right' else -1, np.array([-70, -20, 14, -60.0])

    def miss(v):
        p[side + 'Arm'] = {'rot': [float(v[0]), float(v[1]) * m, float(v[2]) * m]}
        p[side + 'Forearm'] = {'rot': [float(v[3]), 0, 0]}
        return np.concatenate([to_author(hand_frame(fk(p), side)[0]) - np.array(target), 0.012 * (v - like), 40 * np.maximum(0, [v[3] + 4, -145 - v[3]]) * 0.05])
    best = None
    for seed in ([-70, -20, 14, -60], [-110, 0, 20, -30], [-30, -30, 10, -90]):
        v, damp = np.array(seed, float), 1.0
        for _ in range(25):
            e = miss(v)
            j = np.stack([(miss(v + d) - e) / 0.01 for d in np.eye(4) * 0.01], 1)
            st = np.linalg.solve(j.T @ j + damp * np.eye(4) * 0.01, -j.T @ e)
            v, damp = (v + st, damp * 0.5) if (miss(v + st) ** 2).sum() < (e ** 2).sum() else (v, damp * 3)
        c = (miss(v) ** 2).sum()
        if best is None or c < best[0]:
            best = (c, v)
    v = best[1]
    off = np.linalg.norm(miss(v)[:3])
    if off > 1.2:
        print('the', side, 'hand is', round(float(off), 1), 'px off', target)
    p[side + 'Arm'] = {'rot': [round(float(v[0]), 1), round(float(v[1]) * m, 1), round(float(v[2]) * m, 1)]}
    p[side + 'Forearm'] = {'rot': [round(float(v[3]), 1), 0, 0]}
    return p


def on_it(d, up=0.0, left=True):
    p = reach(pose(**d), 'right', (1.1, AT[1] + 0.9 + up, AT[2]))
    return reach(p, 'left', (-1.1, AT[1] - 0.7 + up, AT[2])) if left else p


stood = dict(head=(8, 0, 0), chest=(2, 0, 0), hips=(0, 0, 0), ra=(2, 0, 8), rf=-10, la=(2, 0, -8), lf=-10, rl=(4, 0, 4), rs=4, ll=(-4, 0, -4), ls=6)
lean = dict(stood, head=(4, 0, 0), chest=(16, -14, 0), hips=(6, -6, 0), la=(6, 0, -12), lf=-24, rl=(-20, 0, 6), rs=22, ll=(14, 0, -6), ls=12)
# The hand goes out, stops a breath short of it, and closes.
short = reach(pose(**dict(lean, chest=(10, -12, 0))), 'right', (1.6, AT[1] + 3.2, AT[2] - 4.2))
clip('rest_grip', 600, [(0, pose(**stood), LIN), (260, short, IO), (360, short, LIN), (600, on_it(lean, left=False), OE)], hold=True, blendIn=80)

# Both hands. Feet apart, one against the foot of it, the back doing the work; it gives nothing, and the shaking gets into all of it.
dig = dict(head=(-14, 0, 0), chest=(30, 0, 0), hips=(14, 0, 0), rl=(-54, 0, 13), rs=56, ll=(-2, 0, -13), ls=40, z=-1.6)
heave = dict(dig, head=(-22, 4, 3), chest=(24, 0, 3), hips=(8, 0, 2), rs=46, rl=(-50, 0, 13), ls=32, z=-2.2)
sag = dict(dig, head=(16, -6, -4), chest=(36, 0, -3), hips=(16, 0, -2), rl=(-58, 0, 13), rs=64, ls=48, z=-1.2)
keys, t, R = [(0, on_it(lean, left=False), LIN), (260, on_it(dig), IO)], 260, np.random.default_rng(6)
for base, n in ((dig, 5), (heave, 9), (sag, 5), (heave, 10), (dig, 4), (heave, 12), (sag, 6)):
    for i in range(n):
        t += 70
        a, k = (-1) ** i, 0.9 + 0.5 * R.random()
        q = dict(base, head=(base['head'][0] + 1.6 * a * k, base['head'][1] - 1.4 * a * k, base['head'][2]), chest=(base['chest'][0] + 1.1 * a * k, 1.3 * a * k, base['chest'][2]))
        keys.append((t, on_it(q, 0.25 * a * k + (0.7 if base is heave else 0)), LIN))
keys.append((t + 200, keys[1][1], IO))
clip('rest_pull', t + 200, keys, loop=True, loopStart=260, loopEnd=t + 200, blendIn=100)

# Off it too soon: a step back, the hands still shaped round nothing, looked at.
step = dict(head=(18, 0, 0), chest=(-10, 0, 0), hips=(-6, 0, 0), ra=(-52, -10, 12), rf=-58, la=(-44, 10, -14), lf=-52, rl=(16, 0, 7), rs=18, ll=(-22, 0, -7), ls=14, z=-3)
clip('rest_slip', 1300, [(0, on_it(heave), LIN), (110, mix(step, chest=(-20, 0, 0), head=(-4, 0, 0), ra=(-70, -6, 26), la=(-60, 6, -28), rf=-24, lf=-24, z=-4), OE), (420, pose(**step), IO),
                          (900, mix(step, chest=(6, 0, 0), head=(26, 0, 0), ra=(-40, -14, 8), la=(-20, 8, -10), rl=(6, 0, 6), rs=8, ll=(-8, 0, -6), z=-1), IO), (1300, pose(**stood), IO)], blendIn=0)

# Marked: it throws them off. Down on a knee, the wrist held as if that would put it out; up again, and a look at what is there now.
fling = dict(head=(-20, 0, 0), chest=(-30, 20, 0), hips=(-16, 10, 0), ra=(-96, 20, 40), rf=-10, la=(-40, 0, -50), lf=-20, rl=(-34, 0, 9), rs=10, ll=(26, 0, -9), ls=30, z=-4)
knee = dict(head=(30, 0, 0), chest=(38, 0, 0), hips=(8, 0, 0), rl=(20, 0, 8), rs=78, ll=(-74, 0, -8), ls=80, z=-3)


def wrist(d, at):
    return reach(reach(pose(**d), 'right', at), 'left', (at[0] + 0.3, at[1] - 1.6, at[2] - 1.5))


held = wrist(knee, (1.0, 14.0, 9.5))
held_ = wrist(dict(knee, chest=(42, 0, 3), head=(34, 4, 0)), (1.3, 13.2, 9.0))
see = reach(pose(**dict(stood, head=(20, -6, 0), chest=(4, 0, 0))), 'right', (3.4, 20.0, 9.0))
clip('rest_marked', 2700, [(0, on_it(sag), LIN), (70, pose(**fling), OE), (260, mix(fling, chest=(-18, 10, 0), rl=(-20, 0, 9), rs=40, ll=(4, 0, -9), ls=50), LIN), (480, held, OE), (640, held_, IO), (800, held, IO), (960, held_, IO), (1180, held, IO),
                            (1700, wrist(dict(stood, head=(24, 0, 0), chest=(12, 0, 0)), (1.4, 17.5, 9.0)), IO), (2000, see, IO), (2350, dict(see, rightHand={'rot': [0, 50, 0]}), IO), (2700, pose(**stood), IO)], blendIn=0)

# And out it comes: all that pull has nothing to pull against any more.
up = dict(head=(-26, 0, 0), chest=(-22, -16, 0), hips=(-10, -6, 0), la=(-10, 0, -44), lf=-30, rl=(22, 0, 9), rs=14, ll=(-30, 0, -9), ls=22, z=-3.5)
high = reach(pose(**up), 'right', (4.0, 34.0, 5.0))
clip('rest_out', 1600, [(0, on_it(heave), LIN), (60, on_it(dict(heave, chest=(18, 0, 0)), 3.0), OE), (150, high, OE), (420, reach(pose(**dict(up, chest=(-16, -12, 0), head=(-18, 0, 0))), 'right', (3.8, 33.0, 6.0)), IO),
                         (1600, reach(pose(**dict(stood, head=(6, 0, 0), chest=(-2, -8, 0))), 'right', (2.6, 24.0, 10.0)), IO)], hold=True, blendIn=0)
