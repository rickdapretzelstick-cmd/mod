#!/usr/bin/env python3
"""Mahito's body clips (docs/ANIMATION.md). Run: python3 tools/gen_mahito_anims.py

mahito_touch: he shows them the open hand beside his face, head on one side; coils down and round until it is behind him; the
lunge and the arm go together, palm first, at 400 ms (config touchTick 8). It drives through, the wrist turns as if on a
handle while the soul gives, and the hand is flicked open and away."""
import json
import math
import os

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/jjk/animations/mahito')


def pose(head=(0, 0, 0), chest=(0, 0, 0), hips=(0, 0, 0), ra=(0, 0, 6), rf=0, la=(0, 0, -6), lf=0, rl=(0, 0, 3), rs=0, ll=(0, 0, -3), ls=0,
         x=0, z=0, rh=(0, 0, 0), lh=(0, 0, 0), toe=(0, 0)):
    """Angles as in the clips (thighs forward x-, shins bend x+); the root as high as the straighter leg allows."""
    def drop(t, s, spread):
        return 12 - (6 * math.cos(math.radians(t)) + 6 * math.cos(math.radians(t + s))) * math.cos(math.radians(spread))
    y = -min(drop(rl[0], rs, rl[2]), drop(ll[0], ls, ll[2]))
    b = {'head': head, 'chest': chest, 'hips': hips, 'rightArm': ra, 'rightForearm': (rf, 0, 0), 'rightHand': rh, 'leftArm': la,
         'leftForearm': (lf, 0, 0), 'leftHand': lh, 'rightThigh': rl, 'rightShin': (rs, 0, 0), 'rightFoot': (-(rl[0] + rs) * 0.9 + toe[0], 0, 0),
         'leftThigh': ll, 'leftShin': (ls, 0, 0), 'leftFoot': (-(ll[0] + ls) * 0.9 + toe[1], 0, 0)}
    out = {k: {'rot': [round(float(a), 2) for a in v]} for k, v in b.items()}
    out['root'] = {'pos': [round(float(x), 2), round(y, 2), round(float(z), 2)]}
    return out


def clip(name, duration, keys, **more):
    d = {'name': name, 'duration': duration, 'blendIn': 60, 'blendOut': 180, 'priority': 'SPECIAL', 'authored': 'tools/gen_mahito_anims.py'}
    d.update(more)
    d['keys'] = [{'t': t, 'bones': {k: dict(v, ease=e) for k, v in p.items()}} for t, p, e in keys]
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + '.json'), 'w') as f:
        json.dump(d, f, separators=(',', ':'))
        f.write('\n')


show = dict(head=(-8, -10, 20), chest=(-4, 14, -4), hips=(0, 8, 0), ra=(-58, 22, 34), rf=-104, rh=(-34, 0, 0), la=(12, 0, -14), lf=-24,
            rl=(10, 0, 5), rs=14, ll=(-18, 0, -4), ls=24)
coil = dict(head=(-26, -34, 16), chest=(30, 46, 4), hips=(4, 24, 0), ra=(62, 10, 34), rf=-104, rh=(-46, 0, 0), la=(-74, 22, -4), lf=-26, lh=(-30, 0, 0),
            rl=(36, 0, 9), rs=46, ll=(-62, 0, -8), ls=78)
hit = dict(head=(-12, 34, 10), chest=(24, -46, 0), hips=(10, -22, 0), ra=(-98, -18, 0), rf=0, rh=(-78, 0, 0), la=(58, 0, -38), lf=-40, lh=(20, 0, 0),
           rl=(52, 0, 5), rs=6, ll=(-70, 0, -5), ls=66, toe=(30, 0))
press = dict(hit, chest=(29, -54, 0), ra=(-102, -26, 0), rh=(-88, 0, 0), head=(-18, 42, 18), la=(68, 0, -46))
turn = dict(press, ra=(-100, -24, 46), rh=(-84, 0, 50), chest=(26, -50, 5), head=(-18, 40, 30))
flick = dict(head=(-8, 6, 16), chest=(-4, 10, -3), ra=(-52, 30, 62), rf=-28, rh=(24, 0, 0), la=(14, 0, -16), lf=-26, rl=(18, 0, 5), rs=10, ll=(-24, 0, -4), ls=26)
away = dict(head=(-4, 4, 10), chest=(4, -2, 0), ra=(-14, 4, 16), rf=-24, rh=(-6, 0, 0), la=(8, 0, -10), lf=-16, rl=(10, 0, 4), rs=8, ll=(-12, 0, -4), ls=14)
clip('mahito_touch', 900, [
    (0, pose(head=(-6, -4, 6), chest=(2, 8, 0), ra=(-20, 8, 20), rf=-60, la=(6, 0, -10), lf=-20, rl=(8, 0, 4), rs=12, ll=(-14, 0, -4), ls=18), 'EASE_OUT'),
    (120, pose(**show), 'EASE_OUT'),
    (290, pose(**coil), 'EASE_IN_OUT'),
    (335, pose(**dict(coil, chest=(32, 50, 4), ra=(68, 10, 36))), 'EASE_OUT'),
    (400, pose(**hit), 'EASE_IN'),
    (450, pose(**press), 'EASE_OUT'),
    (590, pose(**turn), 'EASE_IN_OUT'),
    (720, pose(**flick), 'EASE_OUT'),
    (900, pose(**away), 'EASE_IN_OUT')])
